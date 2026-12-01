# Design

## Context

Motivação e escopo: ver `proposal.md`. Requisitos: `specs/github-sugestao` (delta desta change).

Estado observado na branch `github`:
- `GithubWebhookService` já faz HMAC → INSERT delivery → `despachar`. Em `issues`, só `opened` chama `processarIssueAberta`; `closed` é no-op (coberto por teste unitário atual).
- Vínculo da tarefa: quatro campos (`githubRepo`, `githubIssueNumero`, `githubIssueUrl`, `githubIssueId`) com UNIQUE `(usuario, githubIssueId)` e `(usuario, repo, número)`.
- `TarefaRepository` tem `existsByUsuarioIdAndGithubIssueId` / `existsByUsuarioIdAndGithubRepoAndGithubIssueNumero` (incluem soft-deleted, anti-loop de sugestão). **Não** há ainda finder que devolva a tarefa ativa para conclusão.
- Dois caminhos de “concluir” no domínio:
  1. **Sessão**: `POST /tarefas/{id}/concluir-direto` → `TarefaExecucaoAvulsaService.concluirDireto` → materializa/reusa bloco → `ExecucaoService` → pode marcar `FINALIZADA` só se minutos concluídos ≥ duração; concede XP de bloco/tarefa.
  2. **Status**: `PATCH`/`atualizar` em `TarefaService` com `status = FINALIZADA` → `esperaService.garantirTarefaNaoBloqueada`, `tarefa.atualizar(...)`, `aplicarCascataDeStatus` (filhos/pai). **Não** cria execução nem concede XP.

## Goals / Non-Goals

**Goals:**
- Estender o despacho do webhook com `issues.closed` sem novo endpoint.
- Concluir a tarefa vinculada com o mesmo efeito de domínio de marcar `FINALIZADA` na API de tarefa.
- Manter o webhook sempre 2xx após HMAC+delivery válidos (handlers locais, sem HTTP ao GitHub).

**Non-Goals:**
- Inventar sessão/execução/XP a partir do fechamento da issue.
- Fechar issue no GitHub quando a tarefa é concluída no app.
- `issues.reopened`, sync de título/corpo, UI, MCP.
- Migration de schema (só código + testes).

## Decisions

### D1. Conclusão via status `FINALIZADA` (`TarefaService`), não via `concluir-direto`

**Escolha:** o handler chama o caminho de domínio equivalente a atualizar a tarefa para `FINALIZADA` (reuso de `TarefaService.atualizar` com request só de status, ou método interno estreito no mesmo serviço que aplique as mesmas regras: espera, `atualizar` da entidade, cascata).

**Por quê (vs sessão/`concluirDireto`):**
- Fechar a issue no GitHub significa “item concluído”, não “sessão de timer creditada”.
- `concluirDireto` exige folha elegível, restante de minutos, pode criar plano/bloco avulso e XP — efeitos indesejados e frágeis no webhook (falhariam em pai com filhos, restante 0, bloqueio, etc.).
- `atualizar` → `FINALIZADA` já é o caminho do produto para marcar feito sem sessão; a cascata de filhos/pai já está lá.

**Alternativa descartada:** chamar `TarefaExecucaoAvulsaService.concluirDireto` com duração = restante. Descartada por inventar execução/XP e por falhar em vários estados válidos de tarefa vinculada.

**XP:** nenhum crédito novo neste fluxo (igual a marcar status pela API sem sessão). Se no futuro o produto unificar “concluir” com XP fora de sessão, este handler deve seguir o mesmo serviço.

### D2. Handler no `GithubWebhookService` + despacho `closed`

Em `despachar`, no case `issues`:
- `opened` → existente;
- `closed` → `processarIssueFechada(raiz)`.

Fluxo de `processarIssueFechada` (após delivery já consumido):
1. `issue` objeto; se `pull_request` presente → return.
2. Resolver instalação; desconhecida → return. `usuarioId` da instalação.
3. Ler `issue.id`, `issue.number`, `repository.full_name` (normalizado). Payload insuficiente → return.
4. Opcional: se houver projeto ligado ao `repository.id`, reusar `sincronizarNomeRepo` (mesmo helper do `opened`) — barato e consistente com #107 D10.
5. Buscar tarefa **não apagada** do usuário: preferir `githubIssueId`; senão `(githubRepo, githubIssueNumero)`.
6. Ausente / já `FINALIZADA` → return.
7. Tentar concluir via D1. Se o domínio recusar por espera (`TarefaBloqueadaException` / equivalente) ou outro conflito previsível → engolir e return (2xx, sem mudar estado). Não relançar para o controller (evita 4xx/5xx e reentrega inútil após delivery já gravado).

**MUST NOT** criar tarefa nem sugestão neste handler.

### D3. Lookup no repositório

Adicionar queries explícitas (não reusar só `exists*`):
- `Optional<Tarefa> findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(...)`
- `Optional<Tarefa> findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(...)`

Ordem: id global primeiro; se empty, fallback repo+número. Soft-deleted nunca retorna (conclusão não reativa).

### D4. Anti-loop e segurança (espelho do `opened`, só o necessário)

| Caso | Comportamento |
|------|----------------|
| PR | no-op |
| Instalação desconhecida | no-op |
| Sem tarefa ativa vinculada | no-op |
| Já `FINALIZADA` | no-op |
| Soft-deleted | no-op |
| Bloqueada por espera | no-op (não força conclusão) |
| `CANCELADA` / outros status abertos | conclui → `FINALIZADA` (issue fechada = feito; `CANCELADA` deixa de ser o status vigente) |

Não filtrar por `performed_via_github_app` no `closed`: fechar uma issue criada pelo App ainda deve concluir a tarefa vinculada se o vínculo existir.

### D5. Transação e falha pós-delivery

Mesmo padrão #107: insert delivery antes do handler; falha depois não reprocessa. Por isso o handler deve ser local, curto, e tratar exceções de domínio “esperadas” como no-op em vez de falhar a request.

Se `TarefaService.atualizar` for chamado dentro da mesma `@Transactional` do webhook, a conclusão e o delivery ficam na mesma TX — preferível. Se o serviço de tarefa exigir TX própria, garantir que no-ops de domínio não marquem rollback da delivery (catch sem relançar, ou `TransactionTemplate`/`REQUIRES_NEW` só se inspeção no apply mostrar conflito — default: mesma TX + catch de exceções de negócio).

### D6. Contrato, proxy, docs

- Sem endpoint novo → sem regenerar OpenAPI / `schema.d.ts` / proxy.
- Docs de deploy do webhook (#107): se listarem só `opened`/installation, acrescentar que `Issues` com action closed é tratado (mesmo subscription “Issues” no App).

### D7. Testes (DoD 1+3+3)

Unidade com lógica: `GithubWebhookService` (ou helper extraído se o apply preferir) — ≥1 feliz (closed → FINALIZADA), ≥3 anomalias (PR, sem vínculo, já FINALIZADA / deleted / instalação desconhecida / redelivery), ≥3 erros/recusas tratadas como no-op ou rejeição de entrada já coberta (HMAC/delivery continuam nos testes existentes; incluir bloqueio por espera e payload incompleto).

IT: webhook assinado `issues.closed` conclui tarefa seed vinculada; redelivery não altera de novo; closed sem vínculo 2xx.

Atualizar o teste atual que afirma `issues`+`closed` como no-op puro.

## Risks / Trade-offs

- **[Sem XP no closed]** → Usuário que só fecha a issue no GitHub não ganha XP de sessão. Mitigação: alinhado a marcar status na API; documentado em D1. Aceito.
- **[Tarefa bloqueada permanece aberta]** → Issue fechada no GitHub, tarefa ainda aberta no app. Mitigação: no-op explícito (D4); usuário resolve a espera e conclui manualmente, ou reabre/fecha de novo depois. Aceito frente a forçar conclusão e violar regra de espera.
- **[CANCELADA → FINALIZADA]** → Pode surpreender se cancelamento local era intencional. Mitigação: issue fechada é sinal forte de “feito”; alternativa (ignorar CANCELADA) deixaria divergência permanente. Preferimos concluir.
- **[Falha inesperada após delivery]** → Evento perdido. Mitigação: handlers só locais; catch de conflitos de domínio; mesma TX quando possível.

## Migration Plan

1. Deploy backend com o handler novo (sem migration DB).
2. No GitHub App, o evento **Issues** já costuma incluir `closed` se Issues estiver subscrito; validar na config do App. Sem rebuild de frontend.
3. Rollback: reverter o código; deliveries `closed` já consumidos não reprocessam (aceitável).

## Open Questions

- Descartar sugestão `PENDENTE` da mesma issue quando chega `closed` sem tarefa vinculada? Fora de escopo nesta fatia; pode ser fatia futura se a caixa de entrada acumular lixo.
