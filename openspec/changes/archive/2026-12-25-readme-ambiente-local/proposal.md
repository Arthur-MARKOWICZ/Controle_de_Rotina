# Proposal

## Why

Issue #232 (P1). O README não apresenta o app Android, o E2E, as variáveis de ambiente nem como configurar GitHub App e Google OAuth ou rodar os testes. Além disso, o caminho que ele manda seguir não funciona num clone limpo: com `compose.yaml` (produção) e `docker-compose.yml` (local) na raiz, `docker compose up --build` escolhe o `compose.yaml`, que exige a rede externa `monitoring`, sobe em `prod` sem segredo JWT e publica outras portas.

## What Changes

- README: stack e estrutura revisadas (mobile, MCP, e2e, contract, infra), pré-requisitos, subida local, variáveis de ambiente, GitHub App, Google OAuth e como rodar os testes de cada stack.
- Os comandos locais passam a nomear o arquivo: `docker compose -f docker-compose.yml …` (README, READMEs de frontend e mobile, `API_PROXY.md`).
- `docker-compose.yml` repassa ao backend as variáveis de Google, Slack e Notion, que hoje são ignoradas na stack local mesmo preenchidas no `.env`.

Fora do escopo: `CONTRIBUTING.md`, `backend/README.md`, renomear os arquivos do Compose (o deploy depende de `compose.yaml`).

## Capabilities

### New Capabilities
- `ambiente-local`: subir e configurar a stack local a partir de um clone limpo.

### Modified Capabilities

Nenhuma.

## Impact

`README.md`, `frontend/frontend-web/README.md`, `frontend/frontend-web/API_PROXY.md`, `mobile/README.md`, `docker-compose.yml`, `.env.example` (só se faltar variável). Sem mudança em código de aplicação, API, `compose.yaml` ou CI.
