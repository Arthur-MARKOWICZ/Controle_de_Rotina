# Proposal

## Why

Hoje a ponte entre GitHub e tarefas é toda manual: a issue aberta vira *sugestão* que o usuário precisa aceitar (`github-sugestao`), e cada tarefa só vira issue depois de prévia e confirmação. Quem quer o fluxo sem atrito não tem como (issue #194). A mudança é opt-in por projeto, então o comportamento atual continua sendo o padrão.

## What Changes

- Dois toggles **independentes** no projeto ligado a um repositório, ambos **desligados por padrão**:
  - `githubCriarTarefaAuto`: `issues.opened` cria a tarefa já vinculada, sem passar pela caixa de sugestões. Desligado, continua gerando a sugestão pendente.
  - `githubCriarIssueAuto`: toda tarefa nova do projeto gera a issue no repo ligado, com título e descrição da tarefa. Desligado, nada muda (fluxo manual com prévia).
- As quatro combinações funcionam. Ligar ou desligar um toggle não altera o outro.
- **Sem loop**: tarefa nascida de issue não gera issue (já nasce vinculada); issue criada pelo App não gera tarefa (sinal `performed_via_github_app.id`, que o webhook já usa).
- **Falha do GitHub não desfaz a tarefa**: a issue é criada depois do commit da tarefa e fora da requisição. Se falhar (indisponível, permissão ausente, repo fora da instalação), a tarefa fica, a falha é registrada na tarefa e o usuário pode tentar pelo fluxo manual.
- **Permissão**: ligar `githubCriarIssueAuto` exige que a instalação tenha *Issues: read & write*; sem ela, 422 e o toggle não liga.
- **Repo desligado do projeto** (ou removido da instalação) desliga os dois toggles.
- **Web**: dois switches na seção "Repositório do GitHub" do formulário do projeto, visíveis só com repo ligado, com aviso (e confirmação) ao ligar a criação automática de issue em repo público. A tarefa com falha de criação automática mostra o aviso e mantém o botão manual.
- **Contrato**: `ProjetoResponse` ganha os dois booleanos, `AtualizarProjetoRequest` os aceita (ausente = não mexe), `TarefaResponse` ganha o código da última falha da criação automática. Regenerar `contract/openapi.json`, `schema.d.ts` do web e do MCP; validar os modelos Kotlin.

Fora de escopo (herdado da #194): sincronizar edições e comentários; sincronizar tags/labels (outra issue); criar issue para tarefas que já existem; telas no Android (só consome os campos novos do contrato).

## Capabilities

### New Capabilities
- `github-sync-automatica`: as duas opções por projeto (padrão, persistência, permissão, reset ao desligar o repo), a criação automática de issue ao criar tarefa (anti-loop, tarefa já ligada, falha registrada sem desfazer a tarefa) e as quatro combinações.
- `ui-github-sync-automatica`: switches no formulário do projeto, aviso de repo público e aviso de falha na tarefa.

### Modified Capabilities
- `github-sugestao`: `issues.opened` passa a criar a tarefa vinculada diretamente quando a opção do projeto está ligada (idempotente, sem sugestão).

## Impact

- **Backend**: `Projeto` (2 colunas + reset no desligar repo, inclusive os UPDATEs em massa do `ProjetoRepository`), `AtualizarProjetoRequest`/`ProjetoResponse`/`ProjetoService`; `GithubWebhookService.processarIssueAberta`; listener pós-commit em `tarefa` que reaproveita `GithubIssueTarefaService`; `Tarefa` + `TarefaResponse` (coluna de erro); `InstalacaoGithub`/`GithubAppClient` (ler permissões da instalação).
- **Banco**: uma migration (V39) com 3 colunas e uma CHECK.
- **Proxy**: nenhum prefixo novo.
- **Contrato**: campos aditivos em projeto e tarefa.
- **Web**: `RepositorioGithubSecao`, `projetoApi`, aviso na tarefa (`IssueGithubLink`/drawer). **MCP**: só tipos.
- **Deploy**: nenhum. O App já pede Issues read & write desde #106; instalações antigas sem a permissão recebem o 422 ao ligar.
