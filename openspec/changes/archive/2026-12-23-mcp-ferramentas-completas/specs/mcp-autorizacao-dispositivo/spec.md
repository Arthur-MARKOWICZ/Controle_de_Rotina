# Spec Delta

## ADDED Requirements

### Requirement: Restrições do agente em hábitos e projetos
Com token `origem=MCP`, o sistema MUST recusar concluir um hábito já concluído na data (`409`, `title` "Hábito já concluído") e MUST recusar `PATCH /projetos/{id}` que traga qualquer campo do GitHub (`403`, `title` "Agente sem permissão"). Sessões web não mudam.

#### Scenario: Retentativa de conclusão
- **WHEN** o agente conclui o mesmo hábito pela segunda vez na mesma data
- **THEN** recebe `409` e nenhuma execução nem XP novo é criado

#### Scenario: Outra data
- **WHEN** o agente conclui em uma data em que o hábito ainda não foi concluído
- **THEN** recebe `200`

#### Scenario: Campo do GitHub
- **WHEN** o agente envia `githubCriarIssueAuto` (ou `githubRepoId: null`) no `PATCH` do projeto
- **THEN** recebe `403` e o projeto não muda, inclusive os demais campos

#### Scenario: Web segue igual
- **WHEN** uma sessão web conclui o mesmo hábito duas vezes no dia
- **THEN** a segunda conclusão é aceita como hoje

### Requirement: Agente não dispara issue automática
Tarefa criada por sessão `origem=MCP` (direta ou pela promoção de item de decidir) MUST NOT gerar issue no GitHub, mesmo em projeto com issue automática ligada. A ferramenta do MCP MUST avisar na resposta que a issue não foi criada e que isso não é um erro.

#### Scenario: Agente cria tarefa em projeto com issue automática
- **WHEN** o agente cria a tarefa
- **THEN** nenhuma issue é criada e a resposta traz o aviso

#### Scenario: Web segue igual
- **WHEN** o usuário cria a tarefa pela web no mesmo projeto
- **THEN** a issue automática é criada como hoje

## MODIFIED Requirements

### Requirement: Escopo do agente
O access token emitido para uma sessão de agente (na troca do código e em toda rotação do refresh de origem `MCP`) SHALL carregar a claim `origem=MCP`; tokens de sessão web MUST NOT carregá-la. Requisições autenticadas com token `origem=MCP` SHALL poder acessar somente as rotas (método + caminho) que o cliente do MCP chama: `GET`/`POST /tarefas`, `GET`/`PATCH /tarefas/{id}`; `GET /capacidades/resolvida`, `POST /capacidades/overrides`; `GET /planos`, `POST /planos/gerar`, `POST /planos/{id}/blocos`, `DELETE /planos/{id}/blocos/{blocoId}`, `POST /planos/{id}/aprovar`; `GET /execucoes`, `POST /execucoes/iniciar`, `POST /execucoes/{id}/concluir`, `POST /execucoes/{id}/abortar`; `GET /historico/dia`, `GET /historico/semana`; `GET /me`; `GET`/`POST /habitos`, `GET`/`PATCH /habitos/{id}`, `GET /habitos/do-dia`, `POST /habitos/{id}/pausar|reativar|concluir-direto`, `POST /habitos/{id}/metrica/lancamentos`, `PUT /habitos/{id}/metrica/dia`, `GET /habitos/{id}/historico`; `GET`/`POST /decidir`, `GET`/`PATCH /decidir/{id}`, `POST /decidir/{id}/promover`; `GET`/`POST /projetos`, `GET`/`PATCH /projetos/{id}`, `POST /projetos/{id}/arquivar|reativar`; `GET`/`POST /objetivos`, `GET`/`PATCH /objetivos/{id}`, `POST /objetivos/{id}/concluir|arquivar|reabrir`; `GET`/`POST /tags`, `PATCH /tags/{id}`; e as rotas públicas `POST /auth/refresh` e `POST /auth/logout`. Qualquer outra rota (por exemplo `PUT`/`DELETE /me`, `DELETE /tarefas/{id}`, `/tarefas/{id}/github-issue` e `/tarefas/{id}/github-issue/previa` em qualquer método, `DELETE` de hábitos, itens de decidir e tags, `/projetos/{id}/reservas`, `/usuarios`, `/integracoes`, `/auth/dispositivo/**` autenticadas) MUST responder `403` com `title` "Agente sem permissão", sem executar a operação. O agente MUST NOT usar a integração GitHub do usuário. Tokens sem a claim (web) MUST continuar acessando tudo que o usuário já acessa.

#### Scenario: Agente acessa rotas da allowlist
- **GIVEN** um agente conectado com access token `origem=MCP`
- **WHEN** chama `GET /tarefas`, `GET /capacidades/resolvida`, `GET /planos`, `GET /execucoes`, `GET /historico/dia` e `GET /me`
- **THEN** nenhuma resposta é `403`

#### Scenario: Agente não altera o perfil
- **WHEN** o agente chama `PUT /me` ou `DELETE /me`
- **THEN** recebe `403` com `title` "Agente sem permissão"
- **AND** a conta não é alterada

#### Scenario: Agente não aprova outro agente
- **WHEN** o agente chama `POST /auth/dispositivo/autorizacoes/{userCode}/aprovar`
- **THEN** recebe `403` com `title` "Agente sem permissão"
- **AND** o código continua `PENDENTE`

#### Scenario: Agente não revoga agentes
- **WHEN** o agente chama `DELETE /auth/dispositivo/agentes/{id}` ou `GET /auth/dispositivo/agentes`
- **THEN** recebe `403` com `title` "Agente sem permissão"

#### Scenario: Agente não acessa integrações nem projetos
- **WHEN** o agente chama `GET /integracoes/github`, `DELETE /habitos/{id}`, `DELETE /decidir/{id}` ou `DELETE /tags/{id}`
- **THEN** recebe `403` com `title` "Agente sem permissão"

#### Scenario: Agente não cria issue no GitHub nem vê a prévia
- **WHEN** o agente chama `POST /tarefas/{id}/github-issue` ou `GET /tarefas/{id}/github-issue/previa`
- **THEN** recebe `403` com `title` "Agente sem permissão"
- **AND** nenhuma issue é criada e a integração GitHub do usuário não é consultada

#### Scenario: Agente não apaga tarefa
- **WHEN** o agente chama `DELETE /tarefas/{id}`
- **THEN** recebe `403` com `title` "Agente sem permissão" e a tarefa continua existindo

#### Scenario: A claim sobrevive à rotação
- **WHEN** o agente renova a sessão em `POST /auth/refresh`
- **THEN** o novo access token também tem `origem=MCP` e a mesma restrição

#### Scenario: Sessão web não é restringida
- **WHEN** um token de sessão web chama `PUT /me` ou `GET /auth/dispositivo/agentes`
- **THEN** a resposta não é `403` "Agente sem permissão"
