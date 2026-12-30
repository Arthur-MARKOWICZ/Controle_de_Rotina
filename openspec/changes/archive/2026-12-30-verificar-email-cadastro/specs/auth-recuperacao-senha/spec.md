## ADDED Requirements

### Requirement: Redefinição confirma o e-mail
Redefinir a senha pelo link MUST marcar o e-mail da conta como confirmado, pois o link prova o acesso ao endereço.

#### Scenario: Conta não confirmada redefine
- **WHEN** conclui a redefinição
- **THEN** a conta passa a confirmada

#### Scenario: Redefinição recusada
- **WHEN** o token é inválido ou a senha é fraca
- **THEN** o estado de confirmação não muda

#### Scenario: Link antigo após troca de e-mail
- **GIVEN** um pedido de redefinição enviado ao endereço anterior
- **WHEN** o e-mail é trocado e o link antigo é usado
- **THEN** a redefinição é recusada com `400` e o endereço novo continua não confirmado
