# Spec Delta

## ADDED Requirements

### Requirement: Gate local de desempenho antes do PR
Além da suíte e da cobertura, uma mudança entregue pelo fluxo automatizado MUST passar pelo benchmark local de desempenho (capacidade `benchmark-desempenho`) antes de o PR ser aberto. O benchmark MUST NOT ser exigido pelo CI.

#### Scenario: Benchmark limpo antes do PR
- **WHEN** o fluxo de entrega chega ao passo de PR
- **THEN** o benchmark já foi executado e passou

#### Scenario: CI sem benchmark
- **WHEN** o workflow de validação roda
- **THEN** não executa o benchmark de desempenho

### Requirement: Regra do benchmark documentada
`AGENTS.md` MUST documentar o comando do benchmark, o local do baseline e a regra de que só o usuário aceita um novo baseline.

#### Scenario: Agente consulta a regra
- **WHEN** um agente lê `AGENTS.md`
- **THEN** encontra o comando, o caminho do baseline e a proibição de atualizá-lo sem decisão do usuário
