# mcp-autorizacao-dispositivo Specification

## Purpose

Permitir que um agente local (CLI do MCP) obtenha uma sessão da conta sem que a senha passe pelo terminal: o agente pede um código, o usuário o aprova no app já logado e o agente troca o código pela sessão. Também permite listar e revogar os agentes conectados.

## Requirements

### Requirement: Emissão do código de dispositivo
`POST /auth/dispositivo/codigo` SHALL ser público e aceitar `rotulo` opcional (até 60 caracteres, aparado, somente caracteres imprimíveis: sem caracteres de controle nem de formatação, como os de direção de texto bidi). A resposta `200` MUST trazer `deviceCode` (segredo opaco, só para o agente), `userCode` no formato `XXXX-XXXX` sem caracteres ambíguos (0, O, 1, I, L), `expiraEmSegundos` igual a 600 e `intervaloSegundos` igual a 5.

#### Scenario: Código emitido
- **WHEN** o agente chama `POST /auth/dispositivo/codigo` com `rotulo` "Linux, Cursor"
- **THEN** recebe `200` com `deviceCode`, `userCode`, `expiraEmSegundos` 600 e `intervaloSegundos` 5
- **AND** nenhum token de sessão é devolvido

#### Scenario: Rótulo ausente
- **WHEN** o agente chama o endpoint sem corpo ou com `rotulo` em branco
- **THEN** recebe `200` e o agente aparece depois na lista com o rótulo "Agente MCP"

#### Scenario: Rótulo com caracteres de controle ou bidi
- **WHEN** o agente envia `rotulo` com quebra de linha, `U+202E` ou outro caractere de controle/formatação
- **THEN** recebe `400` com `title` "Rótulo inválido"
- **AND** nenhum código é criado

#### Scenario: Rótulo longo demais
- **WHEN** o agente envia `rotulo` com 61 caracteres
- **THEN** recebe `400` com `title` "Rótulo inválido"
- **AND** nenhum código é criado

### Requirement: Consulta do código pelo usuário logado
`GET /auth/dispositivo/autorizacoes/{userCode}` SHALL exigir usuário autenticado e devolver `rotulo`, `status` (`PENDENTE`), `criadoEm` (hora do pedido, para o usuário conferir com o terminal) e `expiraEm`. O `userCode` MUST ser aceito sem diferenciar maiúsculas de minúsculas e com ou sem hífen. Código desconhecido, expirado ou já decidido MUST responder `404` com `title` "Código não encontrado".

#### Scenario: Código pendente
- **GIVEN** um código `WDJB-MJHT` emitido há 1 minuto
- **WHEN** o usuário logado consulta `wdjbmjht`
- **THEN** recebe `200` com o `rotulo` e `status` `PENDENTE`

#### Scenario: Código inexistente
- **WHEN** o usuário consulta `ZZZZ-ZZZZ`
- **THEN** recebe `404` com `title` "Código não encontrado"

#### Scenario: Código expirado
- **GIVEN** um código emitido há mais de 600 segundos
- **WHEN** o usuário o consulta
- **THEN** recebe `404` com `title` "Código não encontrado"

#### Scenario: Sem autenticação
- **WHEN** a consulta é feita sem token válido
- **THEN** recebe `401`

### Requirement: Aprovação e negação
`POST /auth/dispositivo/autorizacoes/{userCode}/aprovar` e `.../negar` SHALL exigir usuário autenticado e responder `204`. Aprovar e negar MUST registrar o usuário que decidiu (`usuario_id`). Aprovar um código já aprovado (ou já entregue) pelo MESMO usuário MUST responder `204` sem alterar nada (idempotente, para clique duplo). Qualquer outra decisão sobre um código já decidido (outro usuário, ou negar um aprovado, ou aprovar um negado) MUST responder `409` com `title` "Código já decidido", sem alterar o estado.

#### Scenario: Aprovar
- **GIVEN** um código `PENDENTE`
- **WHEN** o usuário logado aprova
- **THEN** recebe `204` e o código fica vinculado à sua conta

#### Scenario: Negar
- **GIVEN** um código `PENDENTE`
- **WHEN** o usuário logado nega
- **THEN** recebe `204` e o agente não consegue obter sessão com esse código

#### Scenario: Aprovar duas vezes pelo mesmo usuário
- **GIVEN** um código já aprovado pelo usuário A
- **WHEN** o usuário A aprova de novo (clique duplo)
- **THEN** recebe `204` e o código continua aprovado e vinculado a A

#### Scenario: Negar registra o usuário
- **GIVEN** um código `PENDENTE`
- **WHEN** o usuário logado nega
- **THEN** o código fica `NEGADO` com `usuario_id` do usuário que negou

#### Scenario: Decidir duas vezes
- **GIVEN** um código já aprovado
- **WHEN** o usuário tenta negá-lo
- **THEN** recebe `409` com `title` "Código já decidido"
- **AND** o código continua aprovado

#### Scenario: Aprovar código aprovado por outro usuário
- **GIVEN** um código aprovado pelo usuário A
- **WHEN** o usuário B tenta aprovar
- **THEN** recebe `409` com `title` "Código já decidido"
- **AND** o código continua vinculado a A

#### Scenario: Aprovação concorrente
- **GIVEN** um código `PENDENTE`
- **WHEN** dois usuários diferentes aprovam ao mesmo tempo
- **THEN** exatamente um recebe `204` e o outro recebe `409`
- **AND** o código fica vinculado ao primeiro

#### Scenario: Aprovar código expirado
- **GIVEN** um código expirado
- **WHEN** o usuário tenta aprovar
- **THEN** recebe `404` com `title` "Código não encontrado"

### Requirement: Troca do código por sessão
`POST /auth/dispositivo/token` SHALL ser público, receber `deviceCode` e, com o código aprovado, responder `200` com o access token no corpo e o refresh token no cookie `refresh_token`, exatamente como `POST /auth/login`, com sessão de longa duração. Enquanto estiver pendente MUST responder `202` sem tokens. A sessão MUST ser entregue uma única vez.

#### Scenario: Aprovado
- **GIVEN** o usuário aprovou o código
- **WHEN** o agente chama `POST /auth/dispositivo/token`
- **THEN** recebe `200` com `accessToken` e `Set-Cookie: refresh_token`

#### Scenario: Ainda pendente
- **GIVEN** o código não foi decidido
- **WHEN** o agente chama o endpoint respeitando o intervalo
- **THEN** recebe `202` sem corpo de sessão e sem cookie

#### Scenario: Entrega repetida
- **GIVEN** a sessão já foi entregue
- **WHEN** o agente chama o endpoint de novo com o mesmo `deviceCode`
- **THEN** recebe `409` com `title` "Código já utilizado"
- **AND** nenhum novo token é emitido

#### Scenario: Negado
- **GIVEN** o usuário negou o código
- **WHEN** o agente chama o endpoint
- **THEN** recebe `403` com `title` "Autorização negada"

#### Scenario: Expirado
- **GIVEN** o código expirou sem decisão
- **WHEN** o agente chama o endpoint
- **THEN** recebe `410` com `title` "Código expirado"

#### Scenario: deviceCode desconhecido
- **WHEN** o agente envia um `deviceCode` que nunca foi emitido
- **THEN** recebe `404` com `title` "Código não encontrado"

#### Scenario: Polling rápido demais
- **GIVEN** o agente consultou há 1 segundo
- **WHEN** consulta de novo antes de 5 segundos
- **THEN** recebe `429` com `title` "Muitas tentativas"
- **AND** o estado do código não muda

### Requirement: Segredos do código não ficam em claro
O sistema SHALL guardar `deviceCode` e `userCode` somente como hash, e MUST NOT registrar nenhum dos dois, nem tokens, em logs. Códigos expirados ou já utilizados SHALL ser removidos por rotina de limpeza.

#### Scenario: Limpeza de códigos vencidos
- **GIVEN** códigos expirados ou utilizados há mais de 1 dia
- **WHEN** a rotina de limpeza roda
- **THEN** esses códigos deixam de existir e os pendentes dentro do prazo permanecem

### Requirement: Agentes conectados
`GET /auth/dispositivo/agentes` SHALL listar, para o usuário autenticado, as sessões criadas por código com `id`, `rotulo`, `criadoEm` e `ultimoUsoEm`, apenas as não revogadas e não expiradas. Sessões web do mesmo usuário MUST NOT aparecer. O `ultimoUsoEm` MUST ser atualizado quando o agente renova a sessão.

#### Scenario: Lista com um agente
- **GIVEN** o usuário aprovou um agente "Linux, Cursor" que já recebeu a sessão
- **WHEN** chama `GET /auth/dispositivo/agentes`
- **THEN** recebe `200` com um item de `rotulo` "Linux, Cursor"

#### Scenario: Lista vazia
- **GIVEN** o usuário só tem sessões web
- **WHEN** chama o endpoint
- **THEN** recebe `200` com lista vazia

#### Scenario: Agente de outro usuário não aparece
- **GIVEN** apenas outro usuário tem agentes conectados
- **WHEN** o usuário autenticado lista
- **THEN** recebe lista vazia

#### Scenario: Renovação atualiza o último uso
- **GIVEN** um agente conectado
- **WHEN** ele renova a sessão em `POST /auth/refresh`
- **THEN** o `ultimoUsoEm` passa a ser o instante da renovação

### Requirement: Revogação de agente
`DELETE /auth/dispositivo/agentes/{id}` SHALL revogar a sessão do agente do usuário autenticado e responder `204`. A renovação com o refresh token revogado MUST falhar com `401`. Agente de outro usuário, inexistente ou já revogado MUST responder `404` com `title` "Agente não encontrado", sem alterar nada. O access token já emitido MAY valer até expirar (no máximo 15 minutos).

#### Scenario: Revogar
- **GIVEN** um agente conectado
- **WHEN** o usuário o revoga
- **THEN** recebe `204` e o agente some da lista
- **AND** `POST /auth/refresh` com o refresh token dele responde `401`

#### Scenario: Agente de outro usuário
- **GIVEN** um agente pertence a outro usuário
- **WHEN** o usuário autenticado tenta revogá-lo
- **THEN** recebe `404` com `title` "Agente não encontrado"
- **AND** o agente continua conectado

#### Scenario: Revogar duas vezes
- **GIVEN** um agente já revogado
- **WHEN** o usuário repete o `DELETE`
- **THEN** recebe `404` com `title` "Agente não encontrado"

#### Scenario: Agente revogado tenta renovar
- **GIVEN** um agente revogado pelo usuário, e o mesmo usuário com sessão web e outros agentes ativos
- **WHEN** o agente revogado chama `POST /auth/refresh`
- **THEN** recebe `401`
- **AND** a sessão web e os outros agentes do usuário continuam ativos

#### Scenario: Refresh de agente já rotacionado
- **GIVEN** o refresh token de um agente foi rotacionado
- **WHEN** o token antigo é apresentado de novo
- **THEN** recebe `401` e somente os tokens desse agente são revogados
- **AND** a sessão web e os outros agentes do usuário continuam ativos

#### Scenario: Revogar durante uma rotação
- **GIVEN** uma rotação do refresh do agente em andamento
- **WHEN** o usuário revoga o agente ao mesmo tempo
- **THEN**, terminadas as duas operações, o agente não tem nenhum refresh token ativo (inclusive o criado pela rotação)

### Requirement: Renovação simultânea não derruba a sessão
Se o refresh token apresentado foi revogado **por rotação** há no máximo `app.security.refresh-reuse-window` (padrão 10 s), `POST /auth/refresh` SHALL responder `401` sem revogar mais nada: a sessão emitida pela rotação vencedora continua ativa. Fora da janela, ou quando o token foi revogado por logout ou revogação manual (sem sucessor de rotação), o reuso MUST seguir como antes: sessão web revoga a família do usuário e agente MCP revoga só o seu `agente_id`.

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
