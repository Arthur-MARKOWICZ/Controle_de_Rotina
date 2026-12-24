# execucao-pomodoro Specification

## Purpose

Permite pausar e retomar o foco de uma execução em andamento, persistir os intervalos de pausa e descontar esse tempo do XP, da calibração e do export do titular.

## ADDED Requirements

### Requirement: Pausar execução em andamento
O sistema MUST expor `POST /execucoes/{id}/pausar` autenticado. Só a execução do próprio usuário, `EM_ANDAMENTO` e em plano executável MUST aceitar a pausa. A resposta MUST ser `200` com `ExecucaoResponse` em que `pausaAtiva` é verdadeiro, `pausaIniciadaEm` é o instante da pausa e `segundosPausaAcumulados` inclui só pausas já encerradas.

#### Scenario: Pausar sessão em foco
- **GIVEN** uma execução `EM_ANDAMENTO` sem pausa aberta
- **WHEN** o dono chama `POST /execucoes/{id}/pausar`
- **THEN** recebe `200` com `pausaAtiva = true` e `pausaIniciadaEm` preenchido
- **AND** a execução continua `EM_ANDAMENTO`

#### Scenario: Pausar execução já pausada
- **GIVEN** a execução já tem pausa aberta
- **WHEN** o dono chama pausar de novo
- **THEN** recebe `409` com ProblemDetail identificando pausa já ativa
- **AND** a pausa original permanece aberta

#### Scenario: Pausar execução encerrada
- **GIVEN** a execução está `CONCLUIDO` ou `ABORTADO`
- **WHEN** o dono chama pausar
- **THEN** recebe `409` com título de execução não em andamento
- **AND** nenhuma pausa nova é gravada

#### Scenario: Pausar execução de outro usuário
- **WHEN** um usuário chama pausar na execução de outro
- **THEN** recebe `404` com título de execução não encontrada
- **AND** a execução alheia não muda

#### Scenario: Pausar sem autenticação
- **WHEN** a chamada é feita sem token válido
- **THEN** recebe `401`

### Requirement: Retomar foco após pausa
O sistema MUST expor `POST /execucoes/{id}/retomar` autenticado. Só execução `EM_ANDAMENTO` com pausa aberta MUST aceitar a retomada. A pausa MUST ser encerrada no instante da retomada e o tempo dela MUST somar em `segundosPausaAcumulados`.

#### Scenario: Retomar após pausa
- **GIVEN** uma execução `EM_ANDAMENTO` com pausa aberta
- **WHEN** o dono chama `POST /execucoes/{id}/retomar`
- **THEN** recebe `200` com `pausaAtiva = false` e `pausaIniciadaEm` nulo
- **AND** `segundosPausaAcumulados` aumenta com a duração da pausa encerrada

#### Scenario: Retomar sem pausa aberta
- **GIVEN** a execução está em foco, sem pausa aberta
- **WHEN** o dono chama retomar
- **THEN** recebe `409` com ProblemDetail identificando que não há pausa ativa
- **AND** nenhum intervalo é alterado

#### Scenario: Retomar execução encerrada
- **GIVEN** a execução já foi concluída ou abortada
- **WHEN** o dono chama retomar
- **THEN** recebe `409` de execução não em andamento

#### Scenario: Retomar execução de outro usuário
- **WHEN** um usuário chama retomar na execução de outro
- **THEN** recebe `404`
- **AND** a pausa alheia, se houver, permanece aberta

### Requirement: Estado de pausa na resposta da execução
Toda `ExecucaoResponse` MUST incluir `pausaAtiva` (boolean), `pausaIniciadaEm` (instante ou nulo) e `segundosPausaAcumulados` (inteiro ≥ 0). Sem pausas, os valores MUST ser `false`, `null` e `0`. Clientes que ignoram campos desconhecidos MUST continuar funcionando.

#### Scenario: Sessão ativa em pausa após recarregar
- **GIVEN** o usuário pausou a execução e recarrega a página
- **WHEN** chama `GET /execucoes/ativa`
- **THEN** recebe `200` com `execucao.pausaAtiva = true`, `pausaIniciadaEm` preenchido e o acumulado das pausas já encerradas

#### Scenario: Sessão ativa em foco
- **GIVEN** a execução está `EM_ANDAMENTO` sem pausa aberta e já teve uma pausa de 5 minutos
- **WHEN** chama `GET /execucoes/ativa`
- **THEN** `pausaAtiva` é falso, `pausaIniciadaEm` é nulo e `segundosPausaAcumulados` é 300

#### Scenario: Execução sem pausas
- **GIVEN** uma execução iniciada por cliente que nunca pausou
- **WHEN** a API devolve a execução
- **THEN** os três campos vêm com os valores padrão de ausência de pausa

### Requirement: Encerrar pausa ao concluir ou abortar
Se o usuário concluir ou abortar uma execução com pausa aberta, o sistema MUST fechar essa pausa no instante do encerramento. O tempo de foco parcial MUST contar normalmente. Nenhuma pausa MUST contar como tempo executado.

#### Scenario: Concluir durante a pausa
- **GIVEN** a execução está pausada após 20 minutos de foco
- **WHEN** o usuário conclui
- **THEN** a pausa é fechada no instante da conclusão
- **AND** o XP usa só os minutos de foco, sem o intervalo pausado

#### Scenario: Abortar durante a pausa
- **GIVEN** a execução está pausada
- **WHEN** o usuário aborta
- **THEN** a pausa é fechada e a execução fica `ABORTADO`
- **AND** nenhum XP de bloco é concedido

### Requirement: XP e calibração descontam pausas
O cálculo de minutos efetivos do timer e a soma usada no bônus da tarefa MUST descontar o total de pausas da execução. A calibração MUST usar o tempo real já descontado das pausas. Conclusão direta e minutos informados MUST permanecer inalterados.

#### Scenario: XP só com tempo de foco
- **GIVEN** um bloco de 60 min com 30 min de relógio e 10 min de pausa
- **WHEN** o usuário conclui
- **THEN** os minutos efetivos correspondem a 20 min de foco

#### Scenario: Calibração ignora pausa
- **GIVEN** uma amostra cujo intervalo bruto seria outlier só por causa da pausa
- **WHEN** o usuário consulta a calibração
- **THEN** a amostra entra com o tempo real sem a pausa

### Requirement: Export LGPD inclui pausas
O export do titular MUST incluir os intervalos de pausa das execuções do usuário, com início, fim (nulo se aberta) e identificadores.

#### Scenario: Export com pausa
- **GIVEN** o usuário tem uma execução com pausa gravada
- **WHEN** chama o export
- **THEN** o arquivo contém essa pausa
- **AND** pausas de outro usuário não aparecem
