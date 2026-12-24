# Proposal

## Why

Sem abrir o app, o dia planejado é esquecido, e no web não há lembrete (issue #227). O envio de e-mail já existe para a recuperação de senha e pode levar o dia até o usuário.

## What Changes

- Opção por usuário "resumo diário por e-mail", **desligada por padrão**, ligada em `/perfil/conta`.
- E-mail pela manhã (07:00 BRT) com os blocos do plano do dia e as tarefas atrasadas, em job separado do planejamento.
- `GET /me` passa a informar a opção; novo `PUT /me/resumo-email` a altera.
- Trocar o e-mail da conta desliga a opção.
- Exportação de dados e página de privacidade passam a citar a opção.

## Capabilities

### New Capabilities

- `resumo-email`: preferência e envio do resumo diário por e-mail.
- `ui-resumo-email`: ligar e desligar o resumo na tela de conta.

### Modified Capabilities

## Impact

- Backend: `usuario` (colunas novas, migração `V48`), `MeController`, `auth/email` (novo método de envio), job novo, `ExportService`.
- Contrato OpenAPI e `schema.d.ts` do front e do MCP.
- Front: `PerfilContaPage`, página de privacidade. `/me` já está no proxy.
- Sem dependência nem variável de ambiente nova: usa `RESEND_API_KEY`, `MAIL_FROM` e `APP_BASE_URL`.
