# habito-panorama Specification

## Purpose

Define o cálculo e a API do panorama de hábitos: aderência recente, sequência e classificação (em dia, atenção, parado) de cada hábito ativo do usuário.

## Requirements

### Requirement: Endpoint de panorama
O sistema MUST expor `GET /habitos/panorama`, autenticado, que devolve um item por hábito **ativo e não excluído** do usuário, com id, título, tipo, aderência dos últimos 14 dias (0 a 100), aderência dos 14 dias anteriores, sequência atual, melhor sequência, dias sem cumprimento e classificação. A lista MUST vir ordenada por risco (parado, atenção, em dia) e, dentro do grupo, pela menor aderência.

#### Scenario: Usuário com hábitos
- **GIVEN** 4 hábitos ativos do usuário
- **WHEN** ele consulta `/habitos/panorama`
- **THEN** recebe 4 itens, com os parados primeiro e os em dia por último

#### Scenario: Sem hábitos ativos
- **WHEN** o usuário não tem hábito ativo
- **THEN** recebe lista vazia com status 200

#### Scenario: Sem autenticação
- **WHEN** a chamada não traz token válido
- **THEN** o servidor responde 401 e nenhum dado é devolvido

### Requirement: Escopo do panorama
O panorama MUST considerar apenas hábitos do usuário autenticado e MUST NOT incluir hábitos pausados nem excluídos.

#### Scenario: Hábito de outro usuário
- **GIVEN** um hábito ativo de outro usuário
- **WHEN** o usuário consulta o panorama
- **THEN** esse hábito não aparece

#### Scenario: Hábito pausado
- **GIVEN** um hábito pausado do usuário
- **WHEN** ele consulta o panorama
- **THEN** o hábito não aparece

#### Scenario: Hábito excluído
- **GIVEN** um hábito excluído do usuário
- **WHEN** ele consulta o panorama
- **THEN** o hábito não aparece

### Requirement: Aderência
A aderência de uma janela MUST ser a razão entre os dias previstos (conforme os dias da semana do hábito) em que a meta foi cumprida e o total de dias previstos na janela, em porcentagem inteira arredondada para baixo. Dias previstos anteriores à criação do hábito MUST ser ignorados. Sem dias previstos na janela, a aderência MUST ser nula. Em hábito por quantidade, "cumprida" é a meta do dia atingida.

#### Scenario: Cumpriu 10 de 10 dias previstos
- **GIVEN** um hábito de seg a sex com 10 dias previstos e 10 cumpridos nos últimos 14 dias
- **WHEN** o panorama é calculado
- **THEN** a aderência é 100

#### Scenario: Hábito criado há 3 dias
- **GIVEN** um hábito criado há 3 dias com 2 dias previstos cumpridos de 3
- **WHEN** o panorama é calculado
- **THEN** a aderência considera só os 3 dias (66) e a janela anterior é nula

#### Scenario: Limite da meia-noite em BRT
- **GIVEN** um cumprimento às 23:30 BRT do último dia da janela
- **WHEN** o panorama é calculado
- **THEN** o cumprimento conta no dia BRT correto

### Requirement: Dia de hoje na aderência
Na aderência, o dia de hoje MUST entrar nos dias previstos somente se já foi cumprido, para não penalizar o que ainda dá tempo de fazer.

#### Scenario: Hoje ainda não cumprido
- **GIVEN** um hábito diário, cumprido em todos os 13 dias anteriores da janela e ainda não cumprido hoje
- **WHEN** o panorama é calculado
- **THEN** a aderência é 100 (hoje não conta como dia previsto)

#### Scenario: Hoje cumprido
- **GIVEN** o mesmo hábito, cumprido também hoje
- **WHEN** o panorama é calculado
- **THEN** hoje conta como dia previsto cumprido e a aderência é 100 sobre 14 dias

### Requirement: Classificação
O hábito MUST ser classificado como **PARADO** quando tem 7 ou mais dias corridos sem cumprimento (e foi criado há pelo menos 7 dias); como **ATENCAO** quando não está parado e a aderência dos últimos 14 dias é menor que 50 ou caiu 15 pontos ou mais em relação aos 14 dias anteriores; e **EM_DIA** nos demais casos. Hábito recém-criado sem dias previstos MUST ser EM_DIA.

#### Scenario: Parado
- **GIVEN** um hábito criado há 30 dias, último cumprimento há 9 dias
- **WHEN** o panorama é calculado
- **THEN** a classificação é PARADO

#### Scenario: Atenção por queda
- **GIVEN** aderência de 78 na janela anterior e 60 na atual
- **WHEN** o panorama é calculado
- **THEN** a classificação é ATENCAO

#### Scenario: Exatamente no limite
- **GIVEN** aderência atual 50 e queda de 14 pontos
- **WHEN** o panorama é calculado
- **THEN** a classificação é EM_DIA

#### Scenario: Hábito novo
- **GIVEN** um hábito criado há 2 dias sem cumprimento
- **WHEN** o panorama é calculado
- **THEN** a classificação é EM_DIA
