# github-sugestao Specification

## Purpose

Recebe webhooks do GitHub App, transforma issues abertas em sugestões na caixa de entrada do projeto e permite aceitar (criar tarefa vinculada) ou descartar, sem loop com issues criadas pelo próprio App.

## Requirements

### Requirement: Webhook autenticado por HMAC
`POST /integracoes/github/webhook` MUST ser público. O sistema MUST aceitar o pedido somente quando o cabeçalho `X-Hub-Signature-256` for um HMAC-SHA256 válido do corpo bruto com o webhook secret configurado, comparado em tempo constante. Assinatura ausente ou inválida MUST resultar em 401 sem processar o payload.

#### Scenario: Assinatura válida
- **GIVEN** um corpo assinado com o secret configurado
- **WHEN** o GitHub envia `POST /integracoes/github/webhook` com `X-Hub-Signature-256` correto
- **THEN** a resposta é 2xx e o evento é considerado para processamento

#### Scenario: Assinatura inválida
- **WHEN** o pedido chega com assinatura incorreta ou ausente
- **THEN** a resposta é 401
- **AND** nenhuma sugestão, delivery nem limpeza é gravada

#### Scenario: Secret não configurado
- **GIVEN** a integração sem webhook secret
- **WHEN** qualquer pedido chega no webhook
- **THEN** a resposta é 401 (ou 503 de integração indisponível)
- **AND** nada é gravado

### Requirement: Idempotência por delivery
Cada valor distinto de `X-GitHub-Delivery` MUST ser processado no máximo uma vez. Redelivery com o mesmo id MUST devolver 2xx sem repetir efeitos. Delivery ausente ou payload JSON inválido MUST resultar em 400.

#### Scenario: Mesmo delivery duas vezes
- **GIVEN** um `issues.opened` já processado com delivery `abc`
- **WHEN** o GitHub reenvia o mesmo evento com `X-GitHub-Delivery: abc`
- **THEN** a resposta é 2xx
- **AND** não nasce segunda sugestão

#### Scenario: Delivery sem cabeçalho
- **WHEN** o webhook chega sem `X-GitHub-Delivery`
- **THEN** a resposta é 400 e nada é gravado

### Requirement: Issue aberta vira sugestão pendente
Em `issues.opened` de um repositório ligado a um projeto do usuário dono da instalação, o sistema MUST criar uma sugestão `PENDENTE` com repo, número, `githubIssueId`, título (máx. 120), corpo (máx. 2000; vazio → "(sem descrição)") e URL da issue. MUST NOT criar tarefa automaticamente, **exceto** quando vale o requisito "Issue aberta cria tarefa direto quando a opção do projeto está ligada".

#### Scenario: Issue nova no repo ligado
- **GIVEN** o projeto P do usuário A ligado ao repo id 10 (`dono/app`)
- **WHEN** chega `issues.opened` da issue 42 nesse repo
- **THEN** existe uma sugestão `PENDENTE` de A em P com número 42 e `githubIssueId` da issue
- **AND** nenhuma tarefa nova é criada

#### Scenario: Título e corpo longos são truncados
- **WHEN** chega uma issue com título de 200 caracteres e corpo de 3000
- **THEN** a sugestão guarda título com 120 caracteres e corpo com 2000

#### Scenario: Corpo vazio
- **WHEN** chega uma issue sem corpo
- **THEN** a sugestão guarda corpo "(sem descrição)"

### Requirement: Issue aberta cria tarefa direto quando a opção do projeto está ligada
Com `githubCriarTarefaAuto` ligada no projeto do repositório da issue, `issues.opened` MUST criar a tarefa já vinculada à issue **somente** se `issue.author_association` for um de `OWNER`, `MEMBER` ou `COLLABORATOR` (valores do GitHub, case-sensitive), com os mesmos padrões da aceitação de sugestão, e MUST NOT criar sugestão. Associação ausente, em branco ou qualquer outro valor (incluindo `NONE`, `CONTRIBUTOR`, `FIRST_TIMER`) MUST seguir o caminho de sugestão — a issue não é ignorada. Cada issue MUST gerar no máximo uma tarefa, e a tarefa criada MUST NOT disparar a criação automática de issue. Com o projeto arquivado, MUST valer o comportamento de sugestão. PR e issue criada pelo próprio App continuam ignorados.

#### Scenario: Opção ligada e autor confiável
- **GIVEN** `githubCriarTarefaAuto` ligada no projeto do repo
- **AND** `author_association` é `OWNER`, `MEMBER` ou `COLLABORATOR`
- **WHEN** chega `issues.opened` válido
- **THEN** existe uma tarefa pendente com título, descrição e vínculo da issue, e nenhuma sugestão

#### Scenario: Opção ligada e autor não confiável
- **GIVEN** `githubCriarTarefaAuto` ligada no projeto do repo
- **AND** `author_association` é `NONE`, `CONTRIBUTOR`, `FIRST_TIMER`, está ausente ou é desconhecido
- **WHEN** chega `issues.opened` válido
- **THEN** nasce uma sugestão pendente e nenhuma tarefa

#### Scenario: Opção desligada
- **GIVEN** `githubCriarTarefaAuto` desligada
- **AND** `author_association` é `OWNER`
- **WHEN** chega `issues.opened` válido
- **THEN** nasce uma sugestão pendente e nenhuma tarefa

#### Scenario: Redelivery
- **GIVEN** a issue já virou tarefa
- **WHEN** o mesmo evento chega de novo, com o mesmo ou outro delivery id
- **THEN** a resposta é 2xx e continua existindo uma única tarefa

#### Scenario: Issue criada pelo App
- **WHEN** chega `issues.opened` com `performed_via_github_app.id` igual ao do App
- **THEN** nenhuma tarefa nem sugestão é criada

#### Scenario: Projeto arquivado
- **GIVEN** a opção ligada e o projeto arquivado
- **WHEN** chega `issues.opened`
- **THEN** nasce uma sugestão pendente e nenhuma tarefa

### Requirement: Webhook ignora casos que não geram sugestão
O sistema MUST ignorar (2xx, sem sugestão nova): pull requests; repo sem projeto ligado; instalação desconhecida; issue já ligada a qualquer tarefa do usuário (inclusive apagada); issue com `performed_via_github_app.id` igual ao id do App; e issue que já tem sugestão em qualquer status.

#### Scenario: Issue criada pelo App
- **GIVEN** `issues.opened` com `performed_via_github_app.id` igual a `APP_GITHUB_APP_ID`
- **WHEN** o webhook é processado
- **THEN** nenhuma sugestão é criada

#### Scenario: Issue já ligada a tarefa apagada
- **GIVEN** uma tarefa apagada ligada à issue 42 de `dono/app`
- **WHEN** chega `issues.opened` dessa issue
- **THEN** nenhuma sugestão é criada

#### Scenario: Issue já descartada
- **GIVEN** uma sugestão `DESCARTADA` para o `githubIssueId` 99
- **WHEN** chega de novo um `issues.opened` com o mesmo id
- **THEN** nenhuma sugestão nova é criada

#### Scenario: Repo sem projeto
- **GIVEN** `issues.opened` num repo que nenhum projeto do usuário liga
- **WHEN** o webhook é processado
- **THEN** nenhuma sugestão é criada

#### Scenario: Instalação desconhecida
- **GIVEN** `installation.deleted` ou `issues.opened` de uma instalação sem vínculo local
- **WHEN** o webhook é processado
- **THEN** a resposta é 2xx e o estado local não muda

### Requirement: Desinstalação limpa vínculo e sugestões pendentes
Em `installation.deleted` de uma instalação conhecida, o sistema MUST desligar o repo de todos os projetos do usuário, apagar o vínculo da instalação e apagar somente sugestões `PENDENTE` desse usuário. Sugestões `ACEITA` e `DESCARTADA` MUST permanecer. MUST NOT chamar a API do GitHub.

#### Scenario: App desinstalado no GitHub
- **GIVEN** usuário A com instalação, projetos ligados e sugestões PENDENTE e ACEITA
- **WHEN** chega `installation.deleted`
- **THEN** os projetos de A ficam sem repo, a instalação some e as PENDENTE de A são apagadas
- **AND** a ACEITA permanece
- **AND** nenhuma chamada é feita ao GitHub

### Requirement: Remoção de repositórios desliga e limpa pendentes
Em `installation_repositories.removed`, para cada `repository.id` removido que esteja ligado a um projeto do usuário da instalação, o sistema MUST desligar esse repo e apagar só as sugestões `PENDENTE` daqueles repos. Demais projetos e sugestões MUST permanecer.

#### Scenario: Um repo sai da instalação
- **GIVEN** projetos ligados aos repos 10 e 20, com PENDENTE em ambos
- **WHEN** chega `removed` só do repo 10
- **THEN** o projeto do repo 10 fica sem vínculo e suas PENDENTE somem
- **AND** o projeto do repo 20 e suas sugestões permanecem

### Requirement: Sync do nome do repositório
Quando um evento processado trouxer `repository.id` ligado a um projeto e o `full_name` normalizado divergir de `github_repo`, o sistema MUST atualizar só o nome no projeto. O id MUST NOT mudar.

#### Scenario: Repo renomeado
- **GIVEN** projeto ligado ao id 10 com nome `dono/antigo`
- **WHEN** chega `issues.opened` do id 10 com `full_name` `dono/novo`
- **THEN** o projeto passa a expor `githubRepo` "dono/novo" e o mesmo `githubRepoId` 10

### Requirement: Listar sugestões pendentes
`GET /integracoes/github/sugestoes` autenticado MUST devolver só sugestões `PENDENTE` do usuário. Query `projetoId` opcional MUST restringir ao projeto. Sugestão de outro usuário MUST NOT aparecer. MUST exigir autenticação.

#### Scenario: Lista geral
- **GIVEN** o usuário tem PENDENTE nos projetos P1 e P2 e uma ACEITA
- **WHEN** chama `GET /integracoes/github/sugestoes`
- **THEN** a resposta traz só as duas PENDENTE

#### Scenario: Filtro por projeto
- **WHEN** chama `GET /integracoes/github/sugestoes?projetoId={P1}`
- **THEN** só entram sugestões PENDENTE de P1

#### Scenario: Sem autenticação
- **WHEN** a listagem é chamada sem token
- **THEN** a resposta é 401

### Requirement: Aceitar sugestão cria tarefa vinculada
`POST /integracoes/github/sugestoes/{id}/aceitar` MUST aceitar body opcional `{ duracaoMinutos?, prioridade? }`. Campos omitidos MUST usar prioridade média e duração 30 minutos. MUST criar tarefa no projeto da sugestão, sem prazo, com título/corpo da sugestão, já vinculada (repo, número, url, `githubIssueId`), marcar a sugestão como `ACEITA` e devolver a tarefa criada.

#### Scenario: Aceitar com defaults
- **GIVEN** uma sugestão PENDENTE da issue 42
- **WHEN** o usuário aceita sem body
- **THEN** nasce tarefa no projeto com prioridade MEDIA, duração 30, sem prazo, vinculada à issue 42
- **AND** a sugestão fica ACEITA
- **AND** a resposta é 201 com a tarefa

#### Scenario: Aceitar com override
- **WHEN** o usuário aceita com `{ "duracaoMinutos": 45, "prioridade": "ALTA" }`
- **THEN** a tarefa nasce com duração 45 e prioridade ALTA

#### Scenario: Aceitar sugestão já processada
- **GIVEN** sugestão ACEITA ou DESCARTADA
- **WHEN** o usuário tenta aceitar de novo
- **THEN** a resposta é 409
- **AND** nenhuma tarefa nova é criada

#### Scenario: Aceitar sugestão de outro usuário
- **WHEN** o usuário A aceita o id de uma sugestão de B
- **THEN** a resposta é 404 e o estado de B não muda

#### Scenario: Projeto sem repositório no momento do aceite
- **GIVEN** sugestão PENDENTE cujo projeto perdeu o repo
- **WHEN** o usuário aceita
- **THEN** a resposta é 409
- **AND** a sugestão continua PENDENTE e nenhuma tarefa é criada

### Requirement: Descartar sugestão
`POST /integracoes/github/sugestoes/{id}/descartar` MUST marcar a sugestão do usuário como `DESCARTADA`. Já processada MUST dar 409. De outro usuário MUST dar 404. MUST NOT criar nem apagar tarefa.

#### Scenario: Descarte feliz
- **GIVEN** sugestão PENDENTE
- **WHEN** o usuário descarta
- **THEN** o status passa a DESCARTADA e nenhuma tarefa é criada

#### Scenario: Descarte duplicado
- **GIVEN** sugestão já DESCARTADA
- **WHEN** o usuário descarta de novo
- **THEN** a resposta é 409

### Requirement: Vínculo da tarefa inclui o id global da issue
Toda resposta de tarefa MUST incluir `githubIssueId` anulável junto de repo, número e URL. Vínculo MUST ser os quatro campos preenchidos ou todos nulos. MUST existir unicidade por `(usuario, githubIssueId)` além da unicidade por `(usuario, repo, número)`, inclusive com tarefa apagada.

#### Scenario: Tarefa vinculada expõe o id
- **GIVEN** tarefa ligada à issue com id global 999
- **WHEN** o usuário consulta a tarefa
- **THEN** `githubIssueId` é 999 e os demais campos do vínculo vêm preenchidos

#### Scenario: Unicidade pelo id global
- **GIVEN** tarefa de A ligada ao `githubIssueId` 999
- **WHEN** outra tarefa de A tenta vincular o mesmo id (mesmo após rename do repo)
- **THEN** a gravação falha por unicidade

### Requirement: Sugestões no export e na exclusão de conta
O export do titular MUST incluir as sugestões do usuário (todos os status). A exclusão de conta MUST remover as sugestões e os deliveries associados ao usuário (ou à instalação), sem deixar resíduos.

#### Scenario: Export traz sugestões
- **GIVEN** o usuário tem uma PENDENTE e uma DESCARTADA
- **WHEN** exporta os dados
- **THEN** as duas sugestões aparecem no export

#### Scenario: Exclusão apaga sugestões
- **GIVEN** conta com sugestões
- **WHEN** a conta é excluída
- **THEN** não restam linhas de sugestão daquele usuário


### Requirement: Nome do projeto na sugestão
Toda resposta de sugestão na listagem autenticada e no export LGPD MUST incluir `projetoNome` (nome atual do projeto ligado) junto de `projetoId`. Projeto apagado ou inacessível MUST NOT quebrar a listagem: `projetoNome` MUST ser string não vazia resolvida no momento da leitura (nome do projeto se existir; caso contrário um rótulo estável como "(projeto removido)").

#### Scenario: Listagem traz o nome
- **GIVEN** uma sugestão `PENDENTE` no projeto P com nome "TCC"
- **WHEN** o usuário chama `GET /integracoes/github/sugestoes`
- **THEN** o item inclui `projetoId` de P e `projetoNome` "TCC"

#### Scenario: Export traz o nome
- **GIVEN** o usuário tem uma sugestão (qualquer status) no projeto "App"
- **WHEN** exporta os dados
- **THEN** a sugestão no export inclui `projetoNome` "App"

#### Scenario: Projeto sumiu
- **GIVEN** uma sugestão cujo `projetoId` não existe mais para o usuário
- **WHEN** a listagem ou o export é gerado
- **THEN** a sugestão ainda aparece
- **AND** `projetoNome` é um rótulo estável não vazio indicando projeto ausente

### Requirement: Issue fechada conclui tarefa vinculada
Em `issues.closed` de uma instalação conhecida, o sistema MUST localizar a tarefa não apagada do usuário da instalação vinculada à issue (`github_issue_id`; se ausente no vínculo, repo normalizado + número) e concluí-la no mesmo sentido de marcar a tarefa como `FINALIZADA` no produto (cascata de status aplicável). MUST NOT criar tarefa. MUST NOT chamar a API do GitHub. HMAC e idempotência por delivery MUST permanecer iguais aos demais eventos do webhook.

#### Scenario: Issue fechada com tarefa vinculada
- **GIVEN** o usuário A tem instalação ativa e uma tarefa não apagada ligada ao `githubIssueId` 999 (status aberto)
- **WHEN** chega `issues.closed` dessa issue na instalação de A
- **THEN** a resposta é 2xx
- **AND** a tarefa passa a `FINALIZADA`
- **AND** nenhuma tarefa nova é criada
- **AND** nenhuma chamada é feita ao GitHub

#### Scenario: Fallback por repo e número
- **GIVEN** tarefa não apagada de A vinculada ao repo `dono/app` número 42, e nenhuma tarefa ativa de A com o `githubIssueId` do payload
- **WHEN** chega `issues.closed` da issue 42 em `dono/app`
- **THEN** a tarefa encontrada por `(repo, número)` é concluída (`FINALIZADA`)

#### Scenario: Cascata de status igual ao produto
- **GIVEN** uma tarefa pai com filhos abertos, vinculada à issue, e o produto já cascateia `FINALIZADA` nos filhos ao marcar o pai
- **WHEN** chega `issues.closed` dessa issue
- **THEN** o status resultante da tarefa e dos filhos segue a mesma regra de conclusão por status do domínio

### Requirement: Issue fechada sem efeito quando não há o que concluir
O sistema MUST responder 2xx sem alterar tarefas nem criar recursos quando `issues.closed` for pull request; instalação desconhecida; não houver tarefa vinculada não apagada; a tarefa já estiver `FINALIZADA`; a tarefa estiver bloqueada por espera; ou o payload de issue/repo for insuficiente para resolver o vínculo.

#### Scenario: Sem tarefa vinculada
- **GIVEN** `issues.closed` de uma issue que nenhuma tarefa ativa do usuário liga
- **WHEN** o webhook é processado
- **THEN** a resposta é 2xx
- **AND** nenhuma tarefa muda de status
- **AND** nenhuma tarefa é criada

#### Scenario: Tarefa já finalizada
- **GIVEN** tarefa vinculada já `FINALIZADA`
- **WHEN** chega `issues.closed` dessa issue
- **THEN** a resposta é 2xx
- **AND** o estado da tarefa permanece `FINALIZADA` sem efeitos adicionais de conclusão

#### Scenario: Tarefa apagada
- **GIVEN** só existe vínculo em tarefa soft-deleted
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx e nenhuma tarefa é reativada nem concluída

#### Scenario: Pull request
- **GIVEN** `issues.closed` com `issue.pull_request` presente
- **WHEN** o webhook é processado
- **THEN** a resposta é 2xx e nenhuma tarefa muda

#### Scenario: Instalação desconhecida
- **GIVEN** `issues.closed` de uma instalação sem vínculo local
- **WHEN** o webhook é processado
- **THEN** a resposta é 2xx e o estado local não muda

#### Scenario: Tarefa bloqueada por espera
- **GIVEN** tarefa vinculada bloqueada por espera ainda não resolvida
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** a tarefa permanece no status anterior (não conclui)

#### Scenario: Redelivery do mesmo closed
- **GIVEN** um `issues.closed` já processado com delivery `xyz`
- **WHEN** o GitHub reenvia o mesmo evento com `X-GitHub-Delivery: xyz`
- **THEN** a resposta é 2xx
- **AND** a conclusão não é aplicada de novo

### Requirement: Issue fechada credita o tempo restante da estimativa
Ao concluir a tarefa vinculada em `issues.closed`, o sistema MUST creditar como tempo concluído o restante da estimativa (`duracaoMinutos` menos o já concluído), no dia do fechamento em BRT, com o mesmo efeito de tempo, XP e cascata de uma conclusão direta manual. MUST creditar no máximo uma vez e MUST NOT ultrapassar a estimativa.

#### Scenario: Tarefa sem tempo prévio recebe a estimativa inteira
- **GIVEN** tarefa vinculada, aberta, folha, com `duracaoMinutos` 60 e nenhum tempo concluído
- **WHEN** chega `issues.closed` dessa issue
- **THEN** a resposta é 2xx
- **AND** a tarefa fica `FINALIZADA` com 60 minutos de execução concluída
- **AND** o XP da conclusão é concedido uma vez

#### Scenario: Tempo parcial prévio recebe só o restante
- **GIVEN** tarefa vinculada de 60 min com 25 min já concluídos
- **WHEN** chega `issues.closed`
- **THEN** são creditados 35 minutos
- **AND** o total concluído da tarefa é 60 minutos, nunca mais

#### Scenario: Dia do crédito é o do fechamento em BRT
- **GIVEN** o instante do processamento é 01:30 UTC de 10/12, que em BRT é 22:30 de 09/12
- **WHEN** chega `issues.closed`
- **THEN** o tempo é lançado no dia 09/12, mesmo que a tarefa tenha dia planejado diferente

#### Scenario: Reentrega do mesmo webhook
- **GIVEN** um `issues.closed` já processado com crédito de tempo
- **WHEN** chega de novo com o mesmo `X-GitHub-Delivery`
- **THEN** a resposta é 2xx
- **AND** nenhum tempo nem XP é creditado de novo

#### Scenario: Subtarefa propaga a conclusão ao pai
- **GIVEN** subtarefa vinculada, última filha aberta de um pai
- **WHEN** chega `issues.closed` da subtarefa
- **THEN** o tempo da subtarefa é creditado
- **AND** o pai segue a cascata de status do domínio

#### Scenario: Tarefa pai conclui sem crédito de tempo
- **GIVEN** tarefa vinculada com filhos não apagados
- **WHEN** chega `issues.closed`
- **THEN** a tarefa segue a regra de conclusão por status do domínio
- **AND** nenhum tempo é creditado ao pai

#### Scenario: Sem restante a creditar
- **GIVEN** tarefa vinculada aberta cujo tempo concluído já alcança a estimativa
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** nenhum tempo novo é creditado
- **AND** a tarefa fica `FINALIZADA`

#### Scenario: Tarefa cancelada não é reaberta nem recebe tempo
- **GIVEN** tarefa vinculada com status `CANCELADA`
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** o status continua `CANCELADA` e nenhum tempo é creditado

#### Scenario: Conclusão manual concorrente não duplica tempo
- **GIVEN** tarefa vinculada de 60 min que o usuário acabou de concluir manualmente, com 60 min creditados
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** o total concluído permanece 60 minutos, com uma única execução e nenhum evento de XP novo além dos da conclusão manual

#### Scenario: Tarefa bloqueada por espera não recebe tempo
- **GIVEN** tarefa vinculada bloqueada por espera
- **WHEN** chega `issues.closed`
- **THEN** a resposta é 2xx
- **AND** status e tempo da tarefa permanecem inalterados
