# Tasks

## 1. Comparador (TDD primeiro)

- [x] 1.1 Criar `infra/benchmark/comparar.test.mjs` com ≥7 cenários (1 feliz, 3 anomalias: baseline ausente, JSON malformado, cenário novo, cenário sem respostas; 3 erros: p95 +31%, req/s −26%, 5xx) incl. valor exatamente no limite; verificar: `node --test infra/benchmark` falha antes da implementação
- [x] 1.2 Implementar `infra/benchmark/comparar.mjs` e `limites.json` aplicando os limites da spec; verificar: `node --test infra/benchmark` passa
- [x] 1.3 Gerar relatório `.md` e `.json` sem sobrescrever execuções do mesmo dia (sufixo de hora); verificar: teste com duas execuções na mesma data gera dois arquivos

## 2. Stack isolada e carga

- [x] 2.1 Criar `infra/benchmark/compose.bench.yml` (project `controle-rotina-bench`, porta própria, `mem_limit` 1g, volume descartável); verificar: `docker compose config` válido e sem conflito com a stack de dev
- [x] 2.2 Criar `infra/benchmark/cenarios.js` (k6): `setup()` cadastra um usuário, faz login uma vez e popula dados fixos; cenários `/planos`, `/calendario`, `/tarefas`, `/habitos` com warm-up descartado; verificar: execução manual não recebe 429 e gera o resumo JSON
- [x] 2.3 Criar `infra/benchmark/benchmark.sh`: sobe a stack, espera `/actuator/health`, amostra `docker stats` a cada 1 s, roda k6 por Docker, chama o comparador, derruba a stack com `down -v` (inclusive em falha, via `trap`); verificar: comando termina com 0 numa execução limpa e ≠ 0 quando o backend não sobe
- [x] 2.4 Suportar `--atualizar-baseline` (única forma de escrever o baseline); verificar: sem a flag o arquivo permanece idêntico (hash) após uma execução com violação

- [x] 2.5 Piso de 3 ms no p95 e confirmação em 2ª rodada antes de bloquear; verificar: `node --test infra/benchmark/*.test.mjs` passa

## 3. Baseline e documentação

- [x] 3.1 Medir e versionar o primeiro `openspec/benchmark/baseline.json` na máquina do usuário; verificar: nova execução imediata passa sem violação
- [x] 3.2 Documentar em `AGENTS.md` o comando, o caminho do baseline e a regra "só o usuário aceita novo baseline"; verificar: seção presente com os três pontos
- [x] 3.3 Confirmar que `deploy.yml` não executa o benchmark; verificar: `grep -n benchmark .github/workflows/*.yml` sem resultado

## 4. Integração com a entrega

- [x] 4.1 Adicionar à `.claude/skills/openspec-ship-change/SKILL.md` o passo de benchmark antes do commit/PR: falha ⇒ para, mostra violações, espera decisão, nunca usa `--atualizar-baseline`; verificar: leitura do passo cobre os três comportamentos
- [x] 4.2 Incluir no modelo de corpo do PR da skill a tabela comparativa (p95, req/s, pico de RAM); verificar: passo 9 da skill referencia o relatório
- [x] 4.3 Rodar o fluxo ponta a ponta uma vez com regressão simulada (ex.: `sleep` temporário num endpoint) e confirmar o bloqueio; verificar: código de saída ≠ 0 e relatório com a violação, alteração revertida depois
