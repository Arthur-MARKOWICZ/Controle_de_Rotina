# Spec Delta

## Purpose

Definir o controle do formulário de hábito que permite escolher quando o app do celular deve avisar, deixando claro que o aviso depende do horário preferencial.

## ADDED Requirements

### Requirement: Bloco "Avisar no celular"
O formulário de hábito MUST exibir, abaixo do horário preferencial, o bloco "Avisar no celular" com três opções multi-seleção: "Na hora", "5 min antes" e "10 min antes". Cada opção MUST mostrar ao lado a hora calculada (horário preferencial menos a antecedência). O hint do horário MUST dizer "O app do celular avisa nesses momentos".

#### Scenario: Horas calculadas
- **GIVEN** o horário preferencial 07:00
- **WHEN** o formulário é exibido
- **THEN** as opções mostram 07:00, 06:55 e 06:50

#### Scenario: Cruza a meia-noite
- **GIVEN** o horário preferencial 00:05
- **WHEN** o formulário é exibido
- **THEN** a opção "10 min antes" mostra 23:55 com o sufixo "dia anterior"

#### Scenario: Editar hábito existente
- **GIVEN** um hábito com horário 07:00 e lembretes [0, 10]
- **WHEN** o usuário abre o formulário de edição
- **THEN** "Na hora" e "10 min antes" vêm marcadas e o switch vem ligado

### Requirement: Switch derivado
O switch do bloco MUST refletir se há ao menos uma opção marcada, sem estado próprio. Ligar o switch MUST marcar "Na hora"; desligar MUST desmarcar todas as opções.

#### Scenario: Ligar
- **GIVEN** o horário 07:00 e nenhuma opção marcada
- **WHEN** o usuário liga o switch
- **THEN** "Na hora" fica marcada

#### Scenario: Desligar
- **GIVEN** "Na hora" e "10 min antes" marcadas
- **WHEN** o usuário desliga o switch
- **THEN** nenhuma opção fica marcada

#### Scenario: Desmarcar a última opção
- **GIVEN** apenas "5 min antes" marcada
- **WHEN** o usuário a desmarca
- **THEN** o switch fica desligado

### Requirement: Bloco desabilitado sem horário
Sem horário preferencial, o bloco MUST permanecer visível e desabilitado, com o texto "Defina um horário preferencial para ativar", e o formulário MUST enviar lista vazia de lembretes.

#### Scenario: Formulário novo
- **WHEN** o usuário abre o formulário de criação sem horário
- **THEN** o bloco aparece desabilitado com o texto de orientação
- **AND** o switch e as opções não respondem a clique

#### Scenario: Definir o horário
- **GIVEN** o bloco desabilitado
- **WHEN** o usuário informa um horário
- **THEN** o bloco é habilitado com as horas calculadas e nenhuma opção marcada

### Requirement: Aviso ao limpar o horário
Ao limpar o horário com lembretes marcados, o formulário MUST avisar que os lembretes foram removidos e desmarcá-los.

#### Scenario: Limpar horário com lembretes
- **GIVEN** horário 07:00 e "Na hora" marcada
- **WHEN** o usuário aciona "Limpar horário"
- **THEN** aparece o aviso "Ao limpar o horário, os lembretes foram removidos."
- **AND** o bloco fica desabilitado e o envio leva lista vazia

#### Scenario: Limpar horário sem lembretes
- **GIVEN** horário 07:00 e nenhuma opção marcada
- **WHEN** o usuário aciona "Limpar horário"
- **THEN** nenhum aviso aparece

#### Scenario: Erro do servidor
- **WHEN** a API responde 400 "Lembrete exige horário preferencial"
- **THEN** o formulário exibe essa mensagem e mantém os valores digitados
