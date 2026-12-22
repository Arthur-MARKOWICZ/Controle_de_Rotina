## O que muda

<!-- Resumo e issues fechadas (Closes #...). -->

## Checklist

- [ ] **Contrato:** DTO, endpoint ou enum mudou → `openapi.json` e os `schema.d.ts` regenerados (ou não se aplica)
- [ ] **Proxy:** prefixo novo de controller em `vite.config.ts`, `nginx.conf` e `API_PROXY.md` (ou não se aplica)
- [ ] **Testes 1+3+3:** ≥ 7 cenários por unidade com lógica; limites de cobertura mantidos
- [ ] **Benchmark:** `infra/benchmark/benchmark.sh` sem regressão (ou não se aplica)
