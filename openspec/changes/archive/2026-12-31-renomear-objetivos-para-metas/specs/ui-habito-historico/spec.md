# Spec Delta

## MODIFIED Requirements

### Requirement: Sinalização de tempo suficiente
Cada linha do histórico MUST indicar por texto, e não só por cor, se o tempo foi suficiente. Linha insuficiente MUST mostrar quantos minutos faltaram.

#### Scenario: Tempo suficiente
- **GIVEN** um dia com `suficiente` verdadeiro
- **WHEN** a linha é exibida
- **THEN** aparece o rótulo "Alvo atingido"

#### Scenario: Tempo insuficiente
- **GIVEN** um dia com 25 de 30 minutos
- **WHEN** a linha é exibida
- **THEN** aparece o rótulo "Faltaram 5 min"

#### Scenario: Concluir direto antigo sem tempo
- **GIVEN** um dia com `origem` `TIMER` e `minutosDedicados` 0 (concluído direto antes desta mudança)
- **WHEN** a linha é exibida
- **THEN** aparece "Tempo não registrado" no lugar de minutos e de "Faltaram"
