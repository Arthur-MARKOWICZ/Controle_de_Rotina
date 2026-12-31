# Spec Delta

## MODIFIED Requirements

### Requirement: Evolução só do próprio objetivo
Objetivo inexistente ou de outro usuário MUST responder 404 com `title` "Meta não encontrada", sem revelar se o objetivo existe.

#### Scenario: Objetivo de outro usuário
- **GIVEN** um objetivo de outro usuário
- **WHEN** o usuário pede a evolução dele
- **THEN** recebe 404 com `title` "Meta não encontrada"

#### Scenario: Objetivo inexistente
- **WHEN** o usuário pede a evolução de um id que não existe
- **THEN** recebe 404 com `title` "Meta não encontrada"

#### Scenario: Sem autenticação
- **WHEN** a evolução é pedida sem token válido
- **THEN** recebe 401
