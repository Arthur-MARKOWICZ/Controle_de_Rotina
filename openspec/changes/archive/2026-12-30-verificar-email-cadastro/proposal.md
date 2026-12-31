## Why

Hoje é possível criar conta com o e-mail de outra pessoa, e um erro de digitação só é descoberto quando a recuperação de senha não chega (issue #236). O sistema não sabe se um endereço pertence a quem se cadastrou.

## What Changes

- Cadastro e troca de e-mail enviam um link de confirmação, com o mesmo mecanismo de token e envio da recuperação de senha (token opaco, só o hash no banco, uso único, expira em 24 h).
- Confirmação por página web pública, e reenvio pelo usuário autenticado, com limites de envio.
- A conta não confirmada **continua usando tudo**: nada bloqueia login, API, mobile ou MCP. O web mostra um aviso com "Reenviar" e "Corrigir e-mail".
- Ligar o resumo diário por e-mail passa a exigir e-mail confirmado. Quem já o tinha ligado continua recebendo.
- Contas existentes ficam como não confirmadas, sem bloqueio e sem envio em massa na migração.
- Redefinir a senha pelo link do e-mail também confirma o endereço.

## Capabilities

### New Capabilities
- `auth-verificacao-email`: ciclo do token de confirmação (envio, reenvio, confirmação, validade, limites) e o estado confirmado da conta.
- `ui-verificacao-email`: página de confirmação e aviso de e-mail não confirmado no web.

### Modified Capabilities
- `auth-recuperacao-senha`: redefinição concluída confirma o e-mail.
- `auth-rate-limit`: a confirmação pública entra no limite por IP.
- `resumo-email`: ligar o resumo exige e-mail confirmado.
- `ui-resumo-email`: o controle explica por que está indisponível sem confirmação.

## Impact

- Backend: migração `V51`, pacotes `auth` e `usuario`, `SecurityConfig`, `AuthRateLimitFilter`, `EnviadorEmail`.
- API: `POST /auth/email/confirmar`, `POST /me/email/verificacao`, campo `emailVerificado` em `UsuarioResponse`, `409` em `PUT /me/resumo-email`. Sem prefixo novo de proxy; o Nginx ganha um `location` exato para o limite.
- Contrato: regenerar `openapi.json` e `schema.d.ts`.
- Web: rota `/confirmar-email`, aviso no `AppShell`, `/perfil/conta`.
- Mobile e MCP: sem tela nova; o link abre no navegador.
- Operação: a entrega a terceiros depende de `RESEND_API_KEY`, `MAIL_FROM`, `APP_BASE_URL` e domínio verificado. Sem isso, ninguém confirma, e nada é bloqueado além de ligar o resumo.

## Fora de escopo

- Bloquear login ou funcionalidades de conta não confirmada.
- Apagar contas nunca confirmadas.
- Avisar contas existentes por e-mail em lote.
- Tela nativa no mobile.
