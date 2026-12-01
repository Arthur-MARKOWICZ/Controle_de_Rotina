# Proposal

## Why

A integração com o GitHub (#58) já cria issues a partir de tarefas (#106) e liga projetos a repositórios (#105). Falta o caminho inverso: quando alguém abre uma issue no repo ligado, o app precisa sugerir uma tarefa na caixa de entrada, sem criar automaticamente e sem loop com as issues que o próprio App abriu. Esta fatia (issue #107) é o backend dessa caixa; a UI fica na #108.

## What Changes

- **`POST /integracoes/github/webhook`** público (`permitAll`), aceito só com HMAC `X-Hub-Signature-256` válido (comparação em tempo constante). Idempotência por `X-GitHub-Delivery` numa tabela dedicada `github_webhook_delivery`.
- **Eventos tratados**:
  - `issues.opened` → cria sugestão `PENDENTE` no projeto ligado ao `repository.id`;
  - `installation.deleted` → mesma limpeza local do desconectar (desliga repos + apaga instalação), sem chamar o GitHub; apaga só sugestões `PENDENTE` daquele usuário;
  - `installation_repositories.removed` → desliga só os repos removidos e apaga sugestões `PENDENTE` desses repos.
- **Ignora** (no-op, 2xx): pull requests, repos sem projeto, issues já ligadas a tarefa (apagada ou não), issues criadas pelo próprio App (`performed_via_github_app.id` = `APP_GITHUB_APP_ID`), instalação desconhecida, delivery já vista, e issue que já tem qualquer sugestão (descarte definitivo).
- **Tabela `github_sugestao`**: usuario, projeto, repo, número, `github_issue_id`, título, corpo, url, status `PENDENTE`/`ACEITA`/`DESCARTADA`. UNIQUE `(usuario_id, github_issue_id)`.
- **API autenticada**: `GET /integracoes/github/sugestoes` (só `PENDENTE`, `projetoId` opcional), `POST .../{id}/aceitar` (body opcional `{ duracaoMinutos?, prioridade? }`; default média + 30 min; cria tarefa no projeto já vinculada) e `POST .../{id}/descartar`.
- **Truncamento**: título > 120 e corpo > 2000 caracteres; corpo vazio → `"(sem descrição)"`.
- **`tarefa.github_issue_id`**: coluna nova; vínculo passa a ser quatro campos juntos ou nulos; UNIQUE `(usuario_id, github_issue_id)` além do UNIQUE existente por `(usuario, repo, número)`. Anti-loop do webhook consulta as duas chaves.
- **Sync do nome do repo**: se o webhook trouxer `repository.id` ligado e `full_name` divergir, atualiza só `projeto.github_repo`.
- **LGPD**: sugestões entram no export; exclusão de conta as apaga (cascata / limpeza explícita).
- **Erros**: assinatura inválida (401), payload malformado (400), sugestão de outro usuário (404), já aceita/descartada (409), aceitar com projeto sem repo (409).
- **Contrato**: regenerar `contract/openapi.json` e os `schema.d.ts` (web e MCP).

Fora de escopo:
- UI da caixa de entrada, badge e ajuste visual de duração/prioridade (#108).
- Job de retenção de `github_webhook_delivery`.
- Sincronizar status/título entre issue e tarefa depois de aceita.
- Outros eventos do GitHub (`issues.edited`, `issues.closed`, etc.).
- Ferramentas MCP para listar/aceitar/descartar sugestões.

## Capabilities

### New Capabilities
- `github-sugestao`: webhook autenticado por HMAC, idempotência por delivery, criação e ciclo de vida das sugestões (pendente/aceita/descartada), aceitar (cria tarefa vinculada com overrides opcionais), descartar, limpeza em desinstalação/remoção de repos, sync do nome do repo, extensão do vínculo da tarefa com `githubIssueId`, e inclusão das sugestões no export LGPD.

### Modified Capabilities
<!-- Nenhuma em openspec/specs. `tarefa-github`, `projeto-github` e `integracao-github` ainda estão em changes não arquivadas. As regras novas de `github_issue_id`, limpeza e sync ficam especificadas em `github-sugestao`. -->

## Impact

- **Backend**:
  - `integracao/github`: controller/serviço de webhook, serviço de sugestões, entidade/repositório de sugestão e de delivery, HMAC, segurança `permitAll` só no POST do webhook.
  - `tarefa`: coluna `github_issue_id`, `vincularIssueGithub` e `TarefaResponse`/`TarefaExport` passam a expor o id; constraints UNIQUE/CHECK atualizadas.
  - `projeto`: reuso de `desligarReposGithub` / desligar por ids; atualização do nome pelo id.
  - `ExportResponse` / `ExportService`: lista de sugestões.
  - Migration nova (após V32).
  - Exceções e `ApiExceptionHandler` para os erros da API de sugestões.
- **Proxy**: nenhum prefixo novo (`/integracoes` já existe).
- **Contrato**: endpoints e DTOs novos; campo aditivo `githubIssueId` nas respostas de tarefa. Regenerar OpenAPI + `schema.d.ts`.
- **Web / Android / MCP**: só regeneração de tipos nesta fatia (UI na #108).
- **Dependências**: nenhuma nova.
- **Pré-requisitos**: #103–#106 (vínculo, App, repo do projeto, criar issue).
- **DoD**: regra 1+3+3 por unidade com lógica; cobertura/catraca das stacks tocadas.
