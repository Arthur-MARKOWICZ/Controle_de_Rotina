# limites-recursos-containers Specification

## Purpose
Garantir que a stack de produção não consuma memória do host além de um teto conhecido, protegendo os outros apps que dividem a VPS.

## Requirements

### Requirement: Containers de produção têm limite de memória
Os serviços `backend`, `postgres` e `frontend` da stack de produção MUST rodar com limite de memória definido (backend 1 GB, postgres 384 MB, frontend 64 MB), sem uso de swap além do limite.

#### Scenario: Limites visíveis
- **WHEN** a stack sobe e se executa `docker stats --no-stream`
- **THEN** a coluna de limite de memória de cada um dos três containers mostra o valor configurado, e não a RAM total do host

### Requirement: Heap da JVM acompanha o limite do container
A JVM do backend MUST dimensionar o heap como 65% do limite do container, deixando margem para memória fora do heap.

#### Scenario: Heap proporcional
- **WHEN** o backend inicia com limite de 1 GB
- **THEN** o heap máximo da JVM é ≈ 650 MB

#### Scenario: Uso normal estável
- **WHEN** o backend atende uso normal por tempo contínuo
- **THEN** o container não é encerrado por falta de memória e o healthcheck de readiness segue `UP`
