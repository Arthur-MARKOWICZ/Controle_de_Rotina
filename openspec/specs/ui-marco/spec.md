# ui-marco Specification

## Purpose
Mostrar os marcos no Histórico de forma discreta: no período em que aconteceram, numa lista recente e numa visão própria de longo prazo.

## Requirements

### Requirement: Marco no resumo do período
O card de resumo de Dia e de Semana MUST mostrar, no pé, uma linha por marco cuja data cai no período exibido, com o texto do marco e a data. Sem marco no período, MUST NOT mostrar nada no lugar.

#### Scenario: Semana com marcos
- **GIVEN** marcos em 23/12 e 27/12
- **WHEN** o usuário abre a semana de 21 a 27 de dezembro em Resumo
- **THEN** vê "12 semanas cumpridas · marco de 27/12" e "50h em Inglês B2 · marco de 23/12"

#### Scenario: Período sem marco
- **WHEN** o período exibido não tem marco
- **THEN** o card fica igual ao de hoje, sem linha nem espaço reservado

#### Scenario: Marco no limite da semana
- **GIVEN** um marco com data de domingo
- **WHEN** o usuário abre a semana que começa na segunda seguinte
- **THEN** o marco não aparece nela

#### Scenario: Período sem atividade com marco
- **GIVEN** um dia sem atividade, igual ao anterior, em que caiu um marco de semanas
- **WHEN** o usuário abre esse dia
- **THEN** vê o aviso de período vazio e a linha do marco

### Requirement: Marcos recentes em Dia e Semana
As visões Dia e Semana MUST mostrar, depois da calibração, a seção **Marcos** com os 5 mais recentes, indicando que ela não muda com o período. Com mais de 5 marcos, MUST oferecer **Ver todos**, que abre a visão Marcos. Sem nenhum marco, a seção MUST NOT aparecer.

#### Scenario: Mais de 5 marcos
- **GIVEN** 6 marcos
- **WHEN** o usuário abre a visão Semana
- **THEN** vê os 5 mais recentes e **Ver todos**

#### Scenario: Até 5 marcos
- **GIVEN** 5 marcos
- **WHEN** o usuário abre a visão Dia
- **THEN** vê os 5, sem **Ver todos**

#### Scenario: Nenhum marco
- **WHEN** o usuário sem marcos abre Dia ou Semana
- **THEN** a seção Marcos não aparece

#### Scenario: Navegar entre períodos
- **WHEN** o usuário troca de semana
- **THEN** a seção mantém o mesmo conteúdo, sem nova carga

### Requirement: Visão Marcos
O Histórico MUST oferecer a visão **Marcos** ao lado de Dia e Semana, com o total de semanas cumpridas, a faixa das últimas 26 semanas encerradas e a lista completa de marcos. Ela MUST NOT mostrar navegação de período, seletor Resumo/Tabela nem calibração. Semana MUST continuar sendo a visão inicial.

#### Scenario: Abrir a visão
- **GIVEN** 12 semanas cumpridas e 6 marcos
- **WHEN** o usuário escolhe **Marcos**
- **THEN** vê "12 semanas cumpridas", a faixa de 26 semanas e os 6 marcos por data

#### Scenario: Voltar ao período
- **GIVEN** o usuário estava na semana de 7 a 13 de dezembro
- **WHEN** abre Marcos e volta para Semana
- **THEN** vê a mesma semana de antes

### Requirement: Primeiro marco explicado
Sem nenhum marco, a visão Marcos MUST explicar o que é uma semana cumprida e que horas em objetivos também contam, sem cobrar nem comparar.

#### Scenario: Usuário novo
- **WHEN** um usuário sem marcos abre a visão Marcos
- **THEN** vê a explicação, com 80% do plano aprovado e o mínimo de 3 dias
- **AND** a faixa aparece com as 26 semanas vazias

### Requirement: Falha isolada dos marcos
Falha ao carregar marcos ou semanas MUST mostrar o alerta com "Tentar de novo" só na parte afetada, e MUST NOT esconder o restante do Histórico.

#### Scenario: Falha na visão Semana
- **WHEN** a carga dos marcos falha
- **THEN** o resumo, o gráfico e a calibração aparecem normalmente
- **AND** a seção Marcos mostra o alerta com "Tentar de novo"

#### Scenario: Falha só nas semanas
- **WHEN** a visão Marcos carrega a lista, mas não as semanas
- **THEN** a lista aparece e o alerta fica no lugar da faixa

### Requirement: Marcos discretos e acessíveis
Os marcos MUST NOT abrir pop-up, toast ou animação, nem mostrar quanto falta para o próximo. A faixa de semanas MUST ter alternativa textual, e a semana cumprida MUST NOT depender só da cor.

#### Scenario: Marco novo desde a última visita
- **WHEN** o usuário entra no app depois de receber um marco
- **THEN** nenhum aviso aparece; o marco só está no Histórico

#### Scenario: Leitor de tela na faixa
- **WHEN** a faixa é lida por leitor de tela
- **THEN** cada semana é anunciada com o período e se foi cumprida

#### Scenario: Celular
- **WHEN** a visão Marcos abre em 360px de largura
- **THEN** as 26 semanas e a lista cabem sem rolagem horizontal da página
