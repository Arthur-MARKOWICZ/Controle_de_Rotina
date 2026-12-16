# Proposal

## Why

Quem esquece a senha perde a conta e os dados, e o suporte vira mexer no banco à mão (issue #147, PRD-003). Hoje não existe nenhum fluxo de recuperação nem envio de e-mail no backend. A verificação de e-mail no cadastro fica fora desta change: a recuperação já só entrega o link ao dono do e-mail.

## What Changes

- Novo `POST /auth/senha/esqueci`: recebe o e-mail e **sempre** responde `202`, exista a conta ou não. Se existir, gera um token de redefinição e envia o link por e-mail (Resend).
- Novo `POST /auth/senha/redefinir`: recebe `token` + `novaSenha`, troca a senha, marca o token como usado e **revoga todos os refresh tokens** do usuário.
- Token opaco de uso único (32 bytes, só o SHA-256 no banco), TTL de 30 min; um novo pedido invalida os pendentes do usuário.
- Envio de e-mail pelo Resend via HTTP (`RestClient`), assíncrono, com falha só logada. Sem `RESEND_API_KEY` o sender não envia: em `local`/`test` loga o link; nos demais perfis loga só um aviso, sem o token.
- Rate limit nos endpoints novos (Nginx + `IpRateLimiter`) e um intervalo mínimo de 60 s entre pedidos por e-mail.
- `PUT /me` passa a revogar os refresh tokens ao trocar a senha (hoje não revoga).
- Web: telas "Esqueci a senha" e "Redefinir senha" (token no fragmento `#token=` do link) e link na tela de login.
- Mobile: link "Esqueci a senha" na tela de login que **abre a página web** no navegador, sem fluxo nativo.
- Contrato OpenAPI regenerado (`contract/openapi.json`, `schema.d.ts` do front e do MCP).

Fora de escopo: verificação de e-mail no cadastro, telas nativas e deep link no mobile, e-mail de aviso "sua senha foi alterada".

## Capabilities

### New Capabilities
- `auth-recuperacao-senha`: pedido de redefinição por e-mail, token de uso único com expiração, redefinição que derruba as sessões e resposta que não revela se o e-mail existe.
- `ui-recuperacao-senha`: telas web "Esqueci a senha" e "Redefinir senha" e o ponto de entrada no login web e no mobile.

### Modified Capabilities
- `auth-rate-limit`: os endpoints `/auth/senha/esqueci` e `/auth/senha/redefinir` passam a ser limitados por IP, além do limite por e-mail.

## Impact

- Backend: pacote `auth` (controller, service, entity/repository do token, sender de e-mail), migração `V38__senha_redefinicao_token.sql`, `UsuarioService.atualizar` (revogação), `RefreshTokenService` (método público para revogar todos), config `Resend`.
- Config: `RESEND_API_KEY`, `MAIL_FROM`, `APP_BASE_URL` em `.env.example` e `docker-compose`.
- Nginx: `limit_req` em `/auth/senha/`. O prefixo `/auth` já está no proxy (`vite.config.ts`, `nginx.conf`, `API_PROXY.md`); as rotas `/esqueci-senha` e `/redefinir-senha` são do SPA e não entram na API.
- Frontend: `src/auth/pages`, `src/auth/api`, rotas em `App.tsx`.
- Mobile: `LoginTela.kt` (link que abre o navegador).
- Operação: o Resend só entrega a terceiros com domínio verificado (SPF/DKIM); sem isso o primeiro deploy fica em modo de teste.
