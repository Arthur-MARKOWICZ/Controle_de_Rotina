# Spec Delta

## ADDED Requirements

### Requirement: Fluxo de dispositivo é limitado por IP
`POST /auth/dispositivo/codigo` e `POST /auth/dispositivo/token` SHALL ser contados por IP real do cliente. Em `/codigo`, o Nginx MUST tolerar a rajada de 10 além da taxa base de 5 por minuto e responder `429` após exceder, e o backend MUST permitir ao menos 20 por minuto por IP, para que o Nginx responda primeiro. Em `/token` o limite MUST comportar o polling normal de um agente (uma consulta a cada 5 segundos) sem `429`.

#### Scenario: Excesso de pedidos de código
- **WHEN** um IP faz 15 `POST /auth/dispositivo/codigo` seguidos
- **THEN** as 11 primeiras passam e a 12ª recebe `429`

#### Scenario: Polling normal passa
- **WHEN** um agente consulta `/auth/dispositivo/token` a cada 5 segundos durante 10 minutos
- **THEN** nenhuma consulta recebe `429`

#### Scenario: Backend limita acima de 20 por minuto
- **WHEN** um IP faz a 21ª requisição de `/codigo` no mesmo minuto direto no backend
- **THEN** a resposta é `429` com o título "Muitas tentativas"

### Requirement: Limites próprios para token e para consulta e decisão do código
`POST /auth/dispositivo/token` SHALL ter limitador por IP próprio, de ao menos 30 por minuto (comporta dois agentes atrás do mesmo NAT), que MUST NOT dividir balde com `/auth/login` nem com `/auth/dispositivo/codigo`. `GET /auth/dispositivo/autorizacoes/{userCode}`, `POST .../aprovar` e `POST .../negar` (casados por padrão de caminho com `{userCode}`) SHALL ter outro limitador por IP, também de ao menos 30 por minuto, separado do de login e suficiente para uso humano. Excedido o limite, a resposta MUST ser `429` com título "Muitas tentativas". O Nginx MUST aceitar ao menos o mesmo ritmo de `/token`.

#### Scenario: Token comporta dois agentes no mesmo IP
- **WHEN** um IP faz 30 `POST /auth/dispositivo/token` no mesmo minuto
- **THEN** nenhuma recebe `429`, e a 31ª recebe `429` com o título "Muitas tentativas"

#### Scenario: Token não divide balde com login
- **GIVEN** um IP que esgotou o limite de `/auth/login`
- **WHEN** esse IP chama `/auth/dispositivo/token`
- **THEN** a chamada não recebe `429`

#### Scenario: Consulta, aprovar e negar são limitados
- **WHEN** um IP faz 30 requisições somadas de consulta, aprovar e negar com `userCode` diferentes no mesmo minuto
- **THEN** a 31ª recebe `429` com o título "Muitas tentativas"
- **AND** esse excesso não bloqueia `/auth/login` do mesmo IP

#### Scenario: Uso humano normal
- **WHEN** o usuário consulta e aprova 2 códigos em um minuto
- **THEN** nenhuma requisição recebe `429`
