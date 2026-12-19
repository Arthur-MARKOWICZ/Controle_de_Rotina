# Tasks

Regra de testes: cada unidade com lógica fecha com ≥ 7 cenários (1 feliz + 3 anomalias + 3 erros), com `Clock` fixo. Rodar `mvn test`, `npm run test:coverage` e `npm run build` no fim; elevar o piso de cobertura se subir.

## 1. Banco e entidades

- [x] 1.1 Criar `V39__projeto_github_sync_auto.sql` (colunas em `projeto` e `tarefa`, CHECK de repo ligado). Verificar: `GithubSugestaoWebhookMigrationIT`-like novo IT aplica a migration e a CHECK rejeita flag ligada sem repo.
- [x] 1.2 `Projeto`: campos, getters e `definirSyncGithub(...)`; `desligarRepoGithub` e os UPDATEs `desligarReposGithub`/`desligarReposGithubPorIds` zeram as flags. Verificar: teste unitário + IT dos UPDATEs em massa com flags ligadas.
- [x] 1.3 `Tarefa`: coluna `githubIssueAutoErro` + `registrarFalhaIssueAuto`; `vincularIssueSeLivre` limpa o erro. Verificar: testes de repositório (falha registrada, limpa no vínculo manual).

## 2. API do projeto

- [x] 2.1 `AtualizarProjetoRequest`/`ProjetoResponse`/`ProjetoService`: dois booleanos (ausente = não mexe, 422 sem repo, troca de repo zera). Verificar: IT cobrindo padrão desligado, independência dos toggles, 422 sem repo, 404 de outro usuário, 400 com tipo inválido.
- [x] 2.2 `GithubAppClient.buscarInstalacao` lê `permissions.issues`; `InstalacaoGithub.issuesEscrita`; ligar `githubCriarIssueAuto` confere permissão e `disponivel()` fora de transação. Verificar: testes de client (`permissions` presente/ausente/malformado) e IT com 422 "Permissão do GitHub ausente", 502 indisponível e desligar com GitHub fora do ar.

## 3. Issue → tarefa

- [x] 3.1 Extrair a montagem da tarefa vinculada de `GithubSugestaoService.aceitar` para uso compartilhado. Verificar: `GithubSugestaoServiceTest`/`GithubSugestaoIT` seguem verdes sem alteração de comportamento.
- [x] 3.2 `GithubWebhookService.processarIssueAberta`: flag ligada e projeto ativo → tarefa vinculada, sem sugestão; arquivado → sugestão; não publica `TarefaCriadaEvent`. Verificar: testes de serviço + IT de webhook: ligada, desligada, redelivery (mesmo e outro delivery id), issue do App, PR, projeto arquivado, corrida na unicidade.

## 4. Tarefa → issue

- [x] 4.1 `TarefaCriadaEvent` publicado por `TarefaService.criar` e listener `@Async @TransactionalEventListener(AFTER_COMMIT)` que chama `GithubIssueTarefaService.criar`, registra falha com código e nunca propaga. Verificar: testes do listener (flag ligada/desligada, sem projeto, sem repo, já ligada, 403, 502) e IT em que a criação da tarefa responde 201 mesmo com o GitHub falhando e o erro fica na tarefa.
- [x] 4.2 `TarefaResponse.githubIssueAutoErro` (anulável com `@Nullable`). Verificar: IT de leitura da tarefa com e sem falha.
- [x] 4.3 Matriz das 4 combinações num IT (tarefa criada no app × issue aberta no GitHub, com o webhook da issue do próprio App no meio) provando zero loop. Verificar: IT verde com asserções de contagem de tarefas, issues e sugestões.

## 5. Contrato

- [x] 5.1 `cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`; `cd frontend/frontend-web && npm run gerar:contrato`; `cd mcp && pnpm gerar:contrato`; ajustar modelos Kotlin de projeto/tarefa em `mobile/shared`. Verificar: `git diff` só com campos aditivos e `./gradlew :shared:jvmTest` verde.

## 6. Web

- [x] 6.1 `projetoApi` + `RepositorioGithubSecao`: dois switches visíveis só com repo ligado, estado salvo, erro 422/502 exibido e switch revertido. Verificar: testes de componente (matriz 2xx, 400, 401→refresh, 404, 409, 500, JSON inválido onde aplicável).
- [x] 6.2 Confirmação ao ligar "Criar issue ao criar tarefa" em repo público (cancelar não salva; privado liga direto). Verificar: testes de componente dos dois caminhos.
- [x] 6.3 Aviso de falha na tarefa (`IssueGithubLink`/drawer) mantendo o botão manual. Verificar: teste do componente com e sem `githubIssueAutoErro`.

## 7. Fechamento

- [x] 7.1 `mvn test`, `npm run test:coverage`, `npm run build` (tsc dos testes) e `pnpm test:coverage` do MCP verdes; subir o piso de cobertura se o medido subiu. Verificar: saída dos comandos.
- [ ] 7.2 Teste manual local: projeto com repo, as 4 combinações (issue real num repo de teste privado). Verificar: sem duplicata, tarefa criada mesmo com a permissão removida.

## 8. Mitigações de revisão (issue 160)

- [x] 8.1 Issue→tarefa automática só com `author_association` `OWNER`/`MEMBER`/`COLLABORATOR`; demais viram sugestão. Payload de teste com `OWNER` no caminho feliz. Texto de ajuda no switch. Spec D5.
- [x] 8.2 Ack de repo público no backend (`githubCriarIssueAutoAckPublico` só no pedido, 422 "Confirmação de repositório público ausente"). UI envia ack após `confirm()`. Listener não pula repo público. Spec D7.
