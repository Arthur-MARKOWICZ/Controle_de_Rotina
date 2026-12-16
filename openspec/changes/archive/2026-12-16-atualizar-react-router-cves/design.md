# Design

## Context

`react-router-dom@^7.18.4` resolve `react-router@7.18.4`, faixa afetada. O app usa o router só no cliente (SPA), mas o audit ainda acusa as duas CVEs. O job "Validar e testar" já roda `npm ci`, testes e build do frontend.

## Goals / Non-Goals

**Goals:**
- `npm audit --omit=dev` sem high/critical.
- Impedir regressão via CI.

**Non-Goals:**
- Corrigir a high de `undici` (dev).
- Auditar backend, MCP ou mobile.
- Adotar Dependabot/Renovate.

## Decisions

- Subir pelo range do `package.json` (`^7.18.5`) + `npm audit fix`, em vez de `overrides`: é a correção upstream e mantém o lock coerente. Se o audit apontar versão mínima diferente, usar a menor que zera o relatório.
- Gate no CI como passo logo após `npm ci` no passo "Testar frontend", reaproveitando o `working-directory` existente: custo mínimo, sem workflow novo.

## Risks / Trade-offs

- Novo CVE high publicado a qualquer momento quebra o CI sem mudança de código → aceito; é o comportamento desejado, e a correção costuma ser um `npm audit fix`.
- `npm audit` depende do registry; indisponibilidade pode falhar o build → aceito, reexecutar o job.
