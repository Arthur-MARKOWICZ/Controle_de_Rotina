# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3.
- Testes que dependem de horário usam `Clock` fixo.
- Mocks do Vitest usam `vi.mocked(...)`.
- Prefixo `/integracoes` já está no proxy; não mexer em Vite/nginx salvo se o checklist de `API_PROXY.md` pedir conferência.

## 1. Migration e vínculo com `github_issue_id`

- [x] 1.1 Criar `V33__github_sugestao_webhook.sql` (nome ajustável ao próximo número livre): coluna `tarefa.github_issue_id`, CHECK de quatro campos, `uk_tarefa_github_issue_id UNIQUE (usuario_id, github_issue_id)`, tabelas `github_webhook_delivery` e `github_sugestao` (design D3, D6, D8). Verificar em IT de migration (Testcontainers): constraints passam com tudo null; vínculo completo grava; parcial falha; dois vínculos com o mesmo `github_issue_id` no mesmo usuário falham; delivery com PK duplicada falha; sugestão duplicada por `(usuario, issue_id)` falha.
- [x] 1.2 Estender `VinculoIssueGithub` e `Tarefa.vincularIssueGithub` com `issueId`; expor `githubIssueId` em `TarefaResponse` e `TarefaExport`. Verificar em unitário da entidade/validador:
  - **Feliz:** valida e grava os quatro campos.
  - **Anomalias:** repo normalizado para minúsculas; número 1 aceito; URL `https://github.com/...` aceita.
  - **Erros:** issueId ≤ 0, repo inválido, número ≤ 0, URL fora de `https://github.com/` → `IllegalArgumentException`.
- [x] 1.3 Atualizar `IssueCriada` + `GithubIssueTarefaService` / client da #106 para ler e gravar o `id` da issue criada (design D8). Verificar que o caminho feliz de criar issue persiste `githubIssueId` e que os testes existentes da #106 continuam verdes (ajustados).

## 2. HMAC, delivery e webhook

- [x] 2.1 Implementar verificação HMAC-SHA256 em tempo constante (design D2) e o registro idempotente de `X-GitHub-Delivery` (D3). Verificar em unitário:
  - **Feliz:** assinatura correta aceita.
  - **Anomalias:** body vazio com assinatura correspondente; hex com caixa mista aceito se o App enviar.
  - **Erros:** assinatura errada, ausente, secret vazio → rejeição sem efeito colateral.
- [x] 2.2 Criar `GithubWebhookController` + serviço orquestrador (D1, D4): `permitAll` só nesse POST; parse após HMAC; INSERT delivery; despacho por evento/action. Verificar em IT:
  - **Feliz:** `issues.opened` válido → 2xx + sugestão PENDENTE.
  - **Anomalias:** redelivery mesmo id → 2xx sem segunda sugestão; evento desconhecido → 2xx no-op; instalação desconhecida → 2xx no-op.
  - **Erros:** assinatura inválida → 401 sem delivery; sem `X-GitHub-Delivery` ou JSON inválido → 400.
- [x] 2.3 Filtros de `issues.opened` (D5): PR, App bot, sem projeto, já ligada (id ou repo+número), já tem sugestão; truncamento título/corpo; sync do nome (D10). Verificar:
  - **Feliz:** cria sugestão com campos truncados/padrão.
  - **Anomalias:** `performed_via_github_app` = app id → sem sugestão; tarefa apagada dona da issue → sem sugestão; rename atualiza só `github_repo`.
  - **Erros / no-ops:** repo sem projeto; sugestão DESCARTADA prévia → sem nova linha.

## 3. Limpeza deleted / removed

- [x] 3.1 Handler `installation.deleted` (D9): desliga repos, apaga PENDENTE do usuário, apaga instalação; sem HTTP ao GitHub. Verificar em IT:
  - **Feliz:** limpeza completa com ACEITA preservada.
  - **Anomalias:** instalação desconhecida → no-op; usuário sem PENDENTE → só desliga/apaga instalação; projetos arquivados também desligam.
  - **Erros:** (se aplicável) falha de constraint não deixa instalação pela metade — transação única.
- [x] 3.2 Handler `installation_repositories.removed` + `desligarReposGithubPorIds` (D9). Verificar:
  - **Feliz:** só os repos removidos desligam e suas PENDENTE somem.
  - **Anomalias:** repo removido que não estava ligado → no-op parcial; ACEITA do repo removido permanece; outro repo do usuário intacto.
  - **Erros:** payload sem lista → 400 ou no-op documentado no teste.

## 4. API de sugestões (listar / aceitar / descartar)

- [x] 4.1 Entidade/repositório/DTOs de sugestão; `GET /integracoes/github/sugestoes` com filtro `projetoId` (só PENDENTE). Verificar em IT:
  - **Feliz:** lista as PENDENTE do usuário.
  - **Anomalias:** filtro por projeto; ACEITA/DESCARTADA fora da lista; lista vazia.
  - **Erros:** sem auth → 401; `projetoId` de outro usuário → lista vazia (não 404 de vazamento).
- [x] 4.2 `POST .../aceitar` com body opcional e defaults MEDIA+30 (D7); 201 + `TarefaResponse` vinculada. Verificar:
  - **Feliz:** aceitar sem body cria tarefa ligada com defaults.
  - **Anomalias:** override de duração/prioridade; aceitar não altera outras sugestões.
  - **Erros:** outro usuário → 404; já ACEITA/DESCARTADA → 409; projeto sem repo → 409 e sugestão continua PENDENTE.
- [x] 4.3 `POST .../descartar`. Verificar feliz (PENDENTE→DESCARTADA), anomalia (não cria tarefa), erros 404/409.
- [x] 4.4 Exceções + `ApiExceptionHandler` com status e `$.title` dos erros da spec. Verificar em `ApiExceptionHandlerTest`.

## 5. LGPD, contrato e docs

- [x] 5.1 Incluir sugestões no `ExportResponse` / `ExportService` (D11). Verificar em `ExportIT`: PENDENTE e DESCARTADA aparecem; exclusão de conta remove sugestões (cascata).
- [x] 5.2 Regenerar contrato: `ContratoOpenApiIT -Dcontrato.atualizar=true`, `npm run gerar:contrato` (web), `pnpm gerar:contrato` (MCP). Conferir endpoints novos, `AceitarSugestaoRequest` opcional e `githubIssueId` nas respostas de tarefa.
- [x] 5.3 Atualizar `docs/deploy/https-producao.md`: Webhook URL, secret, eventos Issues / Installation / Installation repositories (D12). Conferir lendo o arquivo.
- [x] 5.4 Campo `githubIssueId` no mobile `Modelos.kt` (default null) para decodificar respostas novas. Verificar decode em teste `commonTest` existente ou novo mínimo.

## 6. Verificação integrada

- [x] 6.1 `cd backend && mvn test` dentro do JaCoCo; elevar `jacoco.minimo.*` se o piso subir.
- [x] 6.2 `cd frontend/frontend-web && npm run test:coverage && npm run build` (tipos gerados); elevar thresholds se o piso subir.
- [x] 6.3 `cd mcp && pnpm test:coverage` se tipos/MCP forem tocados.
- [x] 6.4 `cd mobile && ./gradlew :shared:jvmTest :shared:koverHtmlReportJvm :shared:koverVerifyJvm` após o campo novo.
- [x] 6.5 `npx @fission-ai/openspec validate github-webhook-sugestao --strict`.

## Workflow follow-up

- UI da caixa de entrada, badge e ajuste visual ficam na #108 (consome o body opcional do aceitar).
- Teste manual com GitHub App real (abrir issue, ver sugestão via API, aceitar/descartar, desinstalar App) no fim da série #58.
- Arquivar a change depois do merge do PR; sync das specs para `openspec/specs/`.
- Fechar a issue #107 quando a API estiver no main.
