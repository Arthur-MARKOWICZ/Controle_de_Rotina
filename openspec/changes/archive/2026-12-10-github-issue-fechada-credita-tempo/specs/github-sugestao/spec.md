# Spec Delta

## ADDED Requirements

### Requirement: Issue fechada credita o tempo restante da estimativa
Ao concluir a tarefa vinculada em `issues.closed`, o sistema MUST creditar como tempo concluído o restante da estimativa (`duracaoMinutos` menos o já concluído), no dia do fechamento em BRT, com o mesmo efeito de tempo, XP e cascata de uma conclusão direta manual. MUST creditar no máximo uma vez e MUST NOT ultrapassar a estimativa.

#### Scenario: Tarefa sem tempo prévio recebe a estimativa inteira
- **GIVEN** tarefa vinculada, aberta, folha, com `duracaoMinutos` 60 e nenhum tempo concluído
- **WHEN** chega `issues.closed` dessa issue
- **THEN** a resposta é 2xx
- **AND** a tarefa fica `FINALIZADA` com 60 minutos de execução concluída
- **AND** o XP da conclusão é concedido uma vez

#### Scenario: Tempo parcial prévio recebe só o restante
- **GIVEN** tarefa vinculada de 60 min com 25 min já concluídos
- **WHEN** chega `issues.closed`
- **THEN** são creditados 35 minutos
- **AND** o total concluído da tarefa é 60 minutos, nunca mais

#### Scenario: Dia do crédito é o do fechamento em BRT
- **GIVEN** o instante do processamento é 01:30 UTC de 10/12, que em BRT é 22:30 de 09/12
- **WHEN** chega `issues.closed`
- **THEN** o tempo é lançado no dia 09/12, mesmo que a tarefa tenha dia planejado diferente

#### Scenario: Reentrega do mesmo webhook
- **GIVEN** um `issues.closed` já processado com crédito de tempo
- **WHEN** chega de novo com o mesmo `X-GitHub-Delivery`
- **THEN** a resposta é 2xx
- **AND** nenhum tempo nem XP é creditado de novo

#### Scenario: Subtarefa propaga a conclusão ao pai
- **GIVEN** subtarefa vinculada, última filha aberta de um pai
- **WHEN** chega `issues.closed` da subtarefa
- **THEN** o tempo da subtarefa é creditado
- **AND** o pai segue a cascata de status do domínio

#### Scenario: Tarefa pai conclui sem crédito de tempo
- **GIVEN** tarefa vinculada com filhos não apagados
- **WHEN** chega `issues.closed`
- **THEN** a tarefa segue a regra de conclusão por status do domínio
- **AND** nenhum tempo é creditado ao pai

#### Scenario: Sem restante a creditar
- **GIVEN** tarefa vinculada aberta cujo tempo concluído já alcança a estimativa
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** nenhum tempo novo é creditado
- **AND** a tarefa fica `FINALIZADA`

#### Scenario: Tarefa cancelada não é reaberta nem recebe tempo
- **GIVEN** tarefa vinculada com status `CANCELADA`
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** o status continua `CANCELADA` e nenhum tempo é creditado

#### Scenario: Conclusão manual concorrente não duplica tempo
- **GIVEN** tarefa vinculada de 60 min que o usuário acabou de concluir manualmente, com 60 min creditados
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** o total concluído permanece 60 minutos, com uma única execução e nenhum evento de XP novo além dos da conclusão manual

#### Scenario: Tarefa bloqueada por espera não recebe tempo
- **GIVEN** tarefa vinculada bloqueada por espera
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** status e tempo da tarefa permanecem inalterados
