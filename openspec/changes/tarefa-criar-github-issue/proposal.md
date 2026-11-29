# Proposal

## Why

A #58 pede que, a partir de uma tarefa de um projeto ligado a um repositório, o usuário crie a issue correspondente no GitHub sem sair do app. As fatias #103 (vínculo na tarefa), #104 (GitHub App e conexão) e #105 (repo do projeto) já estão nesta branch. Esta fatia (issue #106) é a primeira que **escreve** no GitHub. Como criar uma issue não pode ser desfeito e o GitHub não aceita chave de idempotência, ela precisa de regras explícitas contra issues duplicadas e contra publicar sem querer um texto privado num repo público.

## What Changes

- **`GET /tarefas/{id}/github-issue/previa`**: devolve `{ repo, privado, titulo, corpo }`. `titulo` e `corpo` vêm preenchidos com o título e a descrição da tarefa, e `privado` é a visibilidade **atual** do repo consultada no GitHub. A prévia já responde com os mesmos erros do POST (404, 409, 422, 502), antes que o usuário escreva qualquer coisa.
- **`POST /tarefas/{id}/github-issue`** com corpo opcional `{ titulo?, corpo? }`:
  - campo omitido usa o valor da tarefa;
  - `corpo: ""` cria a issue sem corpo;
  - `titulo` em branco ou com mais de 256 caracteres dá 400, assim como `corpo` com mais de 65536. Nada é truncado.
  - Cria a issue com o installation token, grava o vínculo da #103 e devolve 201 com a `TarefaResponse` já vinculada.
- **Contra issue duplicada**: a gravação é um UPDATE condicional (`WHERE github_repo IS NULL`). Se nenhuma linha for afetada (outro clique venceu) ou se o banco falhar depois que o GitHub já criou a issue, o backend tenta fechar a issue órfã como `not_planned` e responde 409 (ou 500). Se fechar falhar, só registra um WARN.
- **Erros**:
  - 404: tarefa de outro usuário ou apagada;
  - 409: tarefa já ligada a uma issue;
  - 422: tarefa sem projeto, projeto sem repo ou projeto arquivado;
  - 502 "GitHub indisponível": rede, 5xx, repo inacessível ou com issues desativadas;
  - 502 "Permissão do GitHub ausente": o GitHub respondeu 403. Fica separado para a UI dizer ao usuário que precisa aceitar a permissão Issues.
  - Em todos esses casos, a tarefa não muda.
- **Subtarefa e tarefa concluída** podem criar issue. A subtarefa usa o projeto que herdou do pai.
- **Anti-loop para a #107** (só registrado aqui): issues criadas pelo App chegam no webhook com `performed_via_github_app.id` igual ao id do App. A #107 deve ignorá-las por esse sinal, que não depende do commit do vínculo.
- **Web**: o `TarefaDrawer` ganha o botão "Criar issue no GitHub" quando o projeto da tarefa (entre os projetos ativos) tem repo e a tarefa ainda não tem issue. O botão abre um modal com a prévia editável e um aviso quando o repo é público.
- **Android**: o mesmo botão e o mesmo diálogo no `TarefaDetalheTela`.
- **Contrato**: endpoints e DTOs novos. Regenerar `contract/openapi.json` e os `schema.d.ts` do web e do MCP.
- **Deploy**: o App passa a pedir **Issues: read & write** (em `docs/deploy/https-producao.md`). Quem já instalou precisa aceitar a atualização no GitHub.

Fora de escopo:
- Link de volta para o app no corpo da issue. Não existe URL pública do front configurada no backend.
- Ferramenta no MCP para criar issue.
- Sincronizar título, corpo ou status entre tarefa e issue depois de criada.
- Desfazer o vínculo ou trocar de issue.
- O webhook e a caixa de entrada (#107, #108).

## Capabilities

### New Capabilities
- `tarefa-github-issue-criacao`: na API, a prévia e a criação de uma issue no repo do projeto a partir de uma tarefa. Cobre as regras de elegibilidade, o conteúdo padrão e o editável, a gravação atômica do vínculo com compensação e os erros.
- `ui-tarefa-github-issue-criacao`: no web e no Android, o botão, o modal de prévia editável com aviso de repo público, e os estados de carregando, erro e sucesso.

### Modified Capabilities
<!-- Nenhuma. `tarefa-github` (vínculo, #103) e `projeto-github` (#105) ainda estão em changes não arquivadas e não existem em openspec/specs. A regra "criar e editar tarefa não gravam o vínculo" continua valendo: o vínculo só é gravado pelo endpoint novo, especificado em `tarefa-github-issue-criacao`. -->

## Impact

- **Backend**:
  - `integracao/github/client`: `GithubAppClient` ganha `buscarRepositorio`, `criarIssue` e `fecharIssue`, e passa a tratar o 403 como permissão ausente nas chamadas feitas com o token da instalação.
  - `tarefa`: serviço novo de criação de issue, endpoints no `TarefaController`, DTOs `PreviaIssueGithubResponse` e `CriarIssueGithubRequest` (com flags `*Presente`), UPDATE condicional no `TarefaRepository`, validação do vínculo extraída da entidade.
  - Exceções novas em `shared/exception`.
- **Banco**: nenhuma migration. Usa as colunas e as constraints da V30.
- **Proxy**: nenhum prefixo novo (`/tarefas` já existe).
- **Contrato**: dois endpoints e dois DTOs novos, mudança aditiva.
- **Web**: `tarefaApi`, `TarefaDrawer` e um componente novo de diálogo.
- **Android**: `RotinaApi`, `Modelos.kt` e `TarefaDetalheTela`.
- **MCP**: só a regeneração dos tipos.
- **Dependências**: nenhuma nova.
- **Pré-requisitos**: #103, #104 e #105, já commitadas nesta branch.
