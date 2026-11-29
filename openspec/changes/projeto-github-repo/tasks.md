# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3: um caminho feliz, três anomalias (verificando que o estado não mudou) e três erros (status e `$.title`, tipo concreto da exceção ou mensagem de erro exibida).
- Testes que dependem de horário usam `Clock` fixo, sobretudo a renovação do token.
- Mocks do Vitest usam `vi.mocked(...)`.
- Não há prefixo de controller novo (`/integracoes` e `/projetos` já estão no proxy).
- Pré-requisito: a atualização A2 da change `github-app-conexao` já aplicada nesta branch.

## 1. Banco e domínio

- [x] 1.1 Criar `backend/src/main/resources/db/migration/V32__projeto_github_repo.sql` com as colunas e constraints do design D1. Verificar em `ProjetoGithubRepoMigrationIT` (Testcontainers, SQL direto):
  - **Feliz:** os projetos existentes ficam com as duas colunas `NULL`.
  - **Anomalias:** o mesmo `github_repo_id` em usuários diferentes é aceito; vários projetos sem repo convivem; excluir o usuário apaga o projeto com repo.
  - **Erros:** o mesmo repo em dois projetos do mesmo usuário (um deles arquivado) viola `uk_projeto_github_repo`; vínculo parcial viola `ck_projeto_github_completo`; id 0 ou nome em maiúsculas violam o CHECK. Conferir o nome da constraint na exceção.
- [x] 1.2 Em `Projeto`, adicionar os dois campos com getters, `ligarRepoGithub(long, String, Instant)` e `desligarRepoGithub(Instant)` (design D6). Verificar em `ProjetoTest`:
  - **Feliz:** liga e guarda o nome normalizado.
  - **Anomalias:** `" Dono/App "` vira `"dono/app"`; desligar sem repo não lança erro e só atualiza `updatedAt`; trocar de repo substitui os dois campos.
  - **Erros:** nome sem barra, id ≤ 0 e nome com caractere fora do regex lançam `IllegalArgumentException`, e os campos não mudam.
- [x] 1.3 Em `ProjetoRepository`, adicionar `findByUsuarioIdAndGithubRepoId` e o `@Modifying desligarReposGithub(usuarioId, agora)` (design D7). Verificar em `ProjetoRepositoryGithubIT`:
  - **Feliz:** desliga todos os projetos do usuário com repo.
  - **Anomalias:** não mexe em projetos de outro usuário; não altera o `updated_at` de projetos sem repo; inclui os arquivados.
  - **Erro:** a busca por repo de outro usuário devolve vazio.

## 2. Cliente do GitHub: installation token e repositórios

- [x] 2.1 No `GithubAppClient`, implementar `tokenDaInstalacao` com cache, renovação 5 min antes de expirar e invalidação em `desinstalar` e em 401 (design D2). Verificar em `GithubAppClientTest` (`MockRestServiceServer`, `Clock` mutável):
  - **Feliz:** a primeira chamada pede o token e a segunda reaproveita.
  - **Anomalias:** a 4 min de expirar, pede um novo; depois de `desinstalar`, pede um novo; instalações diferentes têm tokens diferentes.
  - **Erros:** `access_tokens` responde 404, 500 ou corpo sem `token` → `GithubIndisponivelException`. Conferir que o token não aparece no log (`OutputCaptureExtension`).
- [x] 2.2 Implementar `listarRepositorios(installationId)` com paginação e limite de 30 páginas (design D3). Verificar em `GithubAppClientTest`:
  - **Feliz:** uma página com dois repos, com o nome em minúsculas e o `privado` mapeado.
  - **Anomalias:** 150 repos em duas páginas; `total_count` 0 com lista vazia; a 31ª página não é pedida e um `WARN` é registrado.
  - **Erros:** 401 com o token (invalida o cache, e a próxima chamada pede um token novo), item sem `full_name` e timeout → `GithubIndisponivelException`.

## 3. Serviço, endpoint de listagem e exceções

- [x] 3.1 Criar `GithubNaoConectadoException` (409), `RepositorioForaDaInstalacaoException` (403, `githubRepoId`) e `RepositorioJaLigadoException` (409, `projetoId`), e traduzir `uk_projeto_github_repo` no `ApiExceptionHandler` (design D8). Verificar no `ApiExceptionHandlerTest` que a constraint vira 409 com o título certo e sem `projetoId`.
- [x] 3.2 Criar `RepositorioGithubService` com `listar` e `resolver` (design D4). Verificar em `RepositorioGithubServiceTest`:
  - **Feliz:** `resolver` acha o repo pelo id.
  - **Anomalias:** lista vazia; o id existe em outra instalação, mas não nesta; o `listar` não consulta o GitHub quando o usuário não tem vínculo.
  - **Erros:** sem vínculo → `GithubNaoConectadoException`; indisponível → `IntegracaoGithubIndisponivelException`; id ausente → `RepositorioForaDaInstalacaoException` com o id.
- [x] 3.3 Adicionar `GET /integracoes/github/repositorios` e o record `RepositorioGithubResponse(long id, String nome, boolean privado)`. Verificar em `IntegracaoGithubIT` (GitHub simulado):
  - **Feliz:** 200 com a lista.
  - **Anomalias:** paginação com 150 repos; instalação vazia → `[]`; dois usuários veem listas diferentes.
  - **Erros:** sem vínculo → 409 "GitHub não conectado"; GitHub 500 → 502 "GitHub indisponível"; sem token → 401. No `IntegracaoGithubIndisponivelIT`, sem configuração → 503.

## 4. Projeto: PATCH, resposta e desconexão

- [x] 4.1 Adicionar `githubRepoId` e `githubRepoIdPresente` ao `AtualizarProjetoRequest` (desserializador) e `githubRepoId` e `githubRepo` ao `ProjetoResponse` (design D6). Verificar em `AtualizarProjetoRequestTest` (ausente, `null`, valor, não numérico) e em `ProjetoResponseTest` (com e sem repo).
- [x] 4.2 Reescrever o `ProjetoService.atualizar` em leitura → GitHub → escrita, com `TransactionTemplate` (design D5). Verificar em `ProjetoServiceTest`:
  - **Feliz:** liga o repo resolvido.
  - **Anomalias:** o mesmo id atual não chama o `RepositorioGithubService`; campo ausente não chama; `null` desliga sem chamar; com 403, nome e tags do mesmo request não são gravados.
  - **Erros:** projeto de outro usuário → `ProjetoNaoEncontradoException` sem chamar o GitHub; repo em outro projeto → `RepositorioJaLigadoException` com o `projetoId`; `GithubIndisponivelException` propagada sem escrita.
- [x] 4.3 Cobrir os requisitos de `projeto-github` em `ProjetoGithubRepoIT` (GitHub simulado com `MockRestServiceServer` ou stub do client):
  - **Feliz:** ligar, conferir no `GET` e na listagem.
  - **Anomalias:** trocar libera o repo antigo; desligar com a integração indisponível → 200; duas ligações simultâneas do mesmo repo (dois threads) → um 200 e um 409, com só um projeto ligado.
  - **Erros:** 403 com `$.githubRepoId` e o nome não alterado; 409 "Repositório já ligado a outro projeto" com `$.projetoId` (inclusive com projeto arquivado); 409 "GitHub não conectado"; projeto alheio → 404 sem chamada ao GitHub.
- [x] 4.4 No `IntegracaoGithubService.desconectar`, desligar os repos dos projetos e apagar o vínculo na mesma transação, depois do GitHub (design D7). Verificar em `IntegracaoGithubIT`:
  - **Feliz:** 204 e os projetos (inclusive arquivados) sem repo.
  - **Anomalias:** GitHub 404 também limpa; projeto de outro usuário não é afetado; usuário sem projetos ligados → 204.
  - **Erros:** GitHub 500 → 502 e os projetos continuam ligados; sem vínculo → 404 e nenhum projeto muda; falha simulada no `delete` → rollback, com os projetos ainda ligados.

## 5. Export e contrato

- [x] 5.1 Adicionar os dois campos `@Nullable` em `ExportResponse.ProjetoExport` e preenchê-los no `ExportService` (design D9). Verificar em `ExportIT`: projeto ligado, sem repo e arquivado ligado; o projeto de outro usuário com o mesmo repo não aparece; nenhum token aparece no JSON.
- [x] 5.2 Regenerar o contrato:
  - `cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`
  - `cd frontend/frontend-web && npm run gerar:contrato`
  - `cd mcp && pnpm gerar:contrato`

  Verificar com `ContratoOpenApiIT` sem a flag e conferir no `openapi.json` que `githubRepoId` e `githubRepo` são anuláveis em `ProjetoResponse` e `ProjetoExport`, e que `githubRepoIdPresente` não aparece.
- [x] 5.3 Rodar `cd backend && mvn test` com o JaCoCo dentro do limite do `pom.xml`. Se o piso medido subir, elevar `jacoco.minimo.*`.

## 6. Web

- [x] 6.1 Expor as propriedades extras do ProblemDetail no `ApiError` (`propriedades`) pelo `lerErroApi` (design D10). Verificar em `lerErroApi.test.ts`:
  - **Feliz:** `projetoId` chega em `propriedades`.
  - **Anomalias:** um corpo sem extras deixa `propriedades` vazio; o HTML do proxy e o JSON inválido mantêm o fallback.
  - **Erros:** 409, 403 e 502 mantêm `status` e `title`.
- [x] 6.2 Adicionar `listarRepositoriosGithub()` ao `integracaoGithubApi.ts`. Verificar em `integracaoGithubApi.test.ts` com a matriz padrão: 2xx, 400, 401 → refresh, 404, 409 "GitHub não conectado", 500/timeout, HTML do proxy/JSON inválido.
- [x] 6.3 Criar `src/projeto/components/RepositorioGithubSecao.tsx` e usá-lo no `ProjetoFormPage` (design D10). Verificar em `RepositorioGithubSecao.test.tsx`:
  - **Feliz:** escolher um repo envia só `{ githubRepoId }` e mostra o novo nome.
  - **Anomalias:** integração indisponível ou falha no status → seção oculta; conta não conectada → link para `/perfil/integracoes`, sem seletor; instalação vazia → mensagem e salvar desabilitado; clique duplo → um único `PATCH`; desligar cancelado → nenhuma chamada.
  - **Erros:** 409 de repo já ligado → mensagem com link para `/projetos/{projetoId}`, mantendo o repo anterior; 403 → mensagem de repo fora do acesso; 502 na listagem → mensagem com "tentar de novo".

  No `ProjetoFormPage.test.tsx`, conferir que o submit do formulário principal não envia `githubRepoId`. Olhar o preview no desktop e em 375 px. *(Conferência visual no preview ainda não feita: a seção só aparece com o GitHub App configurado e conta conectada. Fica para o teste manual do fim da série da #58; comportamento coberto por `RepositorioGithubSecao.test.tsx` e `npm run build`.)*
- [x] 6.4 Rodar `cd frontend/frontend-web && npm run build` e `npm run test:coverage`, e verificar que a cobertura não cai abaixo do limite do `vite.config.ts` (elevar o limite se o piso subir).

## 7. Android

- [x] 7.1 Adicionar `githubRepoId` e `githubRepo` (padrão `null`) ao `Projeto` em `Modelos.kt` e criar a função pura `rotuloRepoGithub(projeto)` (design D11). Verificar em `commonTest`:
  - **Feliz:** repo presente → rótulo.
  - **Anomalias:** `null`, string vazia e JSON sem as chaves (decodifica sem falha).
  - **Erros:** `githubRepoId` como string no JSON → falha de decodificação tratada pelo caminho de erro já existente da `RotinaApi`; nome só com espaços → `null`; `githubRepo` presente sem `githubRepoId` → o rótulo continua aparecendo (só exibição).
- [x] 7.2 Mostrar o rótulo no card do `ProjetosTela`. Verificar com `cd mobile && ./gradlew :shared:jvmTest :shared:koverHtmlReportJvm :shared:koverVerifyJvm` e com a compilação do `androidApp`.

## 8. Documentação e fechamento

- [x] 8.1 Em `docs/deploy/https-producao.md`, documentar a permissão **Metadata: read-only** e a escolha de repositórios na instalação (design D12). Conferir lendo o arquivo.
- [x] 8.2 Rodar `npx @fission-ai/openspec validate projeto-github-repo --strict`.

## Workflow follow-up

- Anotar na #106: usar `projeto.github_repo` como destino e `tokenDaInstalacao` do `GithubAppClient`. Projeto sem repo → 422.
- Anotar na #107: rotear por `repository.id` → `(usuario_id, github_repo_id)`, atualizar `github_repo` se o nome mudou, tratar `installation.deleted` com a mesma limpeza do D7 e considerar `installation_repositories.removed`.
- Testes manuais com um GitHub App real ficam para o fim da série da #58.
- Arquivar a change depois do merge do PR.
