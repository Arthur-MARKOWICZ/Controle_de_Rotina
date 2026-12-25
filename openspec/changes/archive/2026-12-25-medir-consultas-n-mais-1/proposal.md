# Proposal

## Why

As coleções EAGER de `Habito` (dias da semana e lembretes) custam até 2 consultas extras por hábito em toda leitura de hábitos, e nenhum teste protege as listagens contra N+1 (issue #235).

## What Changes

- Testes de integração contam as consultas SQL das listagens principais com poucos e com muitos itens e falham se a contagem crescer.
- Carga em lote do Hibernate (`default_batch_fetch_size`) elimina o N+1 das coleções de `Habito`.
- Onde os testes apontarem outro N+1, a consulta passa a ser em lote.
- Nenhuma mudança de API, contrato ou schema.

## Capabilities

### New Capabilities
- `consultas-em-listagens`: o número de consultas ao banco das listagens principais não depende da quantidade de itens.

### Modified Capabilities

Nenhuma.

## Impact

- `backend/src/main/resources/application.properties` (uma propriedade).
- Novo IT em `backend/src/test/java/com/controlerotina/`.
- Benchmark local (`infra/benchmark/benchmark.sh`) rodado antes do PR; cenários e baseline não mudam.
- Listagens cobertas: tarefas, hábitos (lista, do dia, panorama), projetos, objetivos, a decidir, execuções do dia, plano e calendário.
- Fora: tags, capacidade, reservas, sugestões do GitHub, agentes, histórico e exportação.
