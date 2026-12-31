# Spec Delta

## MODIFIED Requirements

### Requirement: Ordem dos campos
O formulário de hábito (criar e editar) MUST apresentar os campos nesta ordem: Título, Como medir, Duração (tipo tempo) ou Unidade e Alvo diário (tipo quantidade), Dias da semana, Horário preferencial com os lembretes, e por fim a seção Organização. A ordem de tab MUST coincidir com a ordem visual.

#### Scenario: Título antes de tudo
- **WHEN** o usuário abre "Novo hábito"
- **THEN** o primeiro campo é o Título e Tags e Objetivos não aparecem antes dele

#### Scenario: Tipo quantidade mantém a ordem lógica
- **GIVEN** "Por quantidade" selecionado
- **THEN** Unidade e Alvo diário aparecem logo após Como medir, antes de Dias

#### Scenario: Tab segue a ordem visual
- **WHEN** o usuário navega com Tab a partir do Título
- **THEN** o foco passa por Como medir, Duração, Dias, Horário e lembretes, nessa ordem
