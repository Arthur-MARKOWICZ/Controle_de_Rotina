# ui-habito-formulario-ordem Specification

## Purpose

Definir a ordem dos campos do formulário web de hábito e o comportamento da seção opcional "Organização", para que o essencial apareça primeiro e o primeiro hábito caiba sem rolar.

## ADDED Requirements

### Requirement: Ordem dos campos
O formulário de hábito (criar e editar) MUST apresentar os campos nesta ordem: Título, Como medir, Duração (tipo tempo) ou Unidade e Meta diária (tipo quantidade), Dias da semana, Horário preferencial com os lembretes, e por fim a seção Organização. A ordem de tab MUST coincidir com a ordem visual.

#### Scenario: Título antes de tudo
- **WHEN** o usuário abre "Novo hábito"
- **THEN** o primeiro campo é o Título e Tags e Objetivos não aparecem antes dele

#### Scenario: Tipo quantidade mantém a ordem lógica
- **GIVEN** "Por quantidade" selecionado
- **THEN** Unidade e Meta diária aparecem logo após Como medir, antes de Dias

#### Scenario: Tab segue a ordem visual
- **WHEN** o usuário navega com Tab a partir do Título
- **THEN** o foco passa por Como medir, Duração, Dias, Horário e lembretes, nessa ordem

### Requirement: Seção Organização recolhível
Tags, Objetivos e Descrição MUST ficar na seção "Organização". Ao criar, ela MUST iniciar recolhida; ao editar, MUST iniciar aberta se o hábito tiver tags, objetivos ou descrição. Recolher a seção MUST NOT descartar valores já digitados ou escolhidos, e esses valores MUST ser enviados ao salvar.

#### Scenario: Criar com a seção recolhida
- **WHEN** o usuário abre "Novo hábito"
- **THEN** a seção Organização está recolhida e o rodapé mostra "Criar hábito"

#### Scenario: Criar só com o essencial
- **WHEN** o usuário preenche Título, dias e duração e envia sem abrir Organização
- **THEN** o hábito é criado

#### Scenario: Edição com valores abre a seção
- **GIVEN** um hábito com tags, objetivos ou descrição
- **WHEN** o usuário abre a edição
- **THEN** a seção Organização está aberta com esses valores

#### Scenario: Edição sem valores mantém recolhida
- **GIVEN** um hábito sem tags, objetivos nem descrição
- **WHEN** o usuário abre a edição
- **THEN** a seção Organização está recolhida

#### Scenario: Recolher não perde o que foi digitado
- **GIVEN** uma descrição digitada na seção aberta
- **WHEN** o usuário recolhe e abre a seção de novo
- **THEN** a descrição continua preenchida e vai no envio

### Requirement: Foco inicial
Ao abrir o drawer em modo criar, o Título MUST receber foco. Em modo editar, o foco MUST NOT ser movido para o Título.

#### Scenario: Foco ao criar
- **WHEN** o drawer abre em modo criar
- **THEN** o foco está no Título

### Requirement: Erro dentro de seção recolhida
Quando a validação apontar erro num campo da seção Organização recolhida, o sistema MUST abrir a seção, exibir a mensagem junto do campo e focá-lo.

#### Scenario: Descrição inválida com seção recolhida
- **GIVEN** a seção Organização recolhida e uma descrição inválida
- **WHEN** o usuário envia o formulário
- **THEN** a seção abre, a mensagem aparece junto da descrição, o foco vai para ela e nada é enviado ao servidor
