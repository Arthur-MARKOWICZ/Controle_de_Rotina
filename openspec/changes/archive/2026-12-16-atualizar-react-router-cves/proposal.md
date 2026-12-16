# Proposal

## Why

`npm audit --omit=dev` em `frontend/frontend-web` reporta 2 vulnerabilidades **high** em `react-router` 7.0.0–7.18.4 (GHSA-2rq8-3rm6-2w8f, DoS em SSR; GHSA-qhgm-jj2j-75wj, prototype pollution no turbo-stream). O app é SPA sem SSR, então o risco real é baixo, mas qualquer scanner acusa e nada no CI impede que isso reapareça (issue #150, origem: auditoria de produção PRD-006).

## What Changes

- Subir `react-router-dom` (e o `react-router` transitivo) para ≥ 7.18.5 em `frontend/frontend-web` (`package.json` + `package-lock.json`).
- Adicionar ao CI (`deploy.yml`, job de testes) um passo `npm audit --omit=dev --audit-level=high` no frontend, para que dependência de produção com CVE high/critical quebre o build.

## Capabilities

### New Capabilities

### Modified Capabilities
- `qualidade-testes`: novo requisito de gate de segurança de dependências de produção do frontend no CI.

## Impact

- `frontend/frontend-web/package.json`, `package-lock.json`.
- `.github/workflows/deploy.yml` (um passo novo).
- Sem mudança de API/contrato nem de comportamento de tela; a suíte e o build do front devem continuar verdes.
- Premissa: o gate cobre só `--omit=dev` (a high de `undici` é de dev, fora do critério de aceite da issue) e só o frontend.
