# Proposal

## Why

Hoje toda sessão dura 5 dias desde o último uso (refresh token fixo em `refresh-token-ttl: 5d`) e o login não oferece escolha. A issue 138 pede "Lembrar de mim": marcado, o usuário continua conectado por 30 dias, para não digitar a senha toda semana no próprio aparelho.

## What Changes

- `POST /auth/login` aceita o campo opcional `lembrar` (boolean, padrão `false`). Clientes que não o enviam continuam com 5 dias.
- Com `lembrar = true`, o refresh token e o cookie `refresh_token` duram 30 dias (nova configuração `refresh-token-ttl-lembrar`).
- A escolha persiste nas rotações: `POST /auth/refresh` emite o novo token com o mesmo prazo do token que ele substitui. Janela deslizante, igual à de hoje.
- A tabela `refresh_token` ganha a coluna `lembrar` (migração Flyway, `NOT NULL DEFAULT false`, que preserva os tokens existentes).
- A tela de login web ganha o checkbox "Lembrar de mim", em uma linha entre a senha e o botão Entrar (opção 1 do comparativo visual).
- Contrato: `openapi.json` e os `schema.d.ts` (front e MCP) são regenerados.
- Fora de escopo: app mobile (passa a poder enviar o campo, mas não muda), teto absoluto de 30 dias, cookie de sessão para quem desmarca, "Esqueci a senha".

## Capabilities

### New Capabilities
- `sessao-lembrar-de-mim`: duração da sessão escolhida no login (5 ou 30 dias), preservada na rotação do refresh token.
- `ui-login-lembrar-de-mim`: checkbox "Lembrar de mim" na tela de login web e o envio da escolha ao backend.

### Modified Capabilities

## Impact

- Backend: `LoginRequest`, `AuthController`, `AuthService`, `RefreshTokenService`, `RefreshCookieFactory`, `RefreshToken` (entidade), `SecurityProperties.Jwt`, `application.yml` (principal e de teste), migração `V37`.
- Contrato: `contract/openapi.json`, `frontend/frontend-web/src/api/schema.d.ts`, `mcp` (tipos gerados).
- Frontend: `LoginPage.tsx`, `authApi.ts` e seus testes.
- Sem dependências novas. A limpeza de tokens (`JANELA_RETENCAO`, 7 dias após expirar/revogar) já mede a partir de `expires_at`, então não corta tokens de 30 dias ativos.
