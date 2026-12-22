# Proposal

## Why

O CI não roda lint nem análise estática, nada testa front + proxy + back juntos, o Nginx do frontend não comprime nem cacheia os assets, a CSP só reporta e os alertas da aplicação não são versionados neste repositório. Esta change resolve de uma vez as issues abertas de workflow e infra: #212, #214, #215, #216, #217 e #233.

## What Changes

- **#212** Nginx do frontend: gzip para JS, CSS, JSON e SVG; `Cache-Control: immutable` em `/assets`; `no-cache` no HTML servido por `location /` (hoje sai sem cabeçalho).
- **#216** CSP passa de `Content-Security-Policy-Report-Only` para `Content-Security-Policy`. **BREAKING**: recurso fora da política passa a ser bloqueado.
- **#214** CI falha em violação nova: `npm run lint` (existe e não roda no CI), Spotless + SpotBugs no backend, detekt no mobile.
- **#215** Um cenário Playwright (cadastrar, gerar, aprovar, concluir) contra o compose, mais uma checagem de que todo prefixo do contrato passa pelo proxy. Roda em PR, em menos de 5 minutos.
- **#217** Regras de alerta e painel Grafana versionados em `infra/observabilidade/`, e contador de falhas dos jobs no backend.
- **#233** Templates de issue (feature, bug) e checklist de PR.

Fora do escopo: #213 (refatoração de código, apesar do rótulo ci-cd), #211, #232, #235 e #243 (não são de workflow/infra), #195 (PR #210 aberto) e LICENSE (decisão do dono; sem arquivo, o padrão é todos os direitos reservados).

## Capabilities

### New Capabilities
- `entrega-frontend-http`: compressão, cache e CSP do que o Nginx do frontend entrega.
- `analise-estatica-ci`: verificações estáticas que bloqueiam o CI em web, backend e mobile.
- `teste-ponta-a-ponta`: fluxo principal e proxy verificados com a stack real no CI.
- `observabilidade-alertas`: alertas e painel da aplicação versionados.
- `modelos-contribuicao`: templates de issue e de PR.

### Modified Capabilities

Nenhuma.

## Impact

- `frontend/frontend-web/nginx.conf`; `.github/workflows/deploy.yml` e `mobile.yml`; `.github/dependabot.yml`; `.github/ISSUE_TEMPLATE/`, `.github/pull_request_template.md`.
- `backend/pom.xml` e os jobs agendados; `mobile/` (Gradle); pasta nova `e2e/`; `infra/observabilidade/`.
- Repositório `vps-infra`: carregar as regras e o painel (mudança separada, commit só com ordem do usuário).
- Sem mudança de API, contrato ou banco.
