# Spec Delta

## MODIFIED Requirements

### Requirement: Escopo do agente
O access token emitido para uma sessão de agente (na troca do código e em toda rotação do refresh de origem `MCP`) SHALL carregar a claim `origem=MCP`; tokens de sessão web MUST NOT carregá-la. Requisições autenticadas com token `origem=MCP` SHALL poder acessar somente as rotas (método + caminho) que o cliente do MCP chama: `GET`/`POST /tarefas`, `GET`/`PATCH /tarefas/{id}`; `GET /capacidades/resolvida`, `POST /capacidades/overrides`; `GET /planos`, `POST /planos/gerar`, `POST /planos/{id}/blocos`, `DELETE /planos/{id}/blocos/{blocoId}`, `POST /planos/{id}/aprovar`; `GET /execucoes`, `POST /execucoes/iniciar`, `POST /execucoes/{id}/concluir`, `POST /execucoes/{id}/abortar`; `GET /historico/dia`, `GET /historico/semana`; `GET /me`; `GET`/`POST /habitos`, `GET`/`PATCH /habitos/{id}`, `GET /habitos/do-dia`, `POST /habitos/{id}/pausar|reativar|concluir-direto`, `POST /habitos/{id}/metrica/lancamentos`, `PUT /habitos/{id}/metrica/dia`, `GET /habitos/{id}/historico`; `GET`/`POST /decidir`, `GET`/`PATCH /decidir/{id}`, `POST /decidir/{id}/promover`; `GET`/`POST /projetos`, `GET`/`PATCH /projetos/{id}`, `POST /projetos/{id}/arquivar|reativar`; `GET`/`POST /objetivos`, `GET`/`PATCH /objetivos/{id}`, `POST /objetivos/{id}/concluir|arquivar|reabrir`, `GET /objetivos/{id}/itens`, `GET /objetivos/{id}/evolucao`, `GET`/`POST /objetivos/{id}/lancamentos`, `PATCH /objetivos/{id}/lancamentos/{lancamentoId}`; `GET`/`POST /tags`, `PATCH /tags/{id}`; e as rotas públicas `POST /auth/refresh` e `POST /auth/logout`. Qualquer outra rota (por exemplo `PUT`/`DELETE /me`, `DELETE /tarefas/{id}`, `/tarefas/{id}/github-issue` e `/tarefas/{id}/github-issue/previa` em qualquer método, `DELETE` de hábitos, itens de decidir e tags, `DELETE /objetivos/{id}/lancamentos/{lancamentoId}`, `POST /objetivos/lote`, `/projetos/{id}/reservas`, `/usuarios`, `/integracoes`, `/auth/dispositivo/**` autenticadas) MUST responder `403` com `title` "Agente sem permissão", sem executar a operação. O agente MUST NOT usar a integração GitHub do usuário. Tokens sem a claim (web) MUST continuar acessando tudo que o usuário já acessa.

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

#### Scenario: Agente não acessa integrações nem exclui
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

#### Scenario: Agente acessa itens, evolução e lançamentos de metas
- **GIVEN** um agente conectado e uma meta do usuário com alvo manual
- **WHEN** chama `GET` de itens, evolução e lançamentos, `POST` de um lançamento e `PATCH` dele
- **THEN** nenhuma resposta é `403`

#### Scenario: Agente não remove lançamento nem cria metas em lote
- **WHEN** o agente chama `DELETE /objetivos/{id}/lancamentos/{lancamentoId}` ou `POST /objetivos/lote`
- **THEN** recebe `403` com `title` "Agente sem permissão"
- **AND** o lançamento continua existindo e nenhuma meta é criada
