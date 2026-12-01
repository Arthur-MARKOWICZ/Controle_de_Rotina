# Proposal

## Why

The GitHub App webhook (#107) already turns `issues.opened` into inbox suggestions, but closing a linked issue on GitHub does nothing in the app. When an issue that is already linked to a task is closed, the matching task must be concluded so the local backlog stays aligned with GitHub without a second manual step.

## What Changes

- Handle webhook event `issues` + action `closed` in the existing `POST /integracoes/github/webhook` pipeline (same HMAC and delivery idempotency as today).
- Resolve the installation’s user, find the non-deleted task linked by `github_issue_id` (fallback: repo + issue number), and conclude that task with the same domain meaning as marking a task `FINALIZADA` in the product.
- Keep webhook responses 2xx for safe no-ops: pull requests, unknown installation, no linked task, task already `FINALIZADA`/deleted, blocked-by-espera, and other non-actionable cases — never create tasks from `closed`.
- Do **not** close the GitHub issue when a task is concluded in the app (one direction only: GitHub → app).

Fora de escopo:
- `issues.reopened` (reabrir / desfazer conclusão).
- Sync de título/corpo da issue.
- Fechar a issue no GitHub a partir da conclusão da tarefa.
- UI (além do que o status `FINALIZADA` já reflete).
- Ferramentas MCP.
- Descartar sugestões `PENDENTE` quando a issue fecha sem vínculo (não essencial nesta fatia).

## Capabilities

### New Capabilities
<!-- Nenhuma: o comportamento estende o webhook e o ciclo issue↔tarefa já cobertos por `github-sugestao`. -->

### Modified Capabilities
- `github-sugestao`: passar a processar `issues.closed` concluindo a tarefa vinculada (quando existir), com as mesmas regras de autenticação/idempotência do webhook e no-ops seguros nos casos em que não há o que concluir.

## Impact

- **Backend**: `GithubWebhookService.despachar` / novo handler `issues.closed`; lookup de tarefa por vínculo GitHub no `TarefaRepository`; conclusão via caminho de domínio de status `FINALIZADA` (não sessão/`concluir-direto` — ver design).
- **API / contrato**: nenhum endpoint novo; OpenAPI inalterado se só o webhook interno mudar.
- **Proxy / UI / MCP / mobile**: nenhum prefixo ou tela nova nesta fatia.
- **Testes**: unitário + IT do webhook para `closed` (caminho feliz + anomalias + erros esperados no estilo no-op 2xx), regra 1+3+3 na unidade com lógica.
- **Pré-requisito**: webhook #107 e vínculo `github_issue_id` já na branch `github`.
