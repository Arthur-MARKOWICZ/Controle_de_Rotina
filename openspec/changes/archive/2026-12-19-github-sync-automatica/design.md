# Design

## Context

Ver `proposal.md`. Estado atual relevante:
- `GithubWebhookService.processarIssueAberta` só grava `GithubSugestao`; os handlers não fazem HTTP. Já ignora PR, issue do próprio App (`performed_via_github_app.id`), issue já ligada e delivery repetido (`github_webhook_delivery`).
- `GithubSugestaoService.aceitar` monta a tarefa vinculada (prioridade MÉDIA, 30 min, ordem no fim) — é o que o modo automático deve reproduzir.
- `GithubIssueTarefaService.criar` já faz: validar elegibilidade → GitHub fora de transação → `UPDATE ... WHERE github_repo IS NULL` → compensação (fecha issue órfã). Lança `TarefaJaLigadaAIssueException`, `ProjetoSemRepoGithubException`, `PermissaoGithubAusenteException`, `GithubIndisponivelException`.
- `Projeto.githubRepoId/githubRepo` são zerados por `desligarRepoGithub` e por dois UPDATEs em massa no `ProjetoRepository`.
- `@EnableAsync` está ligado; há precedente de `@Async @TransactionalEventListener(AFTER_COMMIT)` (`SenhaRedefinicaoEmailListener`).

## Goals / Non-Goals

**Goals:** duas flags por projeto, 4 combinações sem loop, falha do GitHub nunca desfaz a tarefa, reaproveitar os serviços existentes.

**Non-Goals:** fila/retentativa automática de issues que falharam (o usuário usa o fluxo manual), ligar a opção em lote para projetos existentes, sincronização de edição/status/labels.

## Decisions

**D1. Flags como colunas de `projeto`** (`github_criar_tarefa_auto`, `github_criar_issue_auto`, `BOOLEAN NOT NULL DEFAULT FALSE`) com `CHECK (github_repo_id IS NOT NULL OR (NOT a AND NOT b))`. A constraint garante o reset no nível do banco; `desligarRepoGithub` e os dois UPDATEs em massa passam a zerar as flags também (senão a CHECK quebra o UPDATE). Alternativa descartada: tabela de configuração separada — uma linha por projeto sem ganho.

**D2. Atualização via `AtualizarProjetoRequest` existente**, com `Boolean` opcional por flag e semântica "ausente = não mexe" (mesmo desserializador com flags de presença do `githubRepoId`). Ligar com o repo ausente (ou sendo desligado no mesmo pedido) → 422 `ProjetoSemRepoGithubException`. Um pedido que troca de repo MUST zerar as flags (outro repo, outro risco de exposição) salvo se o mesmo pedido as reenviar ligadas.

**D3. Permissão confere-se só ao ligar `githubCriarIssueAuto`.** `GithubAppClient.buscarInstalacao` passa a ler `permissions.issues` e `InstalacaoGithub` ganha `issuesEscrita`. Leitura → GitHub → escrita, fora de transação, como `ProjetoService.atualizar` já faz para o repo. Sem escrita → `PermissaoGithubAusenteException` (422). Em runtime, 403 depois disso cai em D5. Alternativa descartada: conferir a cada criação — custa uma chamada extra por tarefa.

**D4. Task→issue em listener pós-commit assíncrono.** `TarefaService.criar` publica `TarefaCriadaEvent(usuarioId, tarefaId)`; o listener (`@Async @TransactionalEventListener(AFTER_COMMIT)`) carrega tarefa e projeto, sai se `githubCriarIssueAuto` estiver desligada ou a tarefa já tiver `github_repo`, e chama `GithubIssueTarefaService.criar(usuarioId, tarefaId, null)`. Reaproveita elegibilidade, UPDATE condicional e compensação. Por ser pós-commit, o GitHub nunca segura nem reverte a criação da tarefa; por ser assíncrono, a resposta do POST não traz o vínculo (a UI atualiza no próximo fetch). Alternativa descartada: chamar síncrono dentro de `criar` — latência do GitHub na requisição e risco de rollback.
- Cobre todas as entradas, pois todas passam por `TarefaService.criar` (web, Android, MCP, Decidir, subtarefa). O listener ignora o que não deve gerar issue pelo estado da tarefa, não pela origem.
- Falha → `Tarefa.registrarFalhaIssueAuto(codigo)` por UPDATE próprio (códigos: `PERMISSAO_AUSENTE`, `GITHUB_INDISPONIVEL`, `PROJETO_SEM_REPO`). Exceção engolida e logada em WARN; nunca propaga para o publicador. `TarefaJaLigadaAIssueException` não é falha (outro caminho venceu). Nova coluna `tarefa.github_issue_auto_erro VARCHAR(30) NULL`, exposta em `TarefaResponse`; `vincularIssueSeLivre` a limpa.

**D5. Issue→tarefa dentro do `processarIssueAberta`**, depois das guardas existentes: se `projeto.githubCriarTarefaAuto`, o projeto não está arquivado **e** `issue.author_association` é um de `OWNER`/`MEMBER`/`COLLABORATOR` (case-sensitive, valores do GitHub), cria a tarefa vinculada em vez da sugestão. Associação ausente, em branco ou qualquer outro valor (ex.: `NONE`, `CONTRIBUTOR`, `FIRST_TIMER`) segue o caminho de sugestão — a issue não é descartada. Sem rate limit extra. A montagem é extraída de `GithubSugestaoService.aceitar` para um método compartilhado (`TarefaGithubFactory`/método estático) para os dois caminhos não divergirem. A tarefa é gravada **direto pelo repositório**, sem passar por `TarefaService.criar`, então não publica `TarefaCriadaEvent` e não dispara D4 (anti-loop). Sem HTTP, mantém o contrato "handlers só escrevem local". Idempotência: delivery id + `tarefaJaLigada` + índices únicos de vínculo (V30); em corrida, o INSERT roda em transação própria (`REQUIRES_NEW` + flush) e a `DataIntegrityViolationException` é capturada fora dela e tratada como "já existe" (2xx, sem sugestão); assim a transação de `receber()` não vira rollback-only e o registro do delivery é mantido.

**D6. Anti-loop em duas camadas.** (a) Issue criada por D4 chega no webhook com `performed_via_github_app.id` = nosso App → ignorada (guarda já existente, vale para o instante antes de o vínculo ser gravado). (b) Tarefa de D5 já nasce com `github_repo` → D4 sai por "já ligada". Se `GITHUB_APP_ID` não estiver configurado, `foiCriadaPeloNossoApp` devolve `false`; por isso ligar `githubCriarIssueAuto` também exige `GithubAppClient.disponivel()` (senão 502/503 de integração indisponível), que implica App configurado.

**D7. Ack de repo público é exigido no backend.** `AtualizarProjetoRequest` ganha `githubCriarIssueAutoAckPublico` (Boolean opcional, só no pedido, não persistido, não entra em `ProjetoResponse`). Ao **ligar** `githubCriarIssueAuto` (false/ausente → true) num repo público ou de visibilidade ilegível, o backend resolve a visibilidade via `RepositorioGithubService.resolver`/`listar` (`RepoGithub.privado`) e exige `githubCriarIssueAutoAckPublico == true`; senão 422 com título "Confirmação de repositório público ausente" e a opção fica `false`. Repo privado não exige ack (ack extra é ignorado). Desligar nunca exige ack nem chama o GitHub. Reenviar ligada no mesmo repo (`issueEstavaLigadaNoMesmoRepo`) não reexige ack nem permissão. GitHub fora do ar ao listar → 502, como na permissão. Repo fora da lista → `RepositorioForaDaInstalacaoException`. A UI, depois do `confirm()` em público/desconhecido, envia o ack no PATCH; em privado envia só `{ githubCriarIssueAuto: true }`. No listener, a visibilidade é relida antes de `criar`: repo público ainda gera a issue (a exposição foi confirmada ao ligar); GitHub fora do ar usa os códigos de falha já existentes; repo fora da instalação cai em `ProjetoSemRepoGithubException`/`PROJETO_SEM_REPO`.

## Risks / Trade-offs

- [Issue duplicada se o listener rodar 2x] → UPDATE condicional + compensação já existentes; o listener roda uma vez por commit.
- [Processo cai entre o commit da tarefa e o listener] → tarefa fica sem issue e sem erro registrado; o usuário usa o botão manual. Sem outbox por ora.
- [Tarefas em massa (importação, Decidir) geram muitas chamadas ao GitHub e podem bater no rate limit] → falham com `GITHUB_INDISPONIVEL` registrado; sem retentativa. Executor `@Async` já tem pool limitado.
- [Expor texto privado] → toggle desligado por padrão, aviso com confirmação na UI e só em repo público.
- [Permissão revogada depois de ligar] → cada tarefa nova registra `PERMISSAO_AUSENTE` e a UI avisa; o toggle não é desligado sozinho.
- [Sinal `performed_via_github_app.id` é a única defesa de D6(a)] → coberto por teste de webhook; D6(b) cobre o caso em que o vínculo já foi gravado.

## Migration Plan

Migration `V39__projeto_github_sync_auto.sql`: 2 colunas no `projeto`, 1 no `tarefa`, CHECK. Aditiva, com default, sem backfill; todos os projetos existentes ficam como hoje. Rollback: reverter o app (colunas extras são ignoradas); a V39 não precisa ser desfeita.
