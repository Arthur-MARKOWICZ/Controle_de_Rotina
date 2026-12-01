# Design

## Context

Motivação e escopo: ver `proposal.md`. Requisitos: `specs/github-sugestao`.

Estado atual:
- `IntegracaoGithubController` em `/integracoes/github` cobre status, instalar, confirmar, repositórios e desconectar. Não há webhook.
- `SecurityConfig` autentica tudo exceto health, signup e auth. O webhook precisa de `permitAll` explícito no POST.
- `GithubAppProperties.webhookSecret` já existe (`APP_GITHUB_WEBHOOK_SECRET`); só a #107 usa.
- `ProjetoRepository.findByUsuarioIdAndGithubRepoId` e `desligarReposGithub(usuarioId, agora)` já existem (#105). Falta desligar por lista de `github_repo_id`.
- `Tarefa.vincularIssueGithub` / `VinculoIssueGithub` gravam três campos (V30). `IssueCriada` da #106 só traz `numero` e `url` — sem o id global.
- `TarefaService` já aplica default MEDIA + 30 min na criação.
- `IntegracaoGithubService.desconectar` chama o GitHub e depois, em `TransactionTemplate`, desliga repos e apaga a instalação. O webhook de `installation.deleted` faz só a parte local.
- Docs ainda dizem webhook desligado até a #107 (`docs/deploy/https-producao.md`).
- Prefixo `/integracoes` já está no proxy Vite/nginx.

## Goals / Non-Goals

**Goals:**
- Um único ponto de entrada HMAC + idempotência por delivery para todos os eventos desta fatia.
- Anti-loop estável por `github_issue_id`, com `(repo, número)` como segunda chave.
- Aceitar reutiliza a criação de tarefa do domínio e o método de vínculo, sem atalho SQL.
- Limpeza de desinstalação/remoção de repo espelha o desconectar, sem HTTP ao GitHub.

**Non-Goals:**
- UI (#108), MCP tools, retenção de deliveries, outros eventos além dos três listados.

## Decisions

### D1. Controllers: webhook separado do REST autenticado
- `GithubWebhookController` em `POST /integracoes/github/webhook` (raw body + headers). Fora do `IntegracaoGithubController` para não misturar `permitAll` com JWT.
- Sugestões autenticadas no mesmo prefixo: ou métodos novos no `IntegracaoGithubController`, ou `GithubSugestaoController` em `/integracoes/github/sugestoes`. Preferência: controller dedicado de sugestões, serviço dedicado — o de integração continua só conexão/repos.

### D2. HMAC e corpo bruto
- Endpoint lê `byte[]` / `InputStream` do body **antes** de parsear JSON. Assinatura: cabeçalho `sha256=<hex>`; calcular HMAC-SHA256 do body com o secret; `MessageDigest.isEqual`.
- Secret vazio ou ausente → rejeitar (401), alinhado à spec. Não processar “em aberto”.
- Depois do HMAC, parse Jackson do JSON. Malformado → 400.

### D3. Tabela `github_webhook_delivery`
```sql
CREATE TABLE github_webhook_delivery (
  delivery_id VARCHAR(64) PRIMARY KEY,
  recebido_em TIMESTAMPTZ NOT NULL
);
```
- Fluxo: tentar INSERT; se PK viola → já processado → 200 sem efeito. Se insert ok → processar na mesma requisição; falha de processamento depois do insert: ver Riscos.
- Sem FK de usuário: o id é do GitHub, global.
- Sem job de retenção nesta fatia.

Alternativa descartada: UNIQUE só em sugestão — não cobre no-ops nem `deleted`/`removed`.

### D4. Ordem do processamento do webhook
1. HMAC → 2. delivery id → 3. INSERT delivery → 4. `X-GitHub-Event` + action → 5. handler.
- Eventos/actions desconhecidos → 200 no-op (já consumiu o delivery).
- Handlers:
  - `issues` + `opened` → sugestão (após filtros).
  - `installation` + `deleted` → limpeza local.
  - `installation_repositories` + `removed` → desliga repos + apaga PENDENTE.
- Resposta sempre 2xx após HMAC+delivery ok, inclusive no-ops (GitHub reentrega em 4xx/5xx).

### D5. Roteamento `issues.opened`
1. Se `issue.pull_request` presente → no-op.
2. Se `issue.performed_via_github_app.id` == `APP_GITHUB_APP_ID` (Long) → no-op (#106 D9).
3. Resolver instalação por `installation.id`; desconhecida → no-op.
4. `usuarioId` da instalação; projeto por `(usuarioId, repository.id)`; sem projeto → no-op; se `full_name` divergir → atualizar só `github_repo` (D10).
5. Anti-loop tarefa: existe vínculo com mesmo `github_issue_id` **ou** `(github_repo, github_issue_numero)` (inclui soft-deleted) → no-op.
6. Já existe `github_sugestao` com mesmo `(usuario_id, github_issue_id)` → no-op (descarte definitivo).
7. INSERT sugestão PENDENTE (título/corpo truncados).

### D6. Schema `github_sugestao` e status
```sql
CREATE TABLE github_sugestao (
  id UUID PRIMARY KEY,
  usuario_id UUID NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
  projeto_id UUID NOT NULL REFERENCES projeto(id) ON DELETE CASCADE,
  github_repo VARCHAR(140) NOT NULL,
  github_issue_numero INTEGER NOT NULL CHECK (github_issue_numero > 0),
  github_issue_id BIGINT NOT NULL CHECK (github_issue_id > 0),
  titulo VARCHAR(120) NOT NULL,
  corpo VARCHAR(2000) NOT NULL,
  url VARCHAR(500) NOT NULL,
  status VARCHAR(20) NOT NULL, -- PENDENTE | ACEITA | DESCARTADA
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT uk_github_sugestao_issue UNIQUE (usuario_id, github_issue_id)
);
```
- Índice `(usuario_id, status)` e `(usuario_id, projeto_id, status)` para a listagem.
- Enum Java espelhando o status.

### D7. Aceitar e descartar
- `AceitarSugestaoRequest`: `@Nullable Prioridade prioridade`, `@Nullable @Min(1) Integer duracaoMinutos` — ambos opcionais no contrato.
- Aceitar (transação):
  1. Carregar sugestão do usuário; 404 se não for dele; 409 se status ≠ PENDENTE.
  2. Projeto ainda com `github_repo_id`? Senão 409 "Repositório não ligado".
  3. Criar `Tarefa` no domínio (titulo = sugestão.titulo, descricao = corpo, prioridade/duração do body ou defaults, prazo null, projetoId da sugestão).
  4. `tarefa.vincularIssueGithub(repo, numero, url, issueId, agora)`.
  5. sugestão → ACEITA; devolver 201 + `TarefaResponse`.
- Descartar: PENDENTE → DESCARTADA; senão 409; 404 se outro usuário.
- Não reutilizar `TarefaService.criar` se isso forçar `CriarTarefaRequest` e validar prazo; preferir método de serviço de sugestão que monta a entidade como o criar faz, ou um factory interno. O importante: mesma validação de projeto ativo e mesmos defaults.

### D8. Extensão do vínculo com `github_issue_id` (V33)
- Migration na `tarefa`: `ADD COLUMN github_issue_id BIGINT`, atualizar CHECK “tudo ou nada” para quatro campos, `UNIQUE (usuario_id, github_issue_id)`, `CHECK (github_issue_id IS NULL OR github_issue_id > 0)`.
- `VinculoIssueGithub` ganha `long issueId`; `vincularIssueGithub(..., long issueId, Instant)`.
- **#106 na mesma fatia**: `IssueCriada` passa a incluir `id`; `GithubIssueTarefaService` grava o id. Sem isso o CHECK de quatro campos quebraria criações novas.
- `TarefaResponse` / `TarefaExport` / mobile `Modelos` / schemas gerados: campo aditivo `githubIssueId` anulável.
- Vínculos antigos só com três campos: em ambientes sem dados reais, migration pode assumir zero linhas parciais. Se houver, falha a migration do CHECK — aceitável (série ainda não em prod com dados).

Alternativa descartada: permitir `github_issue_id` null em vínculos antigos — enfraquece o anti-loop e complica o CHECK.

### D9. Limpeza `deleted` / `removed`
- `installation.deleted`: achar instalação; se não achar → no-op. Senão, numa transação: `desligarReposGithub(usuario)`, `DELETE` sugestões `PENDENTE` do usuário, `DELETE` instalação. Sem chamada HTTP.
- `installation_repositories.removed`: para cada id em `repositories_removed` (ou equivalente do payload), `UPDATE` desligar esses `github_repo_id` do usuário; `DELETE` sugestões PENDENTE cujo `github_repo`/`github_issue` pertença a esses projetos/repos. ACEITA/DESCARTADA ficam.
- Reusar a mesma limpeza de projetos do desconectar; extrair se reduzir duplicação (ex. `ProjetoRepository.desligarReposGithubPorIds`).

### D10. Sync do nome
- Helper: dado `repository.id` + `full_name`, se projeto encontrado e nome normalizado ≠ atual → `ligarRepoGithub` só atualizando nome (ou método `atualizarNomeRepoGithub`). Só nome; id intacto.
- Chamado em `issues.opened` (e em qualquer handler desta fatia que já tenha carregado o projeto por id).

### D11. Export LGPD
- `ExportResponse` ganha `List<GithubSugestaoExport>` (campos estáveis: ids, repo, número, issueId, título, corpo, url, status, timestamps). Mudança aditiva; `VERSAO_ATUAL` permanece 1 (mesmo padrão das fatias GitHub anteriores).
- Cascata `ON DELETE CASCADE` em `usuario_id` cobre exclusão de conta para sugestões. Deliveries não têm usuário — não vazam PII; ficam ou são irrelevantes.

### D12. Segurança e contrato
- `SecurityConfig`: `POST /integracoes/github/webhook` → `permitAll`.
- Regenerar OpenAPI + `schema.d.ts` web/MCP. Proxy inalterado.
- Docs: ativar Webhook URL `https://<host>/integracoes/github/webhook`, content type JSON, secret = `APP_GITHUB_WEBHOOK_SECRET`; eventos Issues, Installation, Installation repositories.

### D13. Testes (DoD 1+3+3)
Unidades com lógica mínima: validador HMAC; parser/filtros do `issues.opened`; serviço de aceitar/descartar; limpeza deleted/removed; migration/IT do UNIQUE do issue id. ITs cobrem HMAC 401, redelivery, anti-loop App, aceitar 201/409/404, LGPD export.

## Risks / Trade-offs

- **[Falha após INSERT do delivery]** → GitHub não reenvia; evento perdido. Mitigação: processar na mesma request logo após o insert; manter handlers curtos e locais (sem HTTP ao GitHub). Aceito frente a duplicar efeitos.
- **[Corrida aceitar × removed]** → Pode 409 “repo não ligado”; sugestão permanece PENDENTE até o removed apagá-la, ou o usuário descarta. Aceitável.
- **[Vínculos #106 antigos sem id]** → Só importa se já houver dados; série ainda não depende disso em prod. Migration rígida de quatro campos.
- **[Webhook secret vazado]** → Atacante forja eventos. Mitigação: secret só em env; rotação = novo secret no App + redeploy.
- **[Payload grande]** → Truncar título/corpo na sugestão; não persistir o JSON cru do webhook.

## Migration Plan

1. Pré-requisito: V30–V32 e código #103–#106 na branch.
2. V33 (nome ilustrativo): `github_issue_id` em `tarefa` + tabelas `github_sugestao` e `github_webhook_delivery`.
3. Deploy backend com secret configurado; no GitHub App, ligar a Webhook URL e os três tipos de evento; marcar “Active”.
4. Rebuild do frontend **não** é obrigatório por proxy (prefixo já existe); só se quiser tipos TS novos no artefato — o CI regenera schemas no PR.
5. Rollback: desativar webhook no App; código antigo ignora tabelas novas. Coluna `github_issue_id` aditiva.

## Open Questions

Nenhuma. Decisões da exploração: override no aceitar, `github_issue_id`, evento `repositories.removed`, UNIQUE A, limpeza 4 (apaga só PENDENTE), delivery dedicada, descarte definitivo, sync do nome.
