## MODIFIED Requirements

### Requirement: Consulta da sessão ativa
O sistema MUST expor `GET /execucoes/ativa` que devolve a execução `EM_ANDAMENTO` do usuário autenticado, em plano `APROVADO`, `HABITO_AVULSO` ou `TAREFA_AVULSA`, sem filtro de data, no mesmo formato de item de `GET /execucoes` (`bloco`, `tarefaResumo`, `habitoResumo`, `execucao`). O objeto `execucao` MUST incluir o estado de pausa (`pausaAtiva`, `pausaIniciadaEm`, `segundosPausaAcumulados`). Sem sessão, MUST responder `204` sem corpo.

#### Scenario: Hábito avulso em andamento
- **GIVEN** o usuário iniciou um hábito fora do plano aprovado (plano `HABITO_AVULSO`)
- **WHEN** chama `GET /execucoes/ativa`
- **THEN** recebe `200` com `execucao.status = EM_ANDAMENTO`, `execucao.iniciadoEm` preenchido e `habitoResumo.id` igual ao hábito
- **AND** `tarefaResumo` é nulo

#### Scenario: Bloco do plano aprovado em andamento
- **GIVEN** um bloco de tarefa do plano `APROVADO` de hoje está `EM_ANDAMENTO`
- **WHEN** o usuário chama `GET /execucoes/ativa`
- **THEN** recebe `200` com o bloco e `tarefaResumo` preenchidos

#### Scenario: Tarefa avulsa em andamento
- **GIVEN** o usuário iniciou uma sessão de tarefa avulsa (plano `TAREFA_AVULSA`)
- **WHEN** chama `GET /execucoes/ativa`
- **THEN** recebe `200` com `tarefaResumo.id` igual à tarefa

#### Scenario: Nenhuma sessão em andamento
- **GIVEN** todas as execuções do usuário estão `CONCLUIDO`, `ABORTADO` ou não existem
- **WHEN** chama `GET /execucoes/ativa`
- **THEN** recebe `204` sem corpo

#### Scenario: Sessão iniciada no dia anterior
- **GIVEN** o usuário iniciou um hábito às 23:50 BRT de ontem e não concluiu
- **WHEN** chama `GET /execucoes/ativa` às 00:10 BRT de hoje
- **THEN** recebe `200` com essa execução

#### Scenario: Sessão de outro usuário não aparece
- **GIVEN** apenas outro usuário tem execução `EM_ANDAMENTO`
- **WHEN** o usuário autenticado chama `GET /execucoes/ativa`
- **THEN** recebe `204`

#### Scenario: Sem autenticação
- **WHEN** a chamada é feita sem token válido
- **THEN** recebe `401`

#### Scenario: Sessão ativa pausada
- **GIVEN** a execução em andamento tem pausa aberta
- **WHEN** o usuário chama `GET /execucoes/ativa`
- **THEN** recebe `200` com `execucao.pausaAtiva = true` e `execucao.pausaIniciadaEm` preenchido
