# Design

## Context

`backend/Dockerfile` usa `java -jar app.jar` sem flags; o JDK 25 é container-aware, então basta existir um limite de cgroup para `MaxRAMPercentage` ter efeito. `compose.yaml` não define limite algum.

## Goals / Non-Goals

**Goals:** teto de memória por container e heap proporcional.
**Non-Goals:** limite de CPU, tuning de GC, mudança no `docker-compose.yml` de dev, swap.

## Decisions

- **`mem_limit` (não `deploy.resources`)**: o compose é rodado com `docker compose up` (sem Swarm); `mem_limit` é respeitado ali, `deploy.resources.limits` também no Compose v2, mas `mem_limit` é mais simples e explícito.
- **`JAVA_TOOL_OPTIONS` no compose, não no Dockerfile**: o percentual só faz sentido junto do limite; mantê-los lado a lado evita divergência. Sem limite (ex.: `docker run` solto) a JVM mantém o padrão de 25%.
- **65%**: sobram ~350 MB para metaspace, threads e buffers off-heap em 1 GB.
- **`memswap_limit` = `mem_limit`**: sem swap o teto é rígido; com swap no host o container degradaria o I/O dos vizinhos em vez de ser morto.
- **`-XX:+ExitOnOutOfMemoryError`**: um OOM de heap derruba a JVM e o `restart` a recupera, em vez de ficar meio-viva.
- **Postgres 384m**: o `pg_dump` do backup roda no mesmo cgroup que as conexões e o `shared_buffers` (128 MB).
- **Recriação no deploy**: mudar `mem_limit` recria os containers; o deploy já espera o healthcheck e o rollback (`deploy-rollback`) cobre falha.
- **Postgres 384 MB / frontend 64 MB**: volume pequeno de dados e nginx estático; valores conservadores, ajustáveis se `docker stats` mostrar pressão.

## Risks / Trade-offs

- [Limite do backend apertado e OOMKill] → `restart: unless-stopped` reinicia; validar com `docker stats` sob uso normal e subir o limite se o pico passar de ~80%.
- [Postgres com 384 MB e `shared_buffers` padrão (128 MB)] → cabe; revisar se houver queries pesadas.
