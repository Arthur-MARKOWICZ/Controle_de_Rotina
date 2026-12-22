# Design

## Context

Ver proposal.md. Estado atual relevante:
- `docker-compose.yml` (dev local) sobe Postgres + backend em `:8080`, perfil `local`, sem `mem_limit`. `compose.yaml` (produção) limita backend a 1g e Postgres a 384m.
- Endpoints autenticados por JWT (access token de 15 min). `POST /usuarios` e `POST /auth/login` têm rate limit de 20/min por IP.
- Não há ferramenta de carga instalada; Docker existe. Node 24 já é exigido pelo projeto.
- `reports/` está no `.gitignore`.

## Goals / Non-Goals

**Goals:**
- Um comando repetível que mede latência, vazão, CPU e RAM e falha em regressão grosseira.
- Lógica de comparação isolada e testável (regra "1 + 3 + 3").

**Non-Goals:**
- Valores absolutos de desempenho (variam por máquina); só comparação relativa ao baseline da mesma máquina.
- Benchmark no CI, front-end, mobile, estresse até quebrar.

## Decisions

1. **k6 via imagem Docker (`grafana/k6`)** para a carga. Alternativas: `hey`/`wrk` (sem scripting de login/token e sem thresholds por cenário), JMH (não mede RAM/CPU do processo nem req/s HTTP). k6 roda com `--network` da compose e exporta `--summary-export` em JSON.
2. **Stack isolada**: o script usa um project name próprio do Compose (`controle-rotina-bench`), com `mem_limit` do backend igual ao de produção (1g) via arquivo override `infra/benchmark/compose.bench.yml`, porta própria e volume descartável (`down -v` ao final). Assim não toca o banco de desenvolvimento. Alternativa de reutilizar a stack em uso foi descartada por poluir dados e medidas.
3. **CPU/RAM com `docker stats --no-stream`** em loop de 1 s durante a carga, gravado em CSV; o comparador extrai pico de RAM e CPU média/pico. Alternativa (cAdvisor/Prometheus) é infraestrutura demais.
4. **Autenticação**: o `setup()` do k6 cadastra um usuário, faz login uma vez e passa o token a todos os VUs (respeita o rate limit). A carga dura menos que o TTL de 15 min do access token; o cenário total fica limitado a ~5 min.
5. **Dados sintéticos fixos**: `setup()` cria quantidade fixa de tarefas, hábitos e um plano pela API (sem SQL direto), com valores determinísticos, para que execuções sejam comparáveis.
6. **Comparador em Node sem dependências** (`infra/benchmark/comparar.mjs`, testado com `node --test`): lê o resumo do k6, o CSV de recursos e o baseline, aplica os limites e gera `.md`/`.json`. Mantém a lógica de regra fora do shell, onde seria intestável. Alternativa de comparar em bash/jq foi descartada por isso.
7. **Limites** (30% p95, 25% req/s, 85% do mem_limit / +30% de RAM, qualquer 5xx) ficam num `limites.json` ao lado do script, não hardcoded; mudar limite é edição de config.
   O p95 tem também um piso absoluto de 3 ms (`p95PisoMs`): com valores de poucos ms, 30% é ruído.
   **Confirmação:** violação só de p95/req/s/RAM faz o `benchmark.sh` repetir a carga em stack nova; bloqueia a interseção (cenário + métrica). 5xx, erros, falho e sem baseline bloqueiam direto, pois não são ruído de medição. O comparador sinaliza a repetição com código 10, interno ao script.
8. **Baseline**: `openspec/benchmark/baseline.json`, versionado. Só um fluxo explícito e manual (`benchmark.sh --atualizar-baseline`) o escreve, e a skill de ship nunca passa essa flag.
9. **Integração com a ship**: novo passo na `openspec-ship-change`, depois dos testes de usuário real e antes do commit/PR; falha ⇒ parar e mostrar o relatório.

## Risks / Trade-offs

- [Ruído de máquina local gera falso positivo] → limites largos, piso de 3 ms no p95 e confirmação em 2ª rodada (dobra o tempo só quando há violação); recomendar rodar com a máquina ociosa; um warm-up descartado no início de cada cenário; o usuário decide ao bloquear.
- [Baseline desatualizado após mudança legítima de hardware/dados] → usuário reexecuta e aceita com `--atualizar-baseline`; o relatório informa o commit do baseline.
- [Primeira execução sem baseline] → falha com instrução; a task de criação do baseline é manual e faz parte desta change.
- [Execução lenta atrasa a ship] → duração total limitada (~5 min); roda uma vez por entrega.
- [Docker `stats` mede o container, não só a JVM] → é o que importa contra o `mem_limit`; documentado no relatório.

## Open Questions

- Quantidade de VUs e duração por cenário: definir na task de cenários a partir de uma primeira medição (não altera specs).
