## ADDED Requirements

### Requirement: Ligar o resumo exige e-mail confirmado
`PUT /me/resumo-email` com `ativo = true` em conta não confirmada MUST responder `409` com título "E-mail não confirmado" sem alterar a opção. Desligar MUST ser sempre permitido. Contas que já tinham o resumo ligado antes da verificação MUST continuar recebendo.

#### Scenario: Ligar sem confirmar
- **WHEN** uma conta não confirmada tenta ligar
- **THEN** recebe `409` e a opção continua desligada

#### Scenario: Ligar após confirmar
- **WHEN** uma conta confirmada liga
- **THEN** a opção passa a ligada

#### Scenario: Conta antiga com resumo ligado
- **GIVEN** uma conta existente, não confirmada, com o resumo ligado
- **WHEN** chega o horário do envio
- **THEN** o resumo é enviado, e ela pode desligá-lo
