# Tasks

## 1. Atualizar dependência

- [x] 1.1 Em `frontend/frontend-web`, subir `react-router-dom` para `^7.18.5` (ou superior) e rodar `npm audit fix` atualizando `package-lock.json`; confirmar que `react-router` resolvido é ≥ 7.18.5
- [x] 1.2 Rodar `npm audit --omit=dev` e confirmar zero high/critical
- [x] 1.3 Rodar `npm run test:coverage` e `npm run build` (inclui `tsc -b`) e confirmar verdes

## 2. Gate no CI

- [x] 2.1 Em `.github/workflows/deploy.yml`, no passo "Testar frontend", adicionar `npm audit --omit=dev --audit-level=high` após `npm ci`
- [x] 2.2 Simular a falha localmente (ex.: audit com `--audit-level=low` ou lock antigo via `git stash`) para confirmar que o comando retorna código ≠ 0 quando há vulnerabilidade
