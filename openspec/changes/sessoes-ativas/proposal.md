# Proposal

## Why

Quem perde um aparelho não consegue ver nem revogar os logins abertos. A lista de agentes MCP já existe, mas as sessões web e Android não têm identidade estável, nome de dispositivo nem tela de encerramento (issue #237).

## What Changes

- Migration Flyway **V52**: colunas anuláveis em `refresh_token` (`sessao_id`, `sessao_iniciada_em`, `dispositivo`, `motivo_revogacao`) e índice parcial dos tokens ativos por `(usuario_id, sessao_id)`. Backfill dos tokens ativos. Atribuição preguiçosa na rotação para tokens sem `sessao_id`.
- Login cria `sessao_id` novo. A rotação copia `sessao_id`, `sessao_iniciada_em` e `dispositivo` (atualiza o dispositivo se o cliente informar). `OrigemSessao` continua `WEB`/`MCP`. Android identificado pelo cabeçalho informativo `X-Cliente: android/<versão>` (nunca usado para autorização). Sem IP.
- Endpoints autenticados, fora da allowlist MCP, com 403 explícito para token `origem=MCP`:
  - `GET /auth/sessoes`
  - `DELETE /auth/sessoes/{id}`
  - `POST /auth/sessoes/revogar-outras`
- Sessão atual identificada pelo hash do cookie `refresh_token`, conferindo o usuário do Bearer. Sem claim nova no JWT.
- Motivos de revogação: `ROTACAO`, `LOGOUT`, `MANUAL`, `REUSO`, `SENHA`. Refresh de sessão revogada como `MANUAL` (inclusive tokens anteriores da cadeia) responde só `401` e não derruba a família.
- Lock Postgres (`pg_advisory_xact_lock`) serializa rotação e revogação da mesma sessão.
- Web: card "Sessões ativas" em `/perfil/seguranca` e opções novas no `ConfirmDialog`.
- Android: botão e tela "Sessões ativas"; envio de `X-Cliente`.
- Contrato OpenAPI regenerado. Sem tools MCP novas.

Fora de escopo: renomear sessão, IP, geolocalização, corte imediato do access token, bugs MCP (#306, #305), melhorias em `AgentesConectados`.

## Capabilities

### New Capabilities
- `auth-sessoes`: listar e encerrar sessões web/Android da conta, com identidade estável, dispositivo e revogação manual que não derruba as outras sessões.
- `ui-sessoes-ativas`: card e tela de sessões ativas na web e no Android.

### Modified Capabilities
- `mcp-autorizacao-dispositivo`: revogação manual de sessão web não derruba a família; reuso verdadeiro e logout permanecem.

## Impact

- **Backend**: `auth` (entidade, repositório, `RefreshTokenService`, `AuthService`, controllers), migration V52, testes IT.
- **Contrato**: `contract/openapi.json` e `schema.d.ts` da web e do MCP.
- **Web**: `/perfil/seguranca`, `ConfirmDialog`, cliente `/auth/sessoes`.
- **Android**: Perfil, navegação, `ApiHttp` (`X-Cliente`).
- **MCP**: só tipos gerados; nenhuma tool nova.
- Acesso já emitido continua valendo até 15 minutos após encerrar a sessão.
