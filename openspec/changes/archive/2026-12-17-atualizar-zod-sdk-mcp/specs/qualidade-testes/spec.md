# Spec Delta

## ADDED Requirements

### Requirement: Dependências de produção do MCP sem vulnerabilidade high ou critical
O CI MUST executar, em pull requests, `pnpm audit --prod --audit-level=high` em `mcp/` e MUST falhar quando houver vulnerabilidade de severidade high ou critical em dependência de produção.

#### Scenario: Dependências de produção limpas
- **WHEN** o CI roda o audit com as dependências de produção do MCP sem CVE high/critical
- **THEN** o passo termina com sucesso

#### Scenario: Dependência de produção vulnerável
- **WHEN** uma dependência de produção do MCP (direta ou transitiva, como `zod` ou `cross-spawn`) tem CVE de severidade high ou critical
- **THEN** o passo falha e o check do pull request fica vermelho, bloqueando o merge para a `main`

#### Scenario: Vulnerabilidade apenas em dependência de desenvolvimento
- **WHEN** a única vulnerabilidade high está em dependência de desenvolvimento do MCP
- **THEN** o passo não falha, pois `--prod` a ignora
