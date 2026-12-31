# Spec Delta

## MODIFIED Requirements

### Requirement: Telas baixadas sob demanda
O front MUST baixar o código de uma tela ou drawer somente quando sua rota for aberta. O JavaScript inicial MUST NOT conter as telas além do login, e MUST ser menor que o de antes da mudança.

#### Scenario: Abrir o login
- **WHEN** um visitante sem sessão abre `/login`
- **THEN** o formulário aparece sem baixar o código de calendário, capacidade ou hábitos

#### Scenario: Primeira visita a uma tela
- **WHEN** o usuário navega para uma tela ainda não visitada
- **THEN** o código dela é baixado naquele momento e a tela é exibida

#### Scenario: Link direto
- **GIVEN** um usuário autenticado
- **WHEN** ele abre diretamente a URL de um drawer, como `/metas/nova`
- **THEN** a lista e o drawer são exibidos
