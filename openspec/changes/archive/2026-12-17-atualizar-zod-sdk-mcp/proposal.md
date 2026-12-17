# Proposal

## Why

A issue #158 (origem: auditoria de produção PRD-015) apontava 1 critical + 2 high em `cross-spawn` (via `@modelcontextprotocol/sdk`, só Windows) e 1 high em `zod` < 4.6.6 no servidor MCP. Hoje o `pnpm-lock.yaml` já resolve `zod@4.6.7`, `@modelcontextprotocol/sdk@1.32.2` e `cross-spawn@7.1.2` (bumps do Dependabot, #179 e anteriores), e `pnpm audit --prod` em `mcp/` retorna "No known vulnerabilities found". Falta o que impede a regressão: o gate do CI no MCP ainda roda com `--audit-level=critical`, com um comentário `shortcut:` dizendo para subir a `high` após a migração para zod 4.

## What Changes

- `.github/workflows/deploy.yml`: passo "Auditar dependências de produção do MCP" passa de `--audit-level=critical` para `--audit-level=high` e o comentário `shortcut:` obsoleto é removido.
- Nenhuma mudança em `package.json`/`pnpm-lock.yaml` (já atendem o critério de aceite).
- Validação de que typecheck e testes do MCP seguem verdes com as versões atuais.

## Capabilities

### New Capabilities

### Modified Capabilities
- `qualidade-testes`: novo requisito de gate de segurança de dependências de produção do MCP no CI.

## Impact

- `.github/workflows/deploy.yml` (uma linha + remoção de comentário).
- Sem mudança de API/contrato, código do MCP ou comportamento.
- Premissas: o gate cobre só `--prod` e só o MCP; o `node_modules` local de quem ainda tem zod 3.25.76 instalado só precisa de `pnpm install` (não é mudança do repo).
