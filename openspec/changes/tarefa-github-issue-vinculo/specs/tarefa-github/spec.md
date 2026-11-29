# Spec Delta

## Purpose

Registra que uma tarefa corresponde a uma issue do GitHub e garante que a mesma issue fique ligada a no máximo uma tarefa por usuário. É a base do anti-loop da integração com o GitHub.

## ADDED Requirements

### Requirement: Tarefa expõe o vínculo com a issue
Toda resposta que devolve tarefa MUST incluir `githubRepo` (`owner/nome`), `githubIssueNumero` e `githubIssueUrl`. Tarefa sem vínculo MUST devolver os três como `null`. O contrato da API MUST declarar os três como anuláveis.

#### Scenario: Tarefa vinculada
- **GIVEN** uma tarefa do usuário ligada à issue 12 de `dono/repo`
- **WHEN** o usuário consulta a tarefa por `GET /tarefas/{id}` ou pela listagem
- **THEN** a resposta traz `githubRepo` "dono/repo", `githubIssueNumero` 12 e `githubIssueUrl` "https://github.com/dono/repo/issues/12"

#### Scenario: Tarefa sem vínculo
- **GIVEN** uma tarefa sem vínculo
- **WHEN** o usuário consulta a tarefa
- **THEN** `githubRepo`, `githubIssueNumero` e `githubIssueUrl` vêm `null`

#### Scenario: Tarefa apagada mantém o vínculo na resposta
- **GIVEN** uma tarefa vinculada que foi apagada (soft delete)
- **WHEN** o usuário a consulta com `GET /tarefas?somenteDeletadas=true`
- **THEN** os três campos continuam preenchidos

### Requirement: A API não grava o vínculo nesta versão
Criar e editar tarefa MUST NOT aceitar nem alterar o vínculo. Se esses campos vierem no corpo, MUST ser ignorados, e o vínculo existente MUST continuar igual.

#### Scenario: PATCH com campos de vínculo é ignorado
- **GIVEN** uma tarefa vinculada à issue 12 de `dono/repo`
- **WHEN** o usuário envia `PATCH /tarefas/{id}` com `githubIssueNumero` 99 e um título novo
- **THEN** o título é atualizado
- **AND** o vínculo continua sendo a issue 12 de `dono/repo`

#### Scenario: POST com campos de vínculo cria tarefa sem vínculo
- **WHEN** o usuário cria uma tarefa enviando `githubRepo` e `githubIssueNumero` no corpo
- **THEN** a tarefa é criada com os três campos `null`

### Requirement: Uma issue liga-se a no máximo uma tarefa por usuário
O sistema MUST impedir que duas tarefas do mesmo usuário fiquem ligadas à mesma issue (mesmo repo e mesmo número). A regra MUST valer também quando uma delas está apagada. Usuários diferentes MAY ligar tarefas à mesma issue.

#### Scenario: Segunda tarefa para a mesma issue é recusada
- **GIVEN** uma tarefa do usuário A ligada à issue 12 de `dono/repo`
- **WHEN** outra tarefa de A tenta ser ligada à mesma issue
- **THEN** a gravação falha por violação de unicidade
- **AND** a segunda tarefa continua sem vínculo

#### Scenario: Tarefa apagada continua dona da issue
- **GIVEN** uma tarefa de A ligada à issue 12 de `dono/repo` e depois apagada
- **WHEN** outra tarefa de A tenta ser ligada à mesma issue
- **THEN** a gravação falha por violação de unicidade

#### Scenario: Outro usuário pode ligar a mesma issue
- **GIVEN** uma tarefa de A ligada à issue 12 de `dono/repo`
- **WHEN** uma tarefa de B é ligada à issue 12 de `dono/repo`
- **THEN** a gravação é aceita

#### Scenario: Mesmo número em repo diferente
- **GIVEN** uma tarefa de A ligada à issue 12 de `dono/repo`
- **WHEN** outra tarefa de A é ligada à issue 12 de `dono/outro`
- **THEN** a gravação é aceita

### Requirement: Nome do repositório é comparado sem diferenciar maiúsculas
O sistema MUST gravar `githubRepo` em minúsculas, para que o mesmo repositório escrito com caixa diferente conte como o mesmo na regra de unicidade.

#### Scenario: Caixa diferente bate na unicidade
- **GIVEN** uma tarefa de A ligada à issue 12 de `Dono/Repo`
- **WHEN** outra tarefa de A tenta ser ligada à issue 12 de `dono/repo`
- **THEN** a gravação falha por violação de unicidade

#### Scenario: Repo devolvido normalizado
- **GIVEN** uma tarefa ligada à issue 12 de `Dono/Repo`
- **WHEN** o usuário consulta a tarefa
- **THEN** `githubRepo` vem "dono/repo"

### Requirement: Vínculo é completo ou ausente
O sistema MUST garantir que repo, número e URL estejam todos preenchidos ou todos nulos. O número MUST ser maior que zero, e o repo MUST ter o formato `owner/nome`.

#### Scenario: Vínculo parcial é recusado
- **WHEN** uma tarefa é gravada com `githubRepo` preenchido e `githubIssueNumero` nulo
- **THEN** a gravação falha
- **AND** a tarefa não é alterada

#### Scenario: Número inválido é recusado
- **WHEN** uma tarefa é ligada à issue 0 de `dono/repo`
- **THEN** a gravação falha

#### Scenario: Repo sem barra é recusado
- **WHEN** uma tarefa é ligada à issue 12 do repo `dono`
- **THEN** a gravação falha

### Requirement: Export LGPD inclui o vínculo
`GET /me/export` MUST incluir `githubRepo`, `githubIssueNumero` e `githubIssueUrl` em cada tarefa exportada, com `null` quando não houver vínculo, inclusive em tarefas apagadas.

#### Scenario: Export com tarefa vinculada
- **GIVEN** uma tarefa vinculada e outra sem vínculo
- **WHEN** o usuário chama `GET /me/export`
- **THEN** a tarefa vinculada traz os três campos preenchidos
- **AND** a outra traz os três `null`

#### Scenario: Export de tarefa apagada vinculada
- **GIVEN** uma tarefa vinculada e apagada
- **WHEN** o usuário exporta os dados
- **THEN** a tarefa aparece com `deletedAt` e com os três campos de vínculo preenchidos
