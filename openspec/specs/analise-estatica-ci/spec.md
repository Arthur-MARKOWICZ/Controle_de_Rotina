# analise-estatica-ci Specification

## Purpose
Impedir que violação estática nova entre na base web, Java ou Kotlin.

## Requirements

### Requirement: CI bloqueia violação estática nova
O CI SHALL falhar quando o código web, Java ou Kotlin introduzir violação das regras configuradas.

#### Scenario: Base atual
- **WHEN** o CI roda sobre a base após o ajuste inicial
- **THEN** as verificações das três stacks passam

#### Scenario: Violação no front
- **WHEN** um PR introduz um erro apontado pelo oxlint
- **THEN** o job de validação falha

#### Scenario: Violação no backend
- **WHEN** um PR introduz um import não usado ou um bug de prioridade alta do SpotBugs
- **THEN** o job de validação falha citando o arquivo

#### Scenario: Violação no mobile
- **WHEN** um PR introduz uma violação nova do detekt, fora do baseline
- **THEN** o workflow mobile falha
