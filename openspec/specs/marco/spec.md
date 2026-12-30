# marco Specification

## Purpose
Reconhecer a constância do usuário com poucos marcos permanentes, de semanas cumpridas e de horas por objetivo, sem recompensa nem aviso.

## Requirements

### Requirement: Semana cumprida
Uma semana (segunda a domingo, BRT) já encerrada MUST contar como cumprida quando ao menos 3 dias dela têm plano aprovado e ao menos 80% dos minutos desses planos foram concluídos. Em cada dia MUST valer só o plano aprovado vigente, o de maior versão.

#### Scenario: Exatamente 80%
- **GIVEN** uma semana encerrada com 3 dias de plano aprovado somando 300 minutos
- **WHEN** 240 minutos foram concluídos
- **THEN** a semana conta como cumprida

#### Scenario: Logo abaixo de 80%
- **GIVEN** a mesma semana de 300 minutos
- **WHEN** 239 minutos foram concluídos
- **THEN** a semana não conta como cumprida

#### Scenario: Poucos dias planejados
- **GIVEN** uma semana encerrada com só 2 dias de plano aprovado
- **WHEN** todos os blocos foram concluídos
- **THEN** a semana não conta como cumprida

#### Scenario: Nenhum minuto planejado
- **GIVEN** uma semana encerrada sem nenhum minuto em planos aprovados
- **WHEN** a semana é avaliada
- **THEN** ela não conta como cumprida, e um dia com plano sem blocos não conta para os 3 dias

#### Scenario: Dia replanejado
- **GIVEN** um dia com dois planos aprovados, em versões diferentes
- **WHEN** a semana é avaliada
- **THEN** só os blocos da maior versão entram nos minutos planejados e concluídos

#### Scenario: Semana em andamento
- **GIVEN** a semana corrente com todos os blocos até hoje concluídos
- **WHEN** a semana é avaliada
- **THEN** ela ainda não conta

### Requirement: O que fica fora da semana cumprida
Tarefas e hábitos avulsos, rascunhos e planos descartados MUST NOT entrar nos minutos planejados nem nos concluídos.

#### Scenario: Só atividade avulsa
- **GIVEN** uma semana encerrada em que o usuário só concluiu itens avulsos
- **WHEN** a semana é avaliada
- **THEN** ela não conta como cumprida

#### Scenario: Rascunho mais novo que o aprovado
- **GIVEN** um dia com plano aprovado e um rascunho de versão maior
- **WHEN** a semana é avaliada
- **THEN** vale o plano aprovado

### Requirement: Marcos de semanas cumpridas
O sistema MUST conceder um marco quando o total de semanas cumpridas do usuário chega a 1, 4, 12, 26 e 52. O total MUST somar todas as semanas cumpridas, seguidas ou não. A data do marco MUST ser o domingo da semana que completou o total.

#### Scenario: Semanas não seguidas
- **GIVEN** 3 semanas cumpridas, depois 2 não cumpridas
- **WHEN** mais uma semana é cumprida
- **THEN** o marco de 4 semanas é concedido com a data do domingo dessa semana

#### Scenario: Abaixo do limite
- **GIVEN** 3 semanas cumpridas no total
- **WHEN** a verificação roda
- **THEN** só o marco de 1 semana existe

### Requirement: Marcos de horas por objetivo
O sistema MUST conceder um marco quando os minutos concluídos de um objetivo, na mesma conta do progresso exibido, chegam a 10, 50, 100 e 250 horas. A data MUST ser o primeiro dia em que o acumulado da evolução do objetivo atingiu o limite; sem esse dia no histórico, MUST ser o dia da verificação.

#### Scenario: Limite exato
- **GIVEN** um objetivo com 600 minutos concluídos
- **WHEN** a verificação roda
- **THEN** o marco de 10 horas é concedido com o dia em que o acumulado chegou a 600

#### Scenario: Um minuto a menos
- **GIVEN** um objetivo com 599 minutos concluídos
- **WHEN** a verificação roda
- **THEN** nenhum marco é concedido para ele

#### Scenario: Item em dois objetivos
- **GIVEN** uma tarefa de 10 horas concluída e vinculada a dois objetivos
- **WHEN** a verificação roda
- **THEN** cada objetivo recebe o próprio marco de 10 horas

#### Scenario: Minutos sem data
- **GIVEN** um objetivo com 10 horas concluídas em tarefas sem data de finalização
- **WHEN** a verificação roda
- **THEN** o marco de 10 horas é concedido com a data da verificação

### Requirement: Concessão única
Cada marco MUST ser concedido no máximo uma vez por usuário, tipo, objetivo e limite, mesmo com a verificação repetida ou concorrente. Repetir a verificação MUST NOT alterar os marcos já concedidos, inclusive a data.

#### Scenario: Verificação repetida
- **GIVEN** um usuário com o marco de 4 semanas
- **WHEN** a verificação roda de novo no mesmo dia
- **THEN** continua existindo um único marco de 4 semanas, com a mesma data

#### Scenario: Verificações concorrentes
- **WHEN** duas verificações do mesmo usuário rodam ao mesmo tempo
- **THEN** cada marco é gravado uma única vez e nenhuma termina em erro

### Requirement: Marco concedido é permanente
Um marco concedido MUST NOT ser retirado quando as horas do objetivo ou o total de semanas diminuem depois.

#### Scenario: Horas caem após desvincular item
- **GIVEN** um objetivo com o marco de 10 horas
- **WHEN** o usuário desvincula itens, o total cai para 4 horas e depois volta a 10
- **THEN** o marco original permanece e nenhum outro de 10 horas é criado

#### Scenario: Objetivo arquivado
- **GIVEN** um objetivo com marcos
- **WHEN** ele é arquivado
- **THEN** os marcos continuam na lista, com o título atual do objetivo

### Requirement: Verificação diária
O sistema MUST verificar os marcos de todos os usuários uma vez por dia, em segundo plano, considerando todo o histórico existente. A falha de um usuário MUST NOT impedir a verificação dos demais.

#### Scenario: Histórico anterior à funcionalidade
- **GIVEN** um usuário com 5 semanas cumpridas antes da primeira verificação
- **WHEN** ela roda
- **THEN** ele recebe os marcos de 1 e 4 semanas, com as datas em que foram alcançados

#### Scenario: Falha isolada
- **GIVEN** a verificação de um usuário falha
- **WHEN** a rodada continua
- **THEN** os demais usuários recebem seus marcos

### Requirement: Marco não recompensa nem avisa
Conceder um marco MUST NOT alterar o XP ou o nível, nem gerar notificação, e-mail ou mensagem.

#### Scenario: XP inalterado
- **GIVEN** um usuário com 500 XP
- **WHEN** ele recebe dois marcos
- **THEN** continua com 500 XP e o mesmo nível

### Requirement: Listar marcos
`GET /historico/marcos` MUST devolver os marcos do usuário autenticado, do mais recente ao mais antigo, com tipo, limite, data e, nos marcos de horas, o id e o título do objetivo.

#### Scenario: Lista ordenada
- **GIVEN** marcos em 09/08, 23/12 e 27/12
- **WHEN** o usuário consulta a lista
- **THEN** recebe 200 na ordem 27/12, 23/12, 09/08

#### Scenario: Sem marcos
- **WHEN** um usuário sem marcos consulta a lista
- **THEN** recebe 200 com lista vazia

#### Scenario: Marcos de outro usuário
- **GIVEN** outro usuário com marcos
- **WHEN** o usuário consulta a lista
- **THEN** nenhum marco do outro aparece

#### Scenario: Sem autenticação
- **WHEN** a chamada não traz token válido
- **THEN** responde 401

### Requirement: Consultar semanas cumpridas
`GET /historico/semanas-cumpridas` MUST devolver o total de semanas cumpridas do usuário e as 26 últimas semanas encerradas, da mais antiga à mais recente, cada uma com a data de início e se foi cumprida. Semana sem plano MUST vir como não cumprida.

#### Scenario: Conta com histórico curto
- **GIVEN** um usuário com 2 semanas de uso, ambas cumpridas
- **WHEN** consulta as semanas
- **THEN** recebe total 2 e 26 itens, só os 2 últimos cumpridos

#### Scenario: Cumprida fora da janela
- **GIVEN** 30 semanas cumpridas seguidas
- **WHEN** consulta as semanas
- **THEN** recebe total 30 e 26 itens cumpridos

#### Scenario: Virada de semana em BRT
- **GIVEN** agora é domingo 23:30 em BRT
- **WHEN** consulta as semanas
- **THEN** a semana que termina nesse domingo ainda não aparece

#### Scenario: Sem autenticação
- **WHEN** a chamada não traz token válido
- **THEN** responde 401

### Requirement: Marcos nos dados do titular
A exportação de dados do usuário MUST incluir todos os seus marcos, e a exclusão da conta MUST apagá-los.

#### Scenario: Exportação
- **GIVEN** um usuário com 3 marcos
- **WHEN** exporta seus dados
- **THEN** o arquivo traz os 3 marcos, e nenhum de outro usuário

#### Scenario: Exclusão da conta
- **GIVEN** um usuário com marcos
- **WHEN** exclui a conta
- **THEN** nenhum marco dele permanece armazenado
