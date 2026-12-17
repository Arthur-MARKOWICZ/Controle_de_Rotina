# Design

## Context

O lock do MCP já resolve `zod@4.6.7`, `@modelcontextprotocol/sdk@1.32.2` e `cross-spawn@7.1.2`; `pnpm audit --prod` está limpo. O job de varredura em `deploy.yml` roda o audit do MCP só com `--audit-level=critical` (shortcut registrado quando o zod 3 ainda tinha advisory high).

## Goals / Non-Goals

**Goals:**
- Gate do CI em `high` para dependências de produção do MCP.

**Non-Goals:**
- Alterar `package.json`/lock (já conforme).
- Usar `pnpm.overrides` para `cross-spawn` (não necessário, a versão resolvida já é ≥ 7.1.1).
- Auditar devDependencies.

## Decisions

- Só trocar o nível do passo existente e remover o comentário `shortcut:`: custo mínimo, sem step novo.
- Não mexer em versões: a correção já está no lock; mexer seria ruído.

## Risks / Trade-offs

- Novo CVE high em dependência de produção passa a quebrar o CI sem mudança de código → aceito, é o comportamento desejado.
- `pnpm audit` depende do registry; indisponibilidade pode falhar o job → reexecutar.
