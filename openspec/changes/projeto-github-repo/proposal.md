# Proposal

## Why

As próximas fatias da integração com o GitHub (#58) precisam saber **em qual repositório** cada projeto vive. A #106 cria issues no repo do projeto, e a #107 roteia a issue que chega pelo webhook para o projeto certo. Esta fatia (issue #105) liga cada projeto a no máximo um repositório acessível pela instalação do GitHub App do usuário, ligação feita na #104.

## What Changes

- **Installation token** do GitHub App (`POST /app/installations/{id}/access_tokens`), com cache em memória por instalação até perto de expirar. É a primeira chamada que age como a instalação, e não como o App.
- **`GET /integracoes/github/repositorios`**: lista os repositórios acessíveis pela instalação do usuário como `{ id, nome, privado }`. Percorre todas as páginas do GitHub.
- **Banco (migration V32)**: `projeto.github_repo_id bigint` (id global do repo, que não muda quando o repo é renomeado ou transferido) e `projeto.github_repo varchar(140)` (`dono/repo` em minúsculas, para exibição e para a #106). Os dois vêm juntos ou ficam nulos, e há `UNIQUE (usuario_id, github_repo_id)`.
- **`PATCH /projetos/{id}`** aceita `githubRepoId` em três estados: ausente (não mexe), `null` (desliga) e valor (liga). Para ligar, o backend confirma com o installation token que o repo pertence à instalação e grava o nome canônico devolvido pelo GitHub. O cliente nunca informa o nome.
- **`ProjetoResponse`** passa a expor `githubRepoId` e `githubRepo`, ambos anuláveis.
- **Desconectar a conta do GitHub** (`DELETE /integracoes/github`) também desliga o repo de todos os projetos do usuário, na mesma transação que apaga o vínculo. Assim, nunca existe projeto com repo e sem conta conectada.
- **Erros novos**: sem conta conectada (409), repo fora da instalação (403) e repo já ligado a outro projeto do usuário (409, com o `projetoId` do conflito). O "GitHub indisponível" (502) e a "Integração indisponível" (503) da #104 são reaproveitados.
- **LGPD**: o export inclui os dois campos em cada projeto. A exclusão de conta já apaga os projetos por cascata.
- **Web**: no formulário de edição do projeto, uma seção "Repositório do GitHub" com um seletor dos repos da instalação, a opção de desligar e mensagens para cada erro. Se a conta não estiver conectada, a seção mostra um link para `/perfil/integracoes`.
- **Android**: mostra o repo ligado na lista de projetos (só leitura).
- **Contrato**: regenerar `contract/openapi.json` e os `schema.d.ts` do web e do MCP.
- **Deploy**: o App passa a pedir a permissão de repositório **Metadata: read** (documentado em `docs/deploy/https-producao.md`).

Fora de escopo:
- Escolher o repo ao **criar** o projeto. A ligação é feita só na edição, depois que o projeto existe.
- Mais de um repo por projeto, ou repos de mais de uma instalação.
- Reagir quando o repo sai do acesso da instalação (`installation_repositories.removed`) ou quando o App é desinstalado pelo GitHub (`installation.deleted`). Isso fica com a #107. Até lá, o projeto mantém o repo, e a #106 recebe o erro do GitHub.
- **Verificação de posse da instalação** (OAuth do usuário no fluxo de conexão, variante "A2" decidida na exploração). Ela muda o `confirmar` da #104 e entra como atualização da change `github-app-conexao`, que precisa ser aplicada **antes** do merge desta.
- Testes manuais com um GitHub App real. Ficam para o fim da série da #58.

## Capabilities

### New Capabilities
- `projeto-github`: na API, a ligação 1:1 entre um projeto e um repositório da instalação do usuário. Cobre a listagem de repos, a validação pela instalação, a unicidade por usuário, a resposta e o export, além da limpeza ao desconectar a conta.
- `ui-projeto-github`: escolher, trocar e desligar o repo no formulário de projeto do web, e exibir o repo ligado no Android.

### Modified Capabilities
<!-- Nenhuma. `integracao-github` (desconectar) e `ui-integracoes` ainda estão na change `github-app-conexao`, sem arquivar, por isso não existem em openspec/specs. A limpeza dos projetos ao desconectar é especificada em `projeto-github`. -->

## Impact

- **Backend**:
  - `integracao/github`: o client ganha o installation token com cache, a listagem de repos e a busca de repo por id; um serviço novo de repositórios; o endpoint de listagem; e o `desconectar` passa a limpar os projetos.
  - `projeto`: a entidade, o `AtualizarProjetoRequest` (desserializador com `githubRepoIdPresente`), o `ProjetoResponse`, o `ProjetoService.atualizar` e o `ProjetoRepository` (limpeza em lote).
  - Migration `V32__projeto_github_repo.sql`.
  - `ExportResponse.ProjetoExport` e `ExportService`.
  - Exceções novas no `ProblemDetail` e a tradução da constraint `uk_projeto_github_repo` no `ApiExceptionHandler`.
- **Proxy**: nenhum prefixo novo, porque `/integracoes` e `/projetos` já existem.
- **Contrato**: endpoint e DTO novos, mais campos em `ProjetoResponse`, `AtualizarProjetoRequest` e `ProjetoExport`. Todas as mudanças são aditivas.
- **Web**: `projetoApi`, `ProjetoFormPage` e um componente novo de seleção de repo; reaproveita `integracaoGithubApi` para o status.
- **Android**: `Modelos.kt` (`Projeto`) e `ProjetosTela`.
- **MCP**: só a regeneração dos tipos.
- **Dependências**: nenhuma nova.
- **Pré-requisitos**: #103 (V30) e #104 (V31), já commitadas nesta branch; atualização A2 da `github-app-conexao`.
