# Proposal

## Why

Issue 197. Hoje não existe nenhuma tela de MCP: para conectar Cursor ou Claude o usuário precisa achar o `mcp/README.md`, editar `mcp.json` à mão e rodar `pnpm auth-login`, digitando e-mail e senha no terminal. A senha entra num processo fora do app (e, no fallback da tool `login`, no contexto do agente), e não há como ver ou revogar o que está conectado.

## What Changes

- **Fluxo de código de dispositivo** na API: o CLI pede um código, mostra um `user_code` curto, o usuário aprova no app já logado e o CLI recebe a sessão por polling. A senha deixa de passar pelo terminal.
- **Agentes conectados**: o refresh token passa a registrar origem (`WEB` ou `MCP`), rótulo ("Linux, Cursor") e último uso, para listar e revogar cada agente.
- **Tela `/mcp/autorizar`** no front: confere o código, mostra o que o agente pode e não pode fazer, botões Autorizar e Negar, e a lista de agentes conectados com Revogar.
- **Abas por agente** (Cursor, Claude Code, Claude Desktop) com a config pronta para copiar, com a URL da API já preenchida e o caminho do clone para colar. Fica em `/perfil/integracoes/mcp`, ligada à página Integrações.
- **CLI `controle-rotina-login`** passa a usar o código por padrão; e-mail e senha no terminal viram opção explícita (`--senha`). A tool `login` do host MCP continua como fallback.
- Limite de tentativas nos endpoints novos, no mesmo critério do login.
- Revisar o ADR-0001 e o `mcp/README.md`.

Fora de escopo: publicar o pacote no npm, MFA, novas tools no MCP, escopos por permissão (o agente herda as tools atuais), notificação por e-mail ao autorizar.

## Capabilities

### New Capabilities
- `mcp-autorizacao-dispositivo`: emissão, expiração, aprovação, negação e troca do código de dispositivo por sessão; listagem e revogação de agentes conectados.
- `mcp-login-cli`: comportamento do CLI `controle-rotina-login` com código, polling e fallback por senha.
- `ui-mcp-autorizacao`: tela de autorização por código, lista de agentes conectados e abas de configuração por agente.

### Modified Capabilities
- `auth-rate-limit`: os endpoints de dispositivo passam a ser limitados por IP real, com o mesmo critério de login.

## Impact

- **Backend** (`auth`): controller, service, entidade e migração da autorização de dispositivo; colunas novas em `refresh_token`; job de limpeza de códigos expirados; ajuste no `SecurityConfig` (rotas públicas do CLI e rotas autenticadas de aprovar/listar/revogar).
- **Contrato**: regenerar `contract/openapi.json` e os `schema.d.ts` do front e do MCP.
- **Front**: rota `/mcp/autorizar`, aba MCP em Integrações e cliente de API.
- **Proxy**: sem prefixo novo. Os endpoints ficam sob `/auth`, que já está no proxy. O prefixo de API `/mcp` é evitado de propósito, para não colidir com a rota `/mcp/autorizar` do front.
- **MCP**: `login-cli`, `login-flow`, `api-client` e README.
- **Nginx**: regra de limite para os endpoints novos.
- **Docs**: ADR-0001.
