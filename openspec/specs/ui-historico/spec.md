# ui-historico Specification

## Purpose
Definir a página `/historico`: visões Dia e Semana, seletor Resumo/Tabela, comparação com o período anterior, calibração e estados de erro e vazio.

## Requirements

### Requirement: Seletor Resumo / Tabela
Além de Dia/Semana, a página MUST oferecer o seletor "Resumo | Tabela" nas visões Dia e Semana. A escolha MUST ser lembrada entre visitas. O padrão é Resumo. A visão Marcos MUST NOT mostrar o seletor nem alterar a escolha.

#### Scenario: Escolha lembrada
- **GIVEN** o usuário escolheu Tabela
- **WHEN** volta à página depois
- **THEN** a Tabela já vem selecionada

#### Scenario: Padrão
- **WHEN** o usuário abre a página pela primeira vez
- **THEN** o Resumo está selecionado

#### Scenario: Passar pela visão Marcos
- **GIVEN** o usuário escolheu Tabela
- **WHEN** abre a visão Marcos e volta para Semana
- **THEN** o seletor não aparece em Marcos e a Tabela continua selecionada na volta

### Requirement: Conteúdo de Resumo e de Tabela
Resumo MUST mostrar as 4 métricas com a referência de comparação uma única vez no cabeçalho do card ("comparado à semana passada" ou "ao dia anterior") e a variação em chip por métrica, mais o gráfico de XP na semana. Tabela MUST mostrar uma linha por dia da semana (tarefas, blocos, tempo, XP) e uma linha de total com a variação; na visão Dia MUST listar os blocos concluídos do dia.

#### Scenario: Resumo semanal
- **WHEN** a página abre na semana em Resumo
- **THEN** o cabeçalho do card diz "comparado à semana passada" uma vez e cada métrica mostra só o chip (ex.: +20%)

#### Scenario: Tabela semanal
- **WHEN** o usuário escolhe Tabela
- **THEN** aparecem 7 linhas e o total com variação, carregados com uma única chamada de série diária

#### Scenario: Visão Dia em tabela
- **WHEN** o usuário está em Dia e escolhe Tabela
- **THEN** a página lista os blocos concluídos naquele dia

### Requirement: Calibração separada do período
O cartão de calibração MUST ter título de seção próprio indicando que cobre as últimas semanas e não depende do período escolhido, e MUST NOT mudar ao navegar entre períodos.

#### Scenario: Navegar entre semanas
- **WHEN** o usuário troca de semana
- **THEN** o conteúdo da calibração permanece o mesmo

### Requirement: Estados de erro e vazio
Falha de carga MUST mostrar o alerta com "Tentar de novo" e MUST NOT apagar a página. Numa recarga do MESMO período, o último conteúdo é mantido; ao trocar de visão ou período, o conteúdo de outro período MUST NOT ser mantido nem exibido sob o título do novo período (só o alerta aparece). Período sem atividade MUST mostrar as métricas com zero e a variação contra o período anterior, em vez de esconder tudo.

#### Scenario: Erro de carga
- **WHEN** a carga falha
- **THEN** aparece o alerta com "Tentar de novo"; acioná-lo refaz a carga

#### Scenario: Erro ao trocar de período
- **GIVEN** o histórico de um período carregado
- **WHEN** a carga de outro período (ou visão) falha
- **THEN** aparece só o alerta com "Tentar de novo", sem as métricas do período anterior

#### Scenario: Período vazio com anterior ativo
- **GIVEN** o período atual sem atividade e o anterior com atividade
- **WHEN** a página abre
- **THEN** as métricas mostram 0 com variação negativa

#### Scenario: Período vazio sem anterior
- **WHEN** ambos os períodos estão sem atividade
- **THEN** aparece o aviso "Ainda sem atividade neste período" com link para o plano

#### Scenario: Recarregamento ao navegar
- **WHEN** o usuário troca de semana
- **THEN** o conteúdo anterior fica visível, marcado como ocupado, até a nova carga terminar
