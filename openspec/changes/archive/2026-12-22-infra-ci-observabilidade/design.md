# Design

## Context

- `nginx.conf` do frontend repete `add_header Content-Security-Policy-Report-Only` em cada `location` de SPA; `location /` não define `Cache-Control`. O Nginx do host só faz proxy.
- `deploy.yml` tem `validate` (testes), `varredura` (só PR) e `deploy` (publica no GHCR). O lint do front não roda.
- `compose.yaml` sobe a stack de produção (front em `127.0.0.1:9080`) e exige a rede externa `monitoring`.
- O `vps-infra` já coleta `controle-rotina-backend-1:8081` e tem alertas genéricos de alvo fora, container parado e 5xx, enviados por Alertmanager.
- Os jobs `PlannerGeracaoDiariaJob`, `TarefaAtrasoJob` e `GoogleCalendarSyncJob` engolem exceções: a métrica padrão de tarefa agendada os mostra como sucesso.

## Goals / Non-Goals

**Goals:** fechar os critérios de aceite de #212, #214, #215, #216, #217 e #233 com o mínimo de peças novas.

**Non-Goals:** reformatar a base inteira; vários cenários E2E; Brotli ou CDN; mudar o deploy por pull; trocar a stack de observabilidade.

## Decisions

1. **gzip e cache no Nginx do container**, não no do host: fica versionado junto do build e é testável no CI. `gzip on` + `gzip_types` + `gzip_vary on` no nível `http` (o próprio `default.conf`). `location /assets/` com `try_files $uri =404` e `add_header Cache-Control "public, max-age=31536000, immutable"` **sem `always`**, para não cachear 404. `no-cache` em `location /`.
2. **CSP:** trocar só o nome do cabeçalho em todos os `location`, mesma política. A troca vem depois do E2E existir, que coleta `securitypolicyviolation` nos dois temas. A observação em produção continua sendo um passo manual antes do merge.
3. **Lint no CI:** passo `npm run lint` no `validate`.
4. **Java:** Spotless só com higiene (imports não usados, espaço no fim, newline final), sem formatador completo — um diff da base inteira conflitaria com todo branch aberto. SpotBugs com `threshold=High`. Os dois chamados em um passo explícito do CI (`spotless:check`, `spotbugs:check`), sem prender ao `mvn test` local. Alternativa descartada: google-java-format/palantir.
5. **Mobile:** detekt com configuração padrão e arquivo de baseline para o que já existe, em `mobile.yml`. A versão precisa suportar Kotlin 2.5.0 e JDK 25; é a primeira tarefa do grupo. Se nenhuma suportar, usar ktlint e registrar na change.
6. **E2E em pasta `e2e/` na raiz**, com `package.json` próprio: fora do Vitest, do `tsc -b` e da imagem do frontend. Job novo `e2e` no `deploy.yml`, só em `pull_request` (como `varredura`), com `docker network create monitoring`, `docker compose up -d --build --wait` e segredos descartáveis.
7. **Proxy:** um cenário não passa por todos os prefixos. Um teste separado lê os paths de `contract/openapi.json` e faz uma requisição com `Accept: application/json` para cada prefixo, falhando se a resposta for HTML. Lista vem do contrato, então prefixo novo entra sozinho.
8. **Alertas:** em `infra/observabilidade/` só o que falta (memória do backend/postgres acima de 90% do limite por 10 min; falha de job), mais o painel. Alvo fora e 5xx já existem no `vps-infra` e não são duplicados. Regras testadas com `promtool test rules` no CI. O `vps-infra` passa a carregar `rules/*.yml`.
9. **Falha de job:** contador `rotina.job.falhas{job}` nos `catch` existentes, registrado em 0 na subida (senão `increase()` perde a primeira falha). `RefreshTokenLimpezaJob` deixa a exceção subir e é coberto por `tasks_scheduled_execution_seconds_count` com erro — conferir a métrica no apply.
10. **Templates:** issue forms YAML com critérios de aceite obrigatórios; PR em Markdown com contrato, proxy, 1+3+3 e benchmark.

## Risks / Trade-offs

- [CSP bloqueia algo só visto em produção] → observar o console antes; reverter é uma linha + rebuild.
- [E2E instável ou acima de 5 min] → um cenário, esperas por estado, cache de camadas do Docker; `timeout-minutes: 10`.
- [Cookie `Secure` em `http://localhost`] → o Chromium trata localhost como seguro; confirmar no primeiro E2E.
- [SpotBugs/detekt sem suporte a Java 25/Kotlin 2.5] → verificar antes de configurar o CI.
- [BREACH com gzip em JSON] → risco baixo aqui (tokens não vêm junto de entrada refletida); aceito.
- [Regras versionadas aqui e carregadas em outro repo ficam desatualizadas] → passo de cópia documentado no `infra/observabilidade/README.md`.

## Migration Plan

Ordem: lint/análise → Nginx (gzip/cache) → E2E → CSP → alertas → templates. Cada grupo pode ser um PR próprio. Rollback: reverter o commit; o puxador publica a imagem anterior.

## Open Questions

- LICENSE (fora desta change até o dono decidir).
