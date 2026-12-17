# Proposal

## Why

Sem limite de memória, a JVM do backend reserva até 1/4 da RAM do host e qualquer container pode empurrar outro para o OOM killer. A VPS de 8 GB é dividida com `controle-gastos` e `vps-infra`. Issue #157 (PRD-013, severidade baixa).

## What Changes

- Backend: `mem_limit: 1g`, `memswap_limit: 1g` e `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=65 -XX:+ExitOnOutOfMemoryError` no `compose.yaml` (heap ≈ 650 MB, o resto para metaspace/threads/off-heap).
- Postgres: `mem_limit: 384m`.
- Frontend (nginx): `mem_limit: 64m`.
- Documentar os limites e como verificá-los (`docker stats`).

## Capabilities

### New Capabilities
- `limites-recursos-containers`: cada container de produção tem teto de memória e a JVM dimensiona o heap a partir dele.

### Modified Capabilities

## Impact

- `compose.yaml` (produção). Sem mudança de código, API ou contrato OpenAPI.
- Backend que ultrapassar 1 GB passa a ser morto e reiniciado (`restart: unless-stopped`) em vez de pressionar a VPS inteira.
