# Spec Delta

## Purpose

No detalhe da tarefa, no web e no Android, o usuário cria a issue do GitHub no repo do projeto. Antes de criar, vê e pode editar o texto, com um aviso quando o repo é público.

## ADDED Requirements

### Requirement: Botão "Criar issue no GitHub"
O detalhe da tarefa (o drawer no web, a tela de detalhe no Android) MUST mostrar o botão "Criar issue no GitHub" quando há três condições: a tarefa não está apagada, não tem issue, e o projeto dela está ativo e tem repo ligado. Nos demais casos, o botão MUST NOT aparecer.

#### Scenario: Tarefa de projeto com repo
- **GIVEN** uma tarefa sem issue, de um projeto ativo ligado a `dono/app`
- **WHEN** o usuário abre o detalhe da tarefa
- **THEN** o botão "Criar issue no GitHub" aparece

#### Scenario: Tarefa já com issue
- **GIVEN** uma tarefa ligada à issue 12
- **WHEN** o usuário abre o detalhe
- **THEN** aparece o link para a issue e o botão não aparece

#### Scenario: Projeto sem repo
- **GIVEN** uma tarefa de um projeto sem repo ligado
- **WHEN** o usuário abre o detalhe
- **THEN** o botão não aparece

#### Scenario: Tarefa apagada
- **GIVEN** uma tarefa apagada de um projeto ligado a `dono/app`
- **WHEN** o usuário a abre na lixeira
- **THEN** o botão não aparece

### Requirement: Diálogo de prévia editável
Ao tocar no botão, o cliente MUST pedir a prévia e mostrar um diálogo com o repo e os campos título e corpo preenchidos e editáveis. Enquanto a prévia carrega, o diálogo MUST mostrar o estado de carregamento. Se o repo for público, o diálogo MUST mostrar o aviso de que qualquer pessoa verá o texto. Cancelar MUST fechar o diálogo sem criar nada.

#### Scenario: Prévia de repo público
- **GIVEN** a prévia com `repo` "dono/app", `privado` false, `titulo` "Corrigir login" e `corpo` "Ver sessão"
- **WHEN** o diálogo abre
- **THEN** os campos mostram "Corrigir login" e "Ver sessão"
- **AND** aparece o aviso "dono/app é público: qualquer pessoa poderá ver este texto"

#### Scenario: Prévia de repo privado
- **GIVEN** a prévia com `privado` true
- **WHEN** o diálogo abre
- **THEN** o aviso de repo público não aparece

#### Scenario: Cancelar
- **WHEN** o usuário cancela o diálogo
- **THEN** nenhum `POST` é enviado e a tarefa continua sem issue

#### Scenario: Título apagado no diálogo
- **WHEN** o usuário apaga todo o título
- **THEN** o botão de criar fica desabilitado e aparece a mensagem de título obrigatório

### Requirement: Criar a issue a partir do diálogo
Confirmar MUST enviar `POST /tarefas/{id}/github-issue` com o título e o corpo do diálogo. Com sucesso, o cliente MUST fechar o diálogo, mostrar a confirmação e trocar o botão pelo link da issue devolvida. Um segundo toque enquanto o pedido está em andamento MUST NOT enviar outro `POST`.

#### Scenario: Criação com sucesso
- **GIVEN** o diálogo com título "Corrigir login" e corpo vazio
- **WHEN** o usuário confirma e a API responde 201 com a issue 42
- **THEN** o cliente enviou `{ "titulo": "Corrigir login", "corpo": "" }`
- **AND** o diálogo fecha, aparece "Issue criada no GitHub" e o detalhe mostra o link para a issue 42

#### Scenario: Toque duplo em criar
- **WHEN** o usuário toca duas vezes seguidas em criar
- **THEN** só um `POST` é enviado

### Requirement: Erros exibidos ao usuário
O cliente MUST mostrar uma mensagem específica para cada erro da prévia ou da criação, e a tarefa exibida MUST continuar como estava:
- 409: recarregar a tarefa e mostrar que ela já tem issue;
- 422: o projeto não tem repositório;
- 502 "Permissão do GitHub ausente": aceitar a permissão Issues do App no GitHub;
- outro 502, ou falha de rede: tentar de novo.

#### Scenario: Já ligada por outro dispositivo
- **WHEN** a criação responde 409
- **THEN** aparece "Esta tarefa já tem uma issue"
- **AND** o cliente recarrega a tarefa e mostra o link da issue existente

#### Scenario: Permissão ausente
- **WHEN** a prévia responde 502 com `title` "Permissão do GitHub ausente"
- **THEN** aparece a mensagem pedindo para aceitar a permissão Issues do App no GitHub
- **AND** o diálogo não mostra os campos de edição

#### Scenario: Projeto sem repo
- **WHEN** a prévia responde 422
- **THEN** aparece "O projeto desta tarefa não tem repositório do GitHub"

#### Scenario: GitHub indisponível ao criar
- **WHEN** a criação responde 502 com `title` "GitHub indisponível"
- **THEN** aparece "Não foi possível falar com o GitHub. Tente novamente."
- **AND** o diálogo continua aberto com o texto editado preservado
