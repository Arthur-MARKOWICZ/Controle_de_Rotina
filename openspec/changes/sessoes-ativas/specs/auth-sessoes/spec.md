# auth-sessoes Specification

## Purpose
Permitir que o usuário autenticado veja as sessões web e Android da própria conta e encerre uma ou todas as outras, sem afetar agentes MCP e sem derrubar as demais sessões quando um aparelho encerrado tenta renovar.

## ADDED Requirements

### Requirement: Identidade estável da sessão
Cada login web MUST criar um `sessao_id` novo. A rotação do refresh MUST copiar `sessao_id`, `sessao_iniciada_em` e `dispositivo` para o sucessor, atualizando `dispositivo` se o cliente informar um resumo válido. Token ativo sem `sessao_id` MUST receber atribuição preguiçosa. `OrigemSessao` MUST continuar só `WEB`/`MCP`. O cabeçalho `X-Cliente: android/<versão>` MUST ser só informativo: formato validado, tamanho limitado, nunca usado para autorização. O sistema MUST NOT gravar IP.

#### Scenario: Rotação preserva id e início
- **GIVEN** uma sessão web criada no login
- **WHEN** o cliente chama `POST /auth/refresh`
- **THEN** o token sucessor tem o mesmo `sessao_id` e o mesmo `sessao_iniciada_em`

#### Scenario: X-Cliente válido vira App Android
- **WHEN** o login envia `X-Cliente: android/0.1.0`
- **THEN** a sessão listada mostra dispositivo "App Android"

#### Scenario: X-Cliente inválido ou longo é ignorado
- **WHEN** o login envia `X-Cliente` fora do formato ou acima do limite
- **THEN** o login responde `200` e o dispositivo não usa esse valor bruto

### Requirement: Listar sessões ativas
`GET /auth/sessoes` MUST exigir Bearer e listar só sessões `WEB` ativas do usuário, sem agentes MCP. Cada item MUST ter `id`, `iniciadaEm`, `ultimoUsoEm`, `dispositivo` e `atual`. A sessão atual MUST vir do cookie `refresh_token` do mesmo usuário, em leitura que MUST NOT disparar reuso.

#### Scenario: Lista com sessão atual
- **GIVEN** o usuário tem duas sessões web
- **WHEN** chama `GET /auth/sessoes` com Bearer e o cookie da sessão corrente
- **THEN** recebe `200` com dois itens e exatamente um com `atual=true`

#### Scenario: Cookie ausente ou de outro usuário
- **GIVEN** Bearer válido e cookie ausente ou de outro usuário
- **WHEN** lista as sessões
- **THEN** nenhum item vem com `atual=true`

#### Scenario: Agente MCP não aparece
- **GIVEN** o usuário tem sessão web e agente MCP
- **WHEN** lista as sessões
- **THEN** só a sessão web aparece

#### Scenario: Token MCP
- **WHEN** um access token `origem=MCP` chama `GET /auth/sessoes`
- **THEN** recebe `403` com `title` "Agente sem permissão"

#### Scenario: Não autenticado
- **WHEN** `GET /auth/sessoes` é chamado sem Bearer
- **THEN** recebe `401`

### Requirement: Encerrar uma sessão
`DELETE /auth/sessoes/{id}` MUST revogar todos os tokens da cadeia com aquele `sessao_id` e `usuario_id`, com motivo `MANUAL`, e responder `204`. Sessão de outro usuário ou inexistente MUST responder `404` uniforme, sem alterar nada. Sessão já encerrada do próprio usuário MUST responder sucesso (idempotente). O access token já emitido MAY valer até expirar (no máximo 15 minutos).

#### Scenario: Encerrar sessão própria
- **GIVEN** duas sessões web do usuário
- **WHEN** encerra a outra
- **THEN** recebe `204`, ela some da lista e o refresh dela responde `401`

#### Scenario: Sessão de outro usuário
- **GIVEN** uma sessão pertence a outro usuário
- **WHEN** o autenticado tenta encerrá-la
- **THEN** recebe `404` e a sessão alheia continua ativa

#### Scenario: Encerrar duas vezes
- **GIVEN** uma sessão já encerrada do próprio usuário
- **WHEN** repete o `DELETE`
- **THEN** recebe `204`

### Requirement: Encerrar as outras sessões
`POST /auth/sessoes/revogar-outras` MUST revogar todas as sessões `WEB` do usuário exceto a atual, com motivo `MANUAL`. Agentes MCP MUST permanecer. Se a sessão atual não puder ser identificada, MUST falhar sem revogar nada.

#### Scenario: Preserva a atual e os agentes
- **GIVEN** duas sessões web e um agente MCP
- **WHEN** o usuário chama `POST /auth/sessoes/revogar-outras` com o cookie da sessão atual
- **THEN** só a sessão atual web permanece e o agente MCP continua ativo

#### Scenario: Sem sessão atual identificável
- **GIVEN** Bearer válido e cookie ausente ou de outro usuário
- **WHEN** chama `revogar-outras`
- **THEN** a resposta é de falha e nenhuma sessão é revogada

### Requirement: Refresh após revogação manual
Refresh com token de sessão revogada como `MANUAL`, inclusive tokens anteriores da mesma sessão já gastos na rotação, MUST responder apenas `401` e MUST NOT chamar `revogarTodos`. Essa checagem MUST ocorrer antes da janela de 10 s. Reuso verdadeiro fora da janela MUST continuar derrubando a família web. Logout MUST preservar o comportamento atual. Troca de senha MUST encerrar todas as sessões com motivo `SENHA`.

#### Scenario: Token atual revogado como MANUAL
- **GIVEN** a sessão foi encerrada manualmente e o mesmo usuário tem outra sessão web ativa
- **WHEN** o aparelho encerrado chama `POST /auth/refresh`
- **THEN** recebe `401` e a outra sessão continua ativa

#### Scenario: Token anterior da mesma sessão após MANUAL
- **GIVEN** a sessão rotacionou e depois foi encerrada como `MANUAL`
- **WHEN** o token anterior (já gasto) é apresentado
- **THEN** recebe `401` e as outras sessões do usuário continuam ativas

#### Scenario: Reuso verdadeiro
- **GIVEN** um refresh revogado por rotação há mais que a janela
- **WHEN** ele é apresentado de novo
- **THEN** a resposta é `401` e a família web do usuário é revogada

#### Scenario: Troca de senha
- **WHEN** o usuário troca a senha
- **THEN** os refresh tokens anteriores falham no próximo refresh

### Requirement: Concorrência entre rotação e revogação
Rotação e revogação da mesma sessão MUST serializar com lock Postgres sobre o `sessao_id`, filtrando sempre por `usuario_id`. Terminadas as duas operações, a sessão revogada MUST NOT ter refresh ativo, inclusive o criado pela rotação.

#### Scenario: Revogar durante a rotação
- **GIVEN** uma rotação em andamento
- **WHEN** o usuário encerra a mesma sessão ao mesmo tempo
- **THEN** ao final não resta refresh ativo dessa sessão

### Requirement: Migração e backfill
A migration MUST adicionar colunas anuláveis e preencher tokens ativos existentes. Inserts que omitem as colunas novas MUST continuar válidos.

#### Scenario: Token ativo pré-existente
- **GIVEN** um refresh ativo sem `sessao_id`
- **WHEN** a migration aplica o backfill
- **THEN** o token recebe `sessao_id` e `sessao_iniciada_em = created_at`
