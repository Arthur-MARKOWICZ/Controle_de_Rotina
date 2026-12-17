# Tasks

## 1. Confirmar estado das dependências

- [x] 1.1 Em `mcp/`, rodar `pnpm install --frozen-lockfile` e `pnpm ls zod @modelcontextprotocol/sdk cross-spawn`; confirmar `zod` 4.6.7, SDK ≥ 1.32.2 e `cross-spawn` ≥ 7.1.1
- [x] 1.2 Rodar `pnpm audit --prod` e confirmar zero high/critical
- [x] 1.3 Rodar `pnpm typecheck && pnpm test:coverage` e confirmar verdes

## 2. Gate no CI

- [x] 2.1 Em `.github/workflows/deploy.yml`, trocar `--audit-level=critical` por `--audit-level=high` no passo "Auditar dependências de produção do MCP" e remover o comentário `shortcut:`
- [x] 2.2 Rodar `pnpm audit --prod --audit-level=high` em `mcp/` (exit 0) e `--audit-level=low` para comparar; confirmar que o comando sai ≠ 0 quando há vulnerabilidade (ex.: simulando com lock antigo via `git stash`)
