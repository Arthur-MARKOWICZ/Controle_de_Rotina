# Tasks

## 1. Limites no compose

- [x] 1.1 Em `compose.yaml`, adicionar ao `backend` `mem_limit: 1g` e `JAVA_TOOL_OPTIONS: -XX:MaxRAMPercentage=65 -XX:+ExitOnOutOfMemoryError`. Verificar: `docker compose config` valida e mostra os dois valores.
- [x] 1.2 Adicionar `mem_limit: 384m` ao `postgres` e `mem_limit: 64m` ao `frontend`, e `memswap_limit` igual ao `mem_limit` nos três. Verificar: `docker compose config`.

## 2. Verificação

- [x] 2.1 Subir a stack (`docker compose up -d --build`) e conferir `docker stats --no-stream`: limites 1 GiB / 384 MiB / 64 MiB. Verificar também `docker compose logs backend` com `Picked up JAVA_TOOL_OPTIONS`.
- [x] 2.2 Exercitar o app (login, criar/concluir tarefa) e confirmar que o healthcheck do backend segue `UP` e nenhum container reiniciou (`docker compose ps`), uso do backend < 80% do limite.
