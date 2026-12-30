# Spec Delta

## MODIFIED Requirements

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
