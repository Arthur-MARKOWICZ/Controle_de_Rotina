# mcp-autorizacao-dispositivo Specification

## MODIFIED Requirements

### Requirement: Renovação simultânea não derruba a sessão
Se o refresh foi revogado **por rotação** há no máximo `app.security.refresh-reuse-window` (padrão 10 s), `POST /auth/refresh` SHALL responder `401` sem revogar mais nada. Fora da janela, o reuso MUST seguir como antes: sessão web revoga a família e agente MCP revoga só o `agente_id`. Logout MUST continuar como reuso. Refresh `MANUAL` MUST responder só `401`, sem revogar a família.

#### Scenario: Duas renovações simultâneas com o mesmo refresh
- **GIVEN** duas abas web com o mesmo cookie de refresh
- **WHEN** ambas chamam `POST /auth/refresh` quase ao mesmo tempo
- **THEN** uma recebe `200` com novo refresh e a outra `401`
- **AND** o refresh emitido pela vencedora continua ativo

#### Scenario: Reuso dentro da janela
- **GIVEN** um refresh revogado por rotação há 9 s
- **WHEN** ele é apresentado de novo
- **THEN** a resposta é `401` e nenhum outro token é revogado

#### Scenario: Reuso fora da janela
- **GIVEN** um refresh revogado por rotação há 11 s
- **WHEN** ele é apresentado de novo
- **THEN** a resposta é `401` e a família web do usuário é revogada (agente MCP: só o `agente_id`)

#### Scenario: Refresh revogado por logout
- **GIVEN** um refresh revogado por logout há 1 s
- **WHEN** ele é apresentado de novo
- **THEN** a resposta é `401` e a família é revogada como no reuso

#### Scenario: Refresh revogado manualmente
- **GIVEN** uma sessão web encerrada pelo usuário (`MANUAL`) e outra sessão web ativa do mesmo usuário
- **WHEN** o refresh da sessão encerrada é apresentado
- **THEN** a resposta é `401` e a outra sessão continua ativa

#### Scenario: Token anterior da mesma sessão após MANUAL
- **GIVEN** a sessão rotacionou e depois foi encerrada como `MANUAL`
- **WHEN** o token anterior (já gasto) é apresentado dentro da janela de 10 s
- **THEN** a resposta é `401` e as outras sessões do usuário continuam ativas

#### Scenario: Motivo nulo em registro antigo
- **GIVEN** um refresh revogado com `motivo_revogacao` nulo
- **WHEN** ele é apresentado de novo fora da janela
- **THEN** o reuso segue o comportamento anterior desta spec
