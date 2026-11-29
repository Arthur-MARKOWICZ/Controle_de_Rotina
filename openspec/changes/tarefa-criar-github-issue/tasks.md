# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3: um caminho feliz, três anomalias (com a verificação de que o estado não mudou) e três erros (status e `$.title`, o tipo concreto da exceção, ou a mensagem de erro exibida).
- Testes que dependem de horário usam `Clock` fixo.
- Mocks do Vitest usam `vi.mocked(...)`.
- Não há prefixo de controller novo (`/tarefas` já está no proxy) nem migration.

## 1. Domínio e repositório

- [x] 1.1 Criar o record `VinculoIssueGithub` com o `static validar(repo, numero, url)`, extraído de `Tarefa.vincularIssueGithub`, que passa a usá-lo (design D2). Verificar em `VinculoIssueGithubTest` e no `TarefaTest` que já existe (os testes atuais continuam verdes):
  - **Feliz:** `"Dono/App"`, 42 e uma URL válida devolvem o repo `"dono/app"`.
  - **Anomalias:** o repo com espaços é aparado; o número 1 é aceito; a URL com `/issues/42` é aceita sem outra checagem.
  - **Erros:** repo sem barra, número 0 e URL `http://` ou de outro host lançam `IllegalArgumentException`.
- [x] 1.2 Adicionar `vincularIssueSeLivre(id, usuarioId, repo, numero, url, agora)` ao `TarefaRepository`: um `@Modifying(clearAutomatically = true)` com o `WHERE` do design D1, que devolve um `int`. Verificar em `TarefaRepositoryGithubIT` (Testcontainers):
  - **Feliz:** 1 linha afetada e os três campos e o `updated_at` gravados.
  - **Anomalias:** uma tarefa já vinculada dá 0 linhas e mantém o vínculo; uma tarefa apagada dá 0 linhas; dois threads chamando ao mesmo tempo com números diferentes dão exatamente uma linha afetada no total.
  - **Erros:** a tarefa de outro usuário dá 0 linhas e não muda; um número repetido em outra tarefa do usuário viola `uk_tarefa_github_issue`; um repo fora do regex viola `ck_tarefa_github_repo`.

## 2. Cliente do GitHub

- [x] 2.1 No `GithubAppClient`, adicionar `buscarRepositorio(installationId, nome)` com o 401 tirando o token do cache, o 403 virando `PermissaoGithubAusenteException` e o 404 virando `GithubIndisponivelException` (design D3 e D4). Criar a `PermissaoGithubAusenteException` (502). Verificar em `GithubAppClientTest` (`MockRestServiceServer`):
  - **Feliz:** devolve id, nome em minúsculas e `privado`.
  - **Anomalias:** o nome com maiúsculas no `full_name` é normalizado; um repo público dá `privado` false; um 401 limpa o cache e a próxima chamada pede um token novo.
  - **Erros:** 403 → `PermissaoGithubAusenteException`; 404 → `GithubIndisponivelException`; corpo sem `id` → `GithubIndisponivelException`.
- [x] 2.2 Adicionar `criarIssue(installationId, nome, titulo, corpo)`, que omite o `body` quando ele é vazio, e `fecharIssue(installationId, nome, numero)` com `state_reason: not_planned` (design D3). Verificar em `GithubAppClientTest`:
  - **Feliz:** `criarIssue` envia `{ title, body }` e devolve número e `html_url`; `fecharIssue` envia o PATCH esperado.
  - **Anomalias:** com corpo `""`, o JSON vai sem `body`; título com acentos e emoji chega intacto; o token reaproveitado do cache não gera um novo `access_tokens`.
  - **Erros:** 403 → `PermissaoGithubAusenteException`; 410 → `GithubIndisponivelException`; resposta sem `number` ou `html_url` → `GithubIndisponivelException`. Conferir que o token não aparece no log.

## 3. Serviço de criação e exceções

- [x] 3.1 Criar `TarefaJaLigadaAIssueException` (409) e `ProjetoSemRepoGithubException` (422) com os títulos do design D5. Verificar em `ApiExceptionHandlerTest` o status e o `$.title` de cada uma, e da `PermissaoGithubAusenteException`.
- [x] 3.2 Criar o `GithubIssueTarefaService` com `previa(usuarioId, tarefaId)`, que aplica a ordem de elegibilidade do D5, compara o id do repo (D3) e monta título e corpo padrão. Verificar em `GithubIssueTarefaServiceTest` (com o client mockado):
  - **Feliz:** devolve o repo, `privado`, o título e a descrição da tarefa.
  - **Anomalias:** tarefa sem descrição → `corpo` `""`; subtarefa usa o projeto herdado; tarefa concluída é elegível.
  - **Erros:** tarefa vinculada → `TarefaJaLigadaAIssueException` sem chamar o client; projeto arquivado ou sem repo → `ProjetoSemRepoGithubException` sem chamar o client; o GitHub devolve outro id para o mesmo nome → `GithubIndisponivelException`.
- [x] 3.3 Implementar `criar(usuarioId, tarefaId, request)` com o fluxo ler → GitHub → UPDATE condicional → compensar do design D1. Verificar em `GithubIssueTarefaServiceTest`:
  - **Feliz:** com 1 linha afetada, devolve a tarefa vinculada, e `fecharIssue` não é chamado.
  - **Anomalias:** título e corpo omitidos usam a tarefa; com 0 linhas afetadas, `fecharIssue` é chamado e o resultado é `TarefaJaLigadaAIssueException`; se `fecharIssue` também falhar, continua `TarefaJaLigadaAIssueException` e um WARN com `repo#numero` é registrado (`OutputCaptureExtension`).
  - **Erros:** `criarIssue` lança `PermissaoGithubAusenteException` → ela é propagada sem UPDATE; o UPDATE lança `DataAccessException` → `fecharIssue` é chamado e a exceção é relançada; a resposta do GitHub com uma URL fora de `https://github.com/` → compensação seguida de `GithubIndisponivelException`.

## 4. Endpoints e contrato

- [x] 4.1 Criar `PreviaIssueGithubResponse` e `CriarIssueGithubRequest` com as validações do design D6, e os dois endpoints no `TarefaController`. Verificar em `TarefaGithubIssueIT` (com o `GithubAppClient` substituído por um stub ou com `MockRestServiceServer`):
  - **Feliz:** a prévia responde 200; o POST sem corpo responde 201 com `githubIssueNumero` e o `GET /tarefas/{id}` mostra o vínculo.
  - **Anomalias:** dois POSTs concorrentes (dois threads) dão um 201 e um 409, com uma só issue ligada e uma chamada de fechar no stub; a prévia não altera o `updatedAt`; `{ "corpo": "" }` chega ao stub sem corpo.
  - **Erros:** a tarefa de outro usuário dá 404 sem chamar o stub; tarefa vinculada → 409 "Tarefa já ligada a uma issue"; projeto sem repo → 422 "Projeto sem repositório do GitHub"; título em branco ou com 257 caracteres → 400 com o erro em `titulo`; o stub com 403 → 502 "Permissão do GitHub ausente" e a tarefa não muda.

  No `IntegracaoGithubIndisponivelIT` (ou equivalente), conferir que, sem configuração, a prévia dá 503.
- [x] 4.2 Regenerar o contrato:
  - `cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`
  - `cd frontend/frontend-web && npm run gerar:contrato`
  - `cd mcp && pnpm gerar:contrato`

  Verificar com `ContratoOpenApiIT` sem a flag. Conferir no `openapi.json` que `titulo` e `corpo` do request são opcionais e que os quatro campos da prévia são obrigatórios.
- [x] 4.3 Rodar `cd backend && mvn test`, com o JaCoCo dentro do limite do `pom.xml`. Se o piso medido subir, elevar `jacoco.minimo.*`.

## 5. Web

- [x] 5.1 Adicionar `buscarPreviaIssueGithub` e `criarIssueGithub` ao `tarefaApi.ts`. Verificar em `tarefaApi.test.ts` com a matriz padrão: 2xx, 400, 401 → refresh, 404, 409, 500/timeout, HTML do proxy/JSON inválido. Conferir também que o 502 preserva o `title`.
- [x] 5.2 Criar o `CriarIssueGithubDialog.tsx` (design D7). Verificar em `CriarIssueGithubDialog.test.tsx`:
  - **Feliz:** carrega a prévia, permite editar e envia `{ titulo, corpo }`, chamando `aoCriar` com a tarefa.
  - **Anomalias:** repo privado não mostra aviso; título apagado desabilita o criar; clique duplo envia um único POST; cancelar não chama a API.
  - **Erros:** prévia com 502 "Permissão do GitHub ausente" → mensagem de permissão, sem campos; prévia com 422 → mensagem de projeto sem repo; criação com 502 "GitHub indisponível" → mensagem de tentar de novo, mantendo o texto digitado.
- [x] 5.3 No `TarefaDrawer`, mostrar o botão com a condição do design D7, abrir o diálogo e atualizar a tarefa ao criar. No 409, recarregar a tarefa. Verificar em `TarefaDrawer.test.tsx`:
  - **Feliz:** projeto ativo com repo e tarefa sem issue → botão; ao criar, aparece o link da issue.
  - **Anomalias:** tarefa vinculada, projeto sem repo e tarefa apagada não mostram o botão.
  - **Erro:** 409 na criação → toast "Esta tarefa já tem uma issue" e a tarefa recarregada mostra o link.

  Olhar o diálogo no preview no desktop e em 375 px, com o backend simulado se o App não estiver configurado. *(Conferência visual ainda não feita: a porta 8080 estava ocupada por outro projeto e o botão só aparece com projeto ligado a um repo. Fica para o teste manual do fim da série da #58; comportamento coberto por `TarefaDrawer.test.tsx`, `CriarIssueGithubDialog.test.tsx` e `npm run build`.)*
- [x] 5.4 Rodar `cd frontend/frontend-web && npm run build` e `npm run test:coverage`, com a cobertura dentro do limite do `vite.config.ts`. Se o piso subir, elevar o limite.

## 6. Android

- [x] 6.1 Adicionar `PreviaIssueGithub` ao `Modelos.kt`, `previaIssueGithub` e `criarIssueGithub` à `RotinaApi`, e as funções puras `podeCriarIssueGithub(tarefa, projeto)` e `mensagemErroIssueGithub(status, title)` (design D8). Verificar em `commonTest`:
  - **Feliz:** projeto ativo com repo e tarefa sem issue → `true`; 201 decodifica a tarefa com o vínculo.
  - **Anomalias:** tarefa vinculada, projeto `null` ou sem repo, e tarefa apagada → `false`.
  - **Erros:** cada par status/title da spec gera a mensagem esperada (409, 422, 502 com permissão, 502 genérico).
- [x] 6.2 No `TarefaDetalheTela`, achar o projeto salvo entre os ativos, mostrar o botão e o `AlertDialog` de prévia editável com aviso de repo público, e atualizar a tela com a tarefa devolvida. Verificar com `cd mobile && ./gradlew :shared:jvmTest :shared:koverHtmlReportJvm :shared:koverVerifyJvm` e com a compilação do `androidApp`.

## 7. Documentação e fechamento

- [x] 7.1 Em `docs/deploy/https-producao.md`, documentar a permissão **Issues: Read and write**, a aceitação da atualização por quem já instalou e o erro "Permissão do GitHub ausente" (design D10). Conferir lendo o arquivo.
- [x] 7.2 Rodar `npx @fission-ai/openspec validate tarefa-criar-github-issue --strict`.

## Workflow follow-up

- Comentar na #107: ignorar `issues.opened` com `performed_via_github_app.id` igual ao id do App (design D9) e manter a checagem do vínculo como segunda defesa.
- Testes manuais com um GitHub App real ficam para o fim da série da #58.
- Arquivar a change depois do merge do PR.
