# Tasks

## 1. Stack local

- [x] 1.1 Repassar `APP_GOOGLE_*`, `APP_SLACK_*` e `APP_NOTION_TOKEN_ENCRYPTION_KEY` ao backend em `docker-compose.yml`; verificar que `docker compose -f docker-compose.yml config` mostra as variáveis do `.env` e vazias sem ele

## 2. README

- [x] 2.1 Revisar stack, estrutura e pré-requisitos (web, backend, MCP, mobile, e2e, contract, infra); verificar versões contra `pom.xml`, `package.json` e o Gradle
- [x] 2.2 Documentar a subida com `-f docker-compose.yml` e o desenvolvimento sem Docker completo (só o Postgres no Compose); verificar executando os comandos como escritos
- [x] 2.3 Documentar as variáveis de ambiente; verificar que toda chave de `.env.example` aparece no README ou no README do módulo linkado
- [x] 2.4 Documentar GitHub App e Google OAuth para ambiente local; verificar URLs de retorno e escopos contra `docs/deploy/https-producao.md` e as rotas do front
- [x] 2.5 Documentar os testes de backend, web, MCP, mobile e E2E; verificar rodando cada comando

## 3. Outros documentos

- [x] 3.1 Nomear o arquivo Compose nos comandos de `frontend/frontend-web/README.md`, `API_PROXY.md` e `mobile/README.md`; verificar com `grep -rn "docker compose" --include=*.md` que não sobrou comando local sem `-f`

## 4. Verificação

- [x] 4.1 Num clone novo, seguir só o README: subir, criar conta, entrar e conferir o health; derrubar a stack ao final
