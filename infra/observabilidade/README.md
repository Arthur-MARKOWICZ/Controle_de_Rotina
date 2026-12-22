# Observabilidade do Controle de Rotina

A stack (Prometheus, Alertmanager, Grafana, cAdvisor) é do repositório `vps-infra`. Aqui ficam só as
regras e o painel desta aplicação. API fora, container parado e 5xx já são alertados por lá.

- `rules/controle-rotina.yml`: memória do backend/postgres > 90% do limite por 10 min; falha de job.
- `dashboards/controle-rotina.json`: painel do Grafana (datasource `prometheus`).
- `tests/controle-rotina.test.yml`: testes das regras, rodados no CI.

## Instalação (no vps-infra, repetir a cada mudança aqui)

1. Copiar `rules/controle-rotina.yml` para `observabilidade/prometheus/`.
2. Em `observabilidade/prometheus/prometheus.yml`, acrescentar `/etc/prometheus/controle-rotina.yml` a `rule_files`.
3. Copiar `dashboards/controle-rotina.json` para `observabilidade/grafana/dashboards/`.
4. Aplicar na VPS, reiniciar o Prometheus e conferir as regras em `/rules`.

O label `application="controle-rotina"` vem do `scrape_configs` do `vps-infra`.

## Testar

A partir da raiz do repositório:

```sh
docker run --rm -v "$PWD/infra/observabilidade:/obs:ro" -w /obs --entrypoint promtool prom/prometheus:v3.5.0 test rules tests/controle-rotina.test.yml
```
