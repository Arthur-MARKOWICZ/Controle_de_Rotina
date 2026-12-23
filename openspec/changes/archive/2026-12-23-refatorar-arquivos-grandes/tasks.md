# Tasks

Cada grupo é um commit do mesmo PR. Regra comum: os testes existentes não são editados; antes de mover, anotar a cobertura do arquivo e cobrir os ramos sem teste contra o código antigo.

## 1. CapacidadePage.tsx (commit 1)

- [x] 1.1 Medir linhas e branches de `CapacidadePage.tsx` com `npm run test:coverage` e cobrir os ramos descobertos. Verificar: testes novos passam no código antigo.
- [x] 1.2 Extrair `rascunhoSemana.ts` (com testes 1+3+3), `DiaCapacidadeCard`, `ReservasDoDia` e `useReservasSemana`. Verificar: `npm test` verde sem editar testes existentes.
- [x] 1.3 Fechar o commit do grupo. Verificar: `npm run lint`, `npm run build` e `npm run test:coverage` verdes, cobertura não caiu, nenhum arquivo resultante acima de 500 linhas, e a tela conferida no navegador (editar horas, salvar, criar reserva, voltar ao padrão).

## 2. usePlanoDoDia.ts (commit 2)

- [x] 2.1 Medir linhas e branches de `usePlanoDoDia.ts` com `npm run test:coverage` e cobrir os ramos descobertos. Verificar: testes novos passam no código antigo.
- [x] 2.2 Extrair `useExecucoesDoDia`, `useBlocosDoPlano` e `useCapacidadeDoDia`, com um único `requisicaoPlano`. Verificar: `npm test` verde sem editar testes existentes.
- [x] 2.3 Fechar o commit do grupo. Verificar: `npm run lint`, `npm run build` e `npm run test:coverage` verdes, cobertura não caiu, nenhum arquivo resultante acima de 500 linhas, e a tela conferida no navegador (gerar, aprovar, iniciar, concluir, remover e desfazer).

## 3. ExecucaoService.java (commit 3)

- [x] 3.1 Medir a cobertura de `ExecucaoService.java` no JaCoCo e cobrir os ramos descobertos. Verificar: testes novos passam no código antigo.
- [x] 3.2 Extrair `ExecucaoConsulta`. Verificar: `mvn test` verde sem editar testes existentes; `contract/openapi.json` sem diferença.
- [ ] 3.3 Fechar o commit do grupo. Verificar: cobertura não caiu, nenhum arquivo resultante acima de 500 linhas e `infra/benchmark/benchmark.sh` sem regressão (o agente não atualiza o baseline).

## 4. TarefaService.java (commit 4)

- [x] 4.1 Medir a cobertura de `TarefaService.java` no JaCoCo e cobrir os ramos descobertos. Verificar: testes novos passam no código antigo.
- [x] 4.2 Extrair `TarefaLeitura` e `TarefaHierarquia`. Verificar: `mvn test` verde sem editar testes existentes; `contract/openapi.json` sem diferença.
- [ ] 4.3 Fechar o commit do grupo. Verificar: cobertura não caiu, nenhum arquivo resultante acima de 500 linhas e `infra/benchmark/benchmark.sh` sem regressão (o agente não atualiza o baseline).

## 5. TarefaDrawer.tsx (commit 5)

- [x] 5.1 Medir linhas e branches de `TarefaDrawer.tsx` com `npm run test:coverage` e cobrir os ramos descobertos. Verificar: testes novos passam no código antigo.
- [x] 5.2 Extrair `useTarefaFicha`, `useTarefaAcoes`, `TarefaNota` e o rodapé. Verificar: `npm test` verde sem editar testes existentes.
- [x] 5.3 Fechar o commit do grupo. Verificar: `npm run lint`, `npm run build` e `npm run test:coverage` verdes, cobertura não caiu, nenhum arquivo resultante acima de 500 linhas, e a tela conferida no navegador (criar, editar, descartar, excluir e restaurar).

## Benchmark (3.3 e 4.3 em aberto)

Inconclusivo em 2026-12-23: falhou na branch e também na `main` pura (máquina com carga 15-26). O usuário decidiu abrir o PR assim; o baseline não foi alterado. Cobertura e limite de 500 linhas de 3.3/4.3 foram conferidos.
