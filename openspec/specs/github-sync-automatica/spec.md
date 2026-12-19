# github-sync-automatica Specification

## Purpose
Opções por projeto para criar tarefa automaticamente ao abrir issue e criar issue automaticamente ao criar tarefa, independentes entre si, desligadas por padrão e sem loop.

## Requirements

### Requirement: Opções de sincronização automática por projeto
Todo projeto MUST ter duas opções booleanas independentes, `githubCriarTarefaAuto` e `githubCriarIssueAuto`, **desligadas** por padrão e devolvidas na resposta do projeto. Só MUST ser possível ligá-las em projeto com repositório ligado. Atualizar o projeto sem enviar uma das opções MUST mantê-la como está. Desligar o repositório do projeto, ou ele sair da instalação, MUST desligar as duas.

#### Scenario: Projeto novo
- **WHEN** um projeto é criado
- **THEN** as duas opções são `false`

#### Scenario: Ligar uma opção não altera a outra
- **GIVEN** um projeto com repo ligado e as duas opções desligadas
- **WHEN** o usuário liga só `githubCriarTarefaAuto`
- **THEN** `githubCriarTarefaAuto` é `true` e `githubCriarIssueAuto` continua `false`

#### Scenario: Ligar sem repositório
- **GIVEN** um projeto sem repo ligado
- **WHEN** o usuário tenta ligar qualquer das opções
- **THEN** a resposta é 422 e nada muda

#### Scenario: Repo desligado do projeto
- **GIVEN** um projeto com as duas opções ligadas
- **WHEN** o usuário desliga o repositório (ou o webhook informa a remoção do repo da instalação)
- **THEN** as duas opções passam a `false`

#### Scenario: Projeto de outro usuário
- **WHEN** um usuário tenta alterar as opções do projeto de outro
- **THEN** a resposta é 404 e nada muda

### Requirement: Permissão de escrita em issues para ligar a criação de issue
Ligar `githubCriarIssueAuto` MUST exigir que a instalação do usuário tenha a permissão de escrita em issues. Sem ela, o pedido MUST ser recusado com 422 (título "Permissão do GitHub ausente") e a opção MUST continuar desligada. Se o GitHub estiver indisponível para conferir, a resposta MUST ser 502 e a opção MUST NOT mudar. Desligar nunca MUST depender do GitHub.

#### Scenario: Instalação sem permissão
- **GIVEN** uma instalação sem escrita em issues
- **WHEN** o usuário liga `githubCriarIssueAuto`
- **THEN** a resposta é 422 e a opção continua `false`

#### Scenario: GitHub indisponível ao ligar
- **WHEN** o GitHub falha ao consultar a instalação
- **THEN** a resposta é 502 e a opção não muda

#### Scenario: Desligar com GitHub fora do ar
- **GIVEN** `githubCriarIssueAuto` ligada
- **WHEN** o usuário a desliga com o GitHub indisponível
- **THEN** a opção passa a `false`

### Requirement: Confirmação ao ligar issues automáticas em repositório público
Ligar `githubCriarIssueAuto` (de desligada para ligada) num repositório público, ou cuja visibilidade não puder ser lida, MUST exigir `githubCriarIssueAutoAckPublico=true` no mesmo PATCH. Sem essa confirmação, a resposta MUST ser 422 com título "Confirmação de repositório público ausente" e a opção MUST continuar `false`. O campo é só do pedido: MUST NOT ser persistido nem aparecer em `ProjetoResponse`. Em repositório privado o ack MUST NOT ser exigido (um `true` extra é ignorado). Reenviar ligada no mesmo repo MUST NOT reexigir ack nem consultar o GitHub. Desligar MUST NEVER exigir ack. MCP e qualquer outro cliente PATCH seguem a mesma regra.

#### Scenario: Repo público sem ack
- **GIVEN** um projeto ligado a um repositório público e `githubCriarIssueAuto` desligada
- **WHEN** o cliente envia PATCH com `githubCriarIssueAuto: true` sem `githubCriarIssueAutoAckPublico: true`
- **THEN** a resposta é 422 com título "Confirmação de repositório público ausente" e a opção continua `false`

#### Scenario: Repo público com ack
- **GIVEN** um projeto ligado a um repositório público
- **WHEN** o cliente envia PATCH com `githubCriarIssueAuto: true` e `githubCriarIssueAutoAckPublico: true`
- **THEN** a opção passa a `true`

#### Scenario: Repo privado sem ack
- **GIVEN** um projeto ligado a um repositório privado
- **WHEN** o cliente envia PATCH com `githubCriarIssueAuto: true` sem o campo de ack
- **THEN** a opção passa a `true`

### Requirement: Criar issue automaticamente ao criar tarefa
Com `githubCriarIssueAuto` ligada, toda tarefa nova do projeto (por qualquer entrada: web, Android, MCP, Decidir, subtarefa) que ainda não esteja ligada a uma issue MUST gerar a issue no repositório ligado, com o título e a descrição da tarefa, e gravar o vínculo. A criação da tarefa MUST concluir e responder sem depender do GitHub. Com a opção desligada nada MUST ser enviado ao GitHub.

#### Scenario: Opção ligada
- **GIVEN** `githubCriarIssueAuto` ligada no projeto
- **WHEN** o usuário cria uma tarefa nesse projeto
- **THEN** a tarefa é criada com 201
- **AND** a issue é criada no repo ligado e a tarefa passa a ter o vínculo

#### Scenario: Opção desligada
- **GIVEN** `githubCriarIssueAuto` desligada
- **WHEN** o usuário cria uma tarefa no projeto
- **THEN** nenhuma issue é criada e o botão manual continua disponível

#### Scenario: Tarefa sem projeto ou em projeto sem repo
- **WHEN** a tarefa criada não tem projeto, ou o projeto não tem repo
- **THEN** nenhuma issue é criada

#### Scenario: Tarefa criada a partir de issue
- **GIVEN** `githubCriarTarefaAuto` e `githubCriarIssueAuto` ligadas
- **WHEN** uma issue aberta no GitHub vira tarefa
- **THEN** nenhuma segunda issue é criada para essa tarefa

#### Scenario: Tarefa já ligada a uma issue
- **WHEN** a tarefa já tem issue no momento da criação automática
- **THEN** nenhuma issue é criada (409 interno, ignorado)

### Requirement: Falha da criação automática não desfaz a tarefa
Se o GitHub falhar ao criar a issue automática (indisponível, permissão ausente, repo fora da instalação, resposta fora do formato), a tarefa MUST permanecer criada e sem vínculo, a falha MUST ser registrada na tarefa com um código e devolvida na resposta da tarefa, e o usuário MUST poder criar a issue pelo fluxo manual. Uma criação manual bem-sucedida MUST limpar o registro de falha.

#### Scenario: GitHub indisponível
- **GIVEN** `githubCriarIssueAuto` ligada e o GitHub fora do ar
- **WHEN** o usuário cria uma tarefa
- **THEN** a tarefa existe, sem vínculo, com o código da falha registrado

#### Scenario: Permissão revogada depois de ligar
- **WHEN** o GitHub responde 403 na criação automática
- **THEN** a tarefa permanece e a falha registrada indica permissão ausente

#### Scenario: Tentativa manual depois da falha
- **GIVEN** uma tarefa com falha registrada
- **WHEN** o usuário cria a issue pelo fluxo manual com sucesso
- **THEN** a tarefa fica vinculada e o registro de falha é limpo

### Requirement: Quatro combinações independentes
O sistema MUST funcionar nas quatro combinações das opções, sem loop em nenhuma: uma tarefa gera no máximo uma issue e uma issue gera no máximo uma tarefa.

#### Scenario: Ambas ligadas, tarefa criada no app
- **WHEN** o usuário cria uma tarefa no app
- **THEN** nasce uma issue; o webhook dessa issue (criada pelo App) é ignorado e não nasce outra tarefa

#### Scenario: Ambas ligadas, issue aberta no GitHub
- **WHEN** um autor confiável (`OWNER`/`MEMBER`/`COLLABORATOR`) abre uma issue no GitHub
- **THEN** nasce uma tarefa vinculada e nenhuma issue nova

#### Scenario: Só tarefa→issue ligada, issue aberta no GitHub
- **WHEN** alguém abre uma issue no GitHub
- **THEN** nasce uma sugestão pendente, nenhuma tarefa e nenhuma issue nova

#### Scenario: Ambas desligadas
- **WHEN** uma tarefa é criada ou uma issue é aberta
- **THEN** o comportamento é o atual: sem issue automática e sugestão pendente
