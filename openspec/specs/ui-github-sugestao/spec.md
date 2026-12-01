# ui-github-sugestao Specification

## Purpose

Expõe a caixa de entrada de issues do GitHub no web e no Android: listar sugestões pendentes, badge de contagem, aceitar com ajuste de duração/prioridade e descartar com confirmação, sem criar tarefa automaticamente.

## Requirements

### Requirement: Rota web da caixa de entrada
O web MUST oferecer a rota `/sugestoes` para o usuário autenticado, acessível pelo Menu Mais e por um link no card de Integrações GitHub. MUST NOT exigir item novo no bottom nav nem na sidebar principal.

#### Scenario: Abrir pelo Mais
- **GIVEN** o usuário autenticado no web
- **WHEN** aciona o destino da caixa de entrada no Menu Mais
- **THEN** navega para `/sugestoes`
- **AND** vê a lista de sugestões pendentes ou o empty state

#### Scenario: Abrir pelas Integrações
- **GIVEN** o usuário na página de Integrações com GitHub conectado
- **WHEN** aciona o link para a caixa de entrada
- **THEN** navega para `/sugestoes`

### Requirement: Lista e estados da caixa
A caixa MUST listar só sugestões `PENDENTE` do usuário (via API autenticada), mostrando título, projeto (`projetoNome`), referência da issue (`repo` + número) e link externo para a URL da issue (somente `https://github.com/…`). MUST exibir estados de carregando, vazio e erro. Filtro opcional por `projetoId` MUST restringir a lista ao projeto.

#### Scenario: Lista com itens
- **GIVEN** o usuário tem duas sugestões pendentes em projetos distintos
- **WHEN** abre a caixa sem filtro
- **THEN** vê as duas, cada uma com título, nome do projeto e link para a issue

#### Scenario: Empty state
- **GIVEN** o usuário sem sugestões pendentes
- **WHEN** abre a caixa
- **THEN** vê empty state explicando que issues novas do GitHub aparecem aqui

#### Scenario: Filtro por projeto
- **GIVEN** sugestões em P1 e P2
- **WHEN** a UI aplica filtro `projetoId` de P1
- **THEN** só as sugestões de P1 aparecem

#### Scenario: Link só para GitHub
- **GIVEN** uma sugestão cuja URL não começa com `https://github.com/`
- **WHEN** a lista é renderizada
- **THEN** o link externo para a issue NÃO é oferecido

### Requirement: Badge de pendentes
O gatilho da caixa no Menu Mais MUST mostrar a quantidade de sugestões pendentes do usuário (contagem no cliente a partir da listagem autenticada). Contagem zero MUST ocultar o badge numérico ou equivaler a ausência de destaque. MUST NOT exigir endpoint dedicado de contagem nem polling contínuo em background.

#### Scenario: Badge com pendentes
- **GIVEN** o usuário tem 3 sugestões pendentes
- **WHEN** o Menu Mais é apresentado após carregar a contagem
- **THEN** o item da caixa exibe badge com 3

#### Scenario: Sem pendentes
- **GIVEN** o usuário sem sugestões pendentes
- **WHEN** o Menu Mais é apresentado após carregar a contagem
- **THEN** o item da caixa não exibe contagem destacada

### Requirement: Aceitar com ajuste visual
Para cada sugestão pendente, a UI MUST permitir aceitar abrindo um ajuste de duração e prioridade (defaults média e 30 minutos). Sucesso MUST mostrar feedback (toast ou equivalente), remover o item da lista e NÃO navegar automaticamente para a tarefa criada.

#### Scenario: Aceitar com defaults
- **GIVEN** uma sugestão pendente na lista
- **WHEN** o usuário aceita sem alterar duração/prioridade
- **THEN** a tarefa é criada via API
- **AND** o item some da lista
- **AND** a UI permanece na caixa com feedback de sucesso

#### Scenario: Aceitar com override
- **GIVEN** o ajuste aberto
- **WHEN** o usuário define duração 45 e prioridade ALTA e confirma
- **THEN** a API recebe esses valores
- **AND** o item some da lista

#### Scenario: Aceitar já processada
- **GIVEN** a API responde 409 ao aceitar
- **WHEN** o erro é tratado
- **THEN** a UI informa que a sugestão já foi processada
- **AND** a lista é atualizada sem criar tarefa localmente

### Requirement: Descartar com confirmação
Para cada sugestão pendente, a UI MUST permitir descartar somente após confirmação explícita. Sucesso MUST remover o item da lista. MUST NOT criar tarefa.

#### Scenario: Descarte confirmado
- **GIVEN** uma sugestão pendente
- **WHEN** o usuário pede descartar e confirma
- **THEN** a sugestão some da lista

#### Scenario: Descarte cancelado
- **GIVEN** o diálogo de confirmação aberto
- **WHEN** o usuário cancela
- **THEN** a sugestão permanece na lista

#### Scenario: Descarte 404
- **GIVEN** a API responde 404 ao descartar
- **WHEN** o erro é tratado
- **THEN** a UI informa que a sugestão não foi encontrada
- **AND** a lista é atualizada

### Requirement: Caixa de entrada no Android
O Android MUST oferecer a mesma caixa (lista pendente, aceitar com ajuste, descartar com confirmação, link seguro para a issue, empty/carregando/erro) como destino empilhado acessível a partir do Perfil (ou equivalente ao Mais). MUST NOT incluir nesta fatia a conexão do GitHub App.

#### Scenario: Abrir pelo Perfil
- **GIVEN** o usuário autenticado no Android
- **WHEN** aciona a caixa de entrada a partir do Perfil
- **THEN** vê a lista de pendentes ou o empty state

#### Scenario: Aceitar no Android
- **GIVEN** uma sugestão pendente no Android
- **WHEN** o usuário aceita com sucesso pelo sheet de ajuste
- **THEN** o item some da lista
- **AND** a UI permanece na caixa com feedback de sucesso
