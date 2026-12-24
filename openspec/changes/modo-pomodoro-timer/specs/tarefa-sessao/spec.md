## MODIFIED Requirements

### Requirement: Tempo efetivo no caminho com timer
Quando a sessão passa por `EM_ANDAMENTO` e depois `CONCLUIDO`, o sistema MUST calcular tempo efetivo com a regra existente de minutos efetivos entre `iniciadoEm` e `concluidoEm`, descontando o total de pausas da execução e limitado pela duração do bloco.

#### Scenario: Concluir após iniciar
- **GIVEN** uma execução de bloco de tarefa `EM_ANDAMENTO`
- **WHEN** o usuário conclui a execução
- **THEN** o tempo efetivo é derivado do intervalo decorrido, das pausas e da duração do bloco
- **AND** o progresso da tarefa continua somando a duração planejada do bloco concluído

#### Scenario: Concluir com pausas
- **GIVEN** uma execução de 30 minutos de relógio com 10 minutos de pausa
- **WHEN** o usuário conclui
- **THEN** o tempo efetivo usa 20 minutos de foco
