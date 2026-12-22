## Why

Hoje nada mede desempenho: a suíte cobre correção e cobertura (`qualidade-testes`), mas uma mudança que dobra a latência do planejador, vaza memória ou satura a CPU passa em todos os testes e chega ao PR. A issue #195 pede benchmarks automatizados para "entender o desempenho do projeto" durante a checagem. Como a IA abre os PRs, o ponto natural é um passo local antes do PR, que para e devolve a decisão ao usuário quando houver regressão.

## What Changes

- Novo script `infra/benchmark/benchmark.sh` que sobe a stack local (`docker-compose.yml`: Postgres + backend), cria um usuário e dados sintéticos fixos, roda a carga com k6 (imagem Docker, nada a instalar) e coleta CPU/RAM do container do backend com `docker stats`.
- Cenários de carga sobre os endpoints quentes: `/planos` (planejador), `/calendario`, `/tarefas` e `/habitos` (listagens).
- Métricas: latência p50/p95/p99, requisições por segundo, taxa de erro, pico de RAM e CPU média/pico.
- Relatório por execução em `reports/benchmark-AAAA-MM-DD.md` (+ `.json`); `reports/` é ignorado pelo git, então é histórico local.
- Baseline versionado em `openspec/benchmark/baseline.json`, medido na mesma máquina. Só o usuário o atualiza.
- Comparação com limites de regressão. Passou do limite: o script sai com código ≠ 0.
- A skill `openspec-ship-change` ganha um passo "benchmark" antes do push/PR: se o script falhar, **para e devolve ao usuário**; nunca atualiza o baseline sozinha. Resultado resumido entra no corpo do PR.
- `AGENTS.md` documenta o comando e a regra do baseline.

Fora de escopo: benchmark no CI (ruído de runner compartilhado), front-end (Lighthouse/bundle), mobile, micro-benchmark JMH do `MotorAlocacao`, testes de estresse até quebrar.

## Capabilities

### New Capabilities
- `benchmark-desempenho`: execução local de benchmark de carga (latência, vazão, CPU, RAM), relatório em `reports/`, baseline versionado e bloqueio por regressão.

### Modified Capabilities
- `qualidade-testes`: o benchmark passa a ser um gate local de desempenho antes do PR, junto da suíte e da cobertura.

## Impact

- Novos arquivos: `infra/benchmark/` (script, cenários k6, seed), `openspec/benchmark/baseline.json`.
- `.claude/skills/openspec-ship-change/SKILL.md` (novo passo), `AGENTS.md` (comando e regra).
- Backend: nenhuma mudança de API ou DTO, logo sem regenerar `contract/openapi.json` nem novo prefixo de proxy. Usa `POST /usuarios` e `POST /auth/login` (limitados a 20/min por IP; o script cria um único usuário e reutiliza o token).
- Dependências: Docker (já exigido) e imagem `grafana/k6`.
