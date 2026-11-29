# Spec Delta

## Purpose

Permite criar, a partir de uma tarefa, uma issue no repositório do GitHub ligado ao projeto dela. A tarefa fica ligada à issue criada, sem issues duplicadas e sem publicar texto que o usuário não viu.

## ADDED Requirements

### Requirement: Tarefa elegível para criar issue
Só pode criar issue a tarefa que satisfaz três condições: é do usuário, não está apagada e ainda não tem vínculo com issue. Além disso, ela MUST pertencer a um projeto ativo (não arquivado) que tenha repositório ligado. A tarefa pode estar em qualquer status, inclusive concluída. Subtarefa MAY criar issue usando o projeto que herdou do pai. A prévia e a criação MUST aplicar as mesmas regras.

#### Scenario: Tarefa concluída é elegível
- **GIVEN** uma tarefa concluída, sem issue, de um projeto ativo ligado a `dono/app`
- **WHEN** o usuário pede a prévia
- **THEN** a resposta é 200 com `repo` "dono/app"

#### Scenario: Subtarefa usa o projeto herdado
- **GIVEN** uma subtarefa cujo pai está num projeto ligado a `dono/app`
- **WHEN** o usuário cria a issue a partir da subtarefa
- **THEN** a issue é criada em `dono/app`

#### Scenario: Tarefa de outro usuário
- **GIVEN** uma tarefa do usuário B
- **WHEN** o usuário A pede a prévia ou cria a issue
- **THEN** a resposta é 404 com o título de tarefa não encontrada
- **AND** nenhuma chamada é feita ao GitHub

#### Scenario: Tarefa apagada
- **GIVEN** uma tarefa do usuário apagada (soft delete)
- **WHEN** o usuário cria a issue
- **THEN** a resposta é 404 e nenhuma chamada é feita ao GitHub

#### Scenario: Tarefa já ligada a uma issue
- **GIVEN** uma tarefa ligada à issue 12 de `dono/app`
- **WHEN** o usuário pede a prévia ou cria a issue
- **THEN** a resposta é 409 com `$.title` "Tarefa já ligada a uma issue"
- **AND** nenhuma chamada é feita ao GitHub e o vínculo continua sendo a issue 12

#### Scenario: Tarefa sem projeto
- **GIVEN** uma tarefa sem projeto
- **WHEN** o usuário cria a issue
- **THEN** a resposta é 422 com `$.title` "Projeto sem repositório do GitHub"

#### Scenario: Projeto sem repositório
- **GIVEN** uma tarefa de um projeto sem repo ligado
- **WHEN** o usuário cria a issue
- **THEN** a resposta é 422 com `$.title` "Projeto sem repositório do GitHub"

#### Scenario: Projeto arquivado
- **GIVEN** uma tarefa de um projeto arquivado ligado a `dono/app`
- **WHEN** o usuário cria a issue
- **THEN** a resposta é 422 com `$.title` "Projeto sem repositório do GitHub"
- **AND** nenhuma chamada é feita ao GitHub

### Requirement: Prévia da issue
`GET /tarefas/{id}/github-issue/previa` MUST devolver `repo` (`owner/nome`), `privado`, `titulo` e `corpo`. `privado` MUST refletir a visibilidade atual do repo no GitHub. `titulo` MUST ser o título da tarefa. `corpo` MUST ser a descrição da tarefa, ou uma string vazia quando não houver descrição. A prévia MUST NOT alterar a tarefa nem criar nada no GitHub.

#### Scenario: Prévia de repo público
- **GIVEN** uma tarefa elegível com título "Corrigir login" e descrição "Ver sessão expirada", num projeto ligado a `dono/app` público
- **WHEN** o usuário pede a prévia
- **THEN** a resposta é 200 com `repo` "dono/app", `privado` false, `titulo` "Corrigir login" e `corpo` "Ver sessão expirada"

#### Scenario: Visibilidade mudou depois de ligar o repo
- **GIVEN** um projeto ligado a `dono/app` quando ele era privado, e o repo agora é público no GitHub
- **WHEN** o usuário pede a prévia
- **THEN** `privado` vem false

#### Scenario: Prévia não altera a tarefa
- **GIVEN** uma tarefa elegível
- **WHEN** o usuário pede a prévia duas vezes
- **THEN** a tarefa continua sem vínculo e com o mesmo `updatedAt`

### Requirement: Conteúdo da issue criada
`POST /tarefas/{id}/github-issue` MUST aceitar `titulo` e `corpo` opcionais. Campo omitido MUST usar o valor da tarefa. `corpo` vazio MUST criar a issue sem corpo. `titulo` em branco ou com mais de 256 caracteres, e `corpo` com mais de 65536, MUST resultar em 400 sem chamar o GitHub. O sistema MUST NOT truncar o texto.

#### Scenario: Sem corpo no request usa a tarefa
- **GIVEN** uma tarefa elegível com título "Corrigir login" e descrição "Ver sessão expirada"
- **WHEN** o usuário envia `POST /tarefas/{id}/github-issue` sem corpo
- **THEN** a issue é criada com título "Corrigir login" e corpo "Ver sessão expirada"

#### Scenario: Título e corpo editados
- **WHEN** o usuário envia `{ "titulo": "Login expira cedo", "corpo": "Passos: ..." }`
- **THEN** a issue é criada com esses textos
- **AND** o título e a descrição da tarefa não mudam

#### Scenario: Corpo vazio não expõe a descrição
- **GIVEN** uma tarefa com descrição "anotação pessoal"
- **WHEN** o usuário envia `{ "corpo": "" }`
- **THEN** a issue é criada sem corpo

#### Scenario: Título em branco
- **WHEN** o usuário envia `{ "titulo": "   " }`
- **THEN** a resposta é 400 com erro de validação em `titulo`
- **AND** nenhuma chamada é feita ao GitHub

#### Scenario: Título longo demais
- **WHEN** o usuário envia um `titulo` com 257 caracteres
- **THEN** a resposta é 400 com erro de validação em `titulo`

#### Scenario: Corpo longo demais
- **WHEN** o usuário envia um `corpo` com 65537 caracteres
- **THEN** a resposta é 400 com erro de validação em `corpo`

### Requirement: Criação liga a tarefa à issue
Quando a criação dá certo, o sistema MUST gravar na tarefa o repo, o número e a URL que o GitHub devolveu e responder 201 com a tarefa já vinculada. Daí em diante, a tarefa MUST deixar de ser elegível.

#### Scenario: Issue criada e vinculada
- **GIVEN** uma tarefa elegível de um projeto ligado a `dono/app`
- **WHEN** o usuário cria a issue e o GitHub devolve o número 42
- **THEN** a resposta é 201 com `githubRepo` "dono/app", `githubIssueNumero` 42 e `githubIssueUrl` "https://github.com/dono/app/issues/42"
- **AND** `GET /tarefas/{id}` devolve o mesmo vínculo

#### Scenario: Segunda criação depois do sucesso
- **GIVEN** uma tarefa que acabou de ganhar a issue 42
- **WHEN** o usuário tenta criar outra issue para ela
- **THEN** a resposta é 409 e nenhuma chamada é feita ao GitHub

### Requirement: No máximo uma issue por tarefa, mesmo com pedidos simultâneos
Com pedidos de criação simultâneos para a mesma tarefa, o sistema MUST ligar só uma issue. Uma issue criada no GitHub que não pôde ser ligada (por perder a corrida ou por falha ao gravar) MUST receber uma tentativa de fechamento como "não planejada". A resposta MUST ser 409 quando outro pedido venceu, e a tarefa MUST continuar com o vínculo do vencedor.

#### Scenario: Dois cliques simultâneos
- **GIVEN** uma tarefa elegível
- **WHEN** dois `POST /tarefas/{id}/github-issue` chegam ao mesmo tempo e o GitHub cria as issues 42 e 43
- **THEN** uma resposta é 201 e a outra é 409 com `$.title` "Tarefa já ligada a uma issue"
- **AND** a tarefa fica ligada a uma só das issues
- **AND** a issue que perdeu recebe um pedido para ser fechada como não planejada

#### Scenario: Falha ao gravar depois de criar no GitHub
- **GIVEN** uma tarefa elegível e uma falha no banco ao gravar o vínculo
- **WHEN** o GitHub cria a issue 42
- **THEN** a resposta é 500, a tarefa continua sem vínculo e a issue 42 recebe um pedido para ser fechada

#### Scenario: Fechar a órfã também falha
- **GIVEN** que outro pedido venceu a corrida e o GitHub recusa fechar a issue órfã
- **WHEN** o pedido perdedor termina
- **THEN** a resposta continua sendo 409
- **AND** um aviso com o repo e o número da issue órfã é registrado no log

### Requirement: Falhas do GitHub não alteram a tarefa
Quando o GitHub falha, na prévia ou na criação, o sistema MUST responder 502 e MUST NOT alterar a tarefa. Uma recusa por falta de permissão (403) MUST ter `$.title` "Permissão do GitHub ausente". As outras falhas (rede, timeout, 5xx, repo inacessível, issues desativadas, resposta malformada) MUST ter `$.title` "GitHub indisponível". Se a integração não estiver configurada, a resposta MUST ser 503, como nas outras fatias.

#### Scenario: App sem permissão de Issues
- **GIVEN** uma instalação que ainda não aceitou a permissão Issues
- **WHEN** o usuário cria a issue e o GitHub responde 403
- **THEN** a resposta é 502 com `$.title` "Permissão do GitHub ausente"
- **AND** a tarefa continua sem vínculo

#### Scenario: Issues desativadas no repo
- **WHEN** o GitHub responde 410 ao criar a issue
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível" e a tarefa não muda

#### Scenario: Repo saiu da instalação
- **WHEN** o GitHub responde 404 ao consultar o repo na prévia
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível"

#### Scenario: Timeout ao criar
- **WHEN** a chamada ao GitHub excede o tempo limite
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível" e a tarefa não muda

#### Scenario: Repo do projeto trocado por outro com o mesmo nome
- **GIVEN** um projeto ligado ao repo de id 10 chamado `dono/app`, e o GitHub agora devolve id 99 para `dono/app`
- **WHEN** o usuário pede a prévia
- **THEN** a resposta é 502 com `$.title` "GitHub indisponível" e nada é criado

#### Scenario: Integração não configurada
- **GIVEN** o backend sem as credenciais do GitHub App
- **WHEN** o usuário pede a prévia
- **THEN** a resposta é 503
