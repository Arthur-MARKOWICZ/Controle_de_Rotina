# Spec Delta

## MODIFIED Requirements

### Requirement: URL de consentimento com state assinado
`GET /integracoes/google/instalar` MUST devolver a URL de consentimento do Google com um `state` assinado pelo servidor, o escopo `calendar.app.created` e o pedido de acesso offline. Com `ocupacao=true`, ou quando o desconto já está configurado, a URL MUST pedir também `calendar.events.owned.readonly`. O `state` identifica o usuário, vale por 10 minutos e MUST NOT ser aceito por outro provedor de integração.

#### Scenario: Gera a URL
- **GIVEN** a integração configurada
- **WHEN** o usuário autenticado chama `GET /integracoes/google/instalar`
- **THEN** a resposta é 200 com uma `url` do Google que contém o `state`, o escopo `calendar.app.created` e `access_type=offline`

#### Scenario: State de outro provedor
- **GIVEN** um `state` emitido para o GitHub
- **WHEN** ele é enviado em `POST /integracoes/google/conexoes`
- **THEN** a resposta é 400 com `$.title` "State inválido" e nada é gravado

#### Scenario: Sem sessão
- **WHEN** alguém sem sessão chama `GET /integracoes/google/instalar`
- **THEN** a resposta é 401

#### Scenario: Pedir a leitura da agenda
- **WHEN** o usuário chama `GET /integracoes/google/instalar?ocupacao=true`
- **THEN** a `url` contém os escopos `calendar.app.created` e `calendar.events.owned.readonly`

### Requirement: Confirmar a conexão cria o calendário dedicado
`POST /integracoes/google/conexoes` com `code` e `state` MUST validar o `state` (mesmo usuário, dentro do prazo), trocar o `code` por tokens no Google, criar o calendário "Controle de Rotina" na conta do usuário e gravar a conexão. O refresh token MUST ser guardado cifrado e MUST NOT aparecer em nenhuma resposta, log ou export. Com conexão ativa sem a permissão de agenda, um consentimento que a concede MUST atualizar o token em vez de dar 409. A resposta é o status da conexão.

#### Scenario: Conexão confirmada
- **GIVEN** um `state` válido do usuário e um `code` aceito pelo Google
- **WHEN** o usuário chama `POST /integracoes/google/conexoes`
- **THEN** a resposta é 201 com `conectado: true`, o calendário "Controle de Rotina" existe na conta Google e a conexão fica ativa

#### Scenario: State expirado
- **GIVEN** um `state` emitido há mais de 10 minutos
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 400 com `$.title` "State inválido" e o Google não é chamado

#### Scenario: Code recusado pelo Google
- **GIVEN** um `code` já usado ou inválido
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 400 com `$.title` "Código de autorização inválido" e nenhum calendário é criado

#### Scenario: Google sem refresh token
- **GIVEN** que o Google respondeu sem refresh token
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 400 com `$.title` "Código de autorização inválido" e nada é gravado

#### Scenario: Já conectado
- **GIVEN** um usuário que já tem conexão ativa
- **WHEN** ele confirma outra conexão que não acrescenta a permissão de agenda
- **THEN** a resposta é 409 com `$.title` "Google Calendar já conectado", e nenhum segundo calendário é criado

#### Scenario: Google indisponível
- **GIVEN** que o Google responde 500 ou estoura o tempo
- **WHEN** o usuário confirma a conexão
- **THEN** a resposta é 502 com `$.title` "Google indisponível" e nada é gravado

#### Scenario: Ampliar a permissão
- **GIVEN** uma conexão ativa sem a permissão de agenda
- **WHEN** o usuário confirma um consentimento com os dois escopos
- **THEN** a resposta é 201, o calendário dedicado é mantido e `permissaoAgenda` é `true`

#### Scenario: Leitura desmarcada no consentimento
- **GIVEN** uma conexão ativa sem a permissão de agenda
- **WHEN** o usuário desmarca a leitura no Google e confirma
- **THEN** a resposta é 409 e a conexão fica como estava

### Requirement: Status da conexão
`GET /integracoes/google` MUST devolver `{ disponivel, conectado, situacao, conectadoEm, permissaoAgenda, janelaOcupacao }`; `janelaOcupacao` é `{ inicio, fim }` ou nulo. `situacao` MUST ser `ATIVA` ou `REVOGADA` quando há conexão, e nulo quando não há. O status MUST NOT trazer token, `calendarId` nem e-mail da conta Google.

#### Scenario: Sem conexão
- **GIVEN** um usuário sem conexão
- **WHEN** ele chama `GET /integracoes/google`
- **THEN** a resposta é 200 com `conectado: false` e `situacao` nulo

#### Scenario: Conexão revogada
- **GIVEN** uma conexão marcada como `REVOGADA`
- **WHEN** o usuário chama `GET /integracoes/google`
- **THEN** a resposta é 200 com `conectado: true` e `situacao: "REVOGADA"`

#### Scenario: Conexão de outro usuário
- **GIVEN** que só outro usuário tem conexão
- **WHEN** o usuário chama `GET /integracoes/google`
- **THEN** a resposta mostra `conectado: false`
