# Design

## Context

O motivo e o escopo estão em `proposal.md`. Os requisitos estão em `specs/tarefa-github-issue-criacao` e `specs/ui-tarefa-github-issue-criacao`.

Estado atual, nesta branch:
- **Vínculo na tarefa (#103, V30).** A tarefa tem `github_repo`, `github_issue_numero` e `github_issue_url`: os três juntos ou nenhum, e o repo em minúsculas. A constraint `uk_tarefa_github_issue (usuario_id, github_repo, github_issue_numero)` existe. Quem grava o vínculo é `Tarefa.vincularIssueGithub(repo, numero, url, Instant)`, que lança `IllegalStateException` se já houver vínculo e `IllegalArgumentException` se o formato for inválido. Hoje ninguém chama esse método.
- **Cliente do GitHub (#104 e #105).** O `GithubAppClient` emite o installation token e o guarda em cache, tem `listarRepositorios` e traduz rede, timeout, 5xx, 401, 403 e respostas malformadas em `GithubIndisponivelException` (502). Quando a integração não está configurada, `disponivel()` devolve `false` e o resultado é 503 (`IntegracaoGithubIndisponivelException`).
- **Repo do projeto (#105, V32).** O projeto guarda `github_repo_id` (o id global do repo, que é a chave) e `github_repo` (o nome em minúsculas, só para exibição). Ao desconectar a conta, o repo é desligado de todos os projetos. Por isso, um projeto com repo implica uma conta conectada.
- **Regra das fatias anteriores:** nenhuma chamada HTTP ao GitHub pode acontecer dentro de uma transação de escrita (`TransactionTemplate` em vez de `@Transactional` no método inteiro).
- **Nenhuma entidade usa `@Version`.** A constraint única não impede duas issues para a mesma tarefa, porque cada uma tem um número diferente.
- **Limites da tarefa:** título com até 120 caracteres e descrição com até 2000. Os dois cabem nos limites do GitHub (256 e 65536), então o conteúdo padrão nunca é recusado.
- **Web:** o `TarefaDrawer` já recebe `projetosAtivos: ProjetoResponse[]` do outlet, e cada projeto traz `githubRepo`. O `ApiError` guarda `status`, `message` e `title`.
- **Android:** `TarefaDetalheTela` já mostra o link da issue (`IssueGithub.kt`), e o `Projeto` do `Modelos.kt` já tem `githubRepo`.

## Goals / Non-Goals

**Goals:**
- No máximo uma issue ligada por tarefa, mesmo com pedidos simultâneos, e sem manter uma transação aberta durante a chamada ao GitHub.
- Nenhum texto sai para o GitHub sem passar pelo endpoint que o usuário confirmou. A prévia mostra a visibilidade atual do repo.
- Erros do GitHub que o usuário consegue resolver (falta de permissão) aparecem separados dos erros transitórios.

**Non-Goals:**
- Idempotência entre requisições de verdade, que exigiria uma tabela de reserva. A compensação cobre a corrida, e o botão desabilitado no cliente cobre o clique duplo.
- Garantir que a issue órfã seja fechada. É uma tentativa: quando falha, sobra uma issue aberta e um WARN no log.
- Ignorar no webhook as issues criadas pelo App. Isso é implementado na #107 e aqui só fica registrado (D9).

## Decisions

### D1. Fluxo do POST: ler → GitHub → UPDATE condicional → compensar
O `GithubIssueTarefaService` (novo, no pacote `tarefa/service`) não é `@Transactional` no método inteiro:
1. **Leitura** (transação read-only): `elegivel(usuarioId, tarefaId)` → `Alvo(tarefa, projeto)`, ou uma exceção (D5). Não chama o GitHub.
2. **Texto:** monta `titulo = request.titulo ?: tarefa.titulo` e `corpo = request.corpo ?: tarefa.descricao`. A validação do request já rodou no controller.
3. **GitHub** (fora de transação): `client.criarIssue(installationId, projeto.githubRepo, projeto.githubRepoId, titulo, corpo)` → `IssueCriada(numero, url)`.
4. **Escrita** (transação): `tarefaRepository.vincularIssueSeLivre(id, usuarioId, repo, numero, url, agora)`, que devolve as linhas afetadas.
   - **1 linha:** recarrega a tarefa e responde 201 com a `TarefaResponse`, montada como no `buscarPorId`.
   - **0 linhas:** `compensar(...)` e responde 409 (`TarefaJaLigadaAIssueException`).
   - **Exceção no passo 4** (`DataAccessException` ou qualquer `RuntimeException`): `compensar(...)` e relança a exceção, que vira 500 pelo handler padrão.
5. **`compensar`** chama `client.fecharIssue(installationId, repo, numero)` dentro de um `try/catch`. Se falhar, registra `log.warn("Issue órfã não fechada: {}#{}", repo, numero)` e engole a exceção. A resposta original (409 ou 500) não muda.

O UPDATE condicional em JPQL:
```sql
UPDATE Tarefa t SET t.githubRepo = :repo, t.githubIssueNumero = :numero, t.githubIssueUrl = :url, t.updatedAt = :agora
WHERE t.id = :id AND t.usuarioId = :usuarioId AND t.deletedAt IS NULL AND t.githubRepo IS NULL
```
Usa `@Modifying(clearAutomatically = true)`, como os outros `@Modifying` do repositório. Com duas transações concorrentes no Postgres (READ COMMITTED), a segunda espera o lock da linha e reavalia o `WHERE` depois do commit da primeira. Ela afeta 0 linhas, sem precisar de lock explícito. O `deletedAt IS NULL` cobre uma exclusão que aconteça entre os passos 1 e 4: o resultado é 0 linhas, e nesse caso também se compensa e responde 409. É um caso raro e aceitável, porque a tarefa apagada não fica vinculada.

Alternativa descartada: `SELECT ... FOR UPDATE` mantido durante a chamada HTTP. Prenderia uma conexão por até cerca de 13s (os timeouts de saída). Ver a exploração.
Alternativa descartada: coluna de reserva ("criando") com TTL. Traz mais estado e um job de limpeza para um caso que a compensação já resolve.

### D2. Validação do vínculo num lugar só
A validação de formato que hoje vive em `Tarefa.vincularIssueGithub` (normaliza o repo, aplica o regex da V30, exige número > 0 e URL com prefixo `https://github.com/`) passa para `static VinculoIssueGithub.validar(repo, numero, url) → VinculoIssueGithub`, um record no pacote `tarefa/entity`. A entidade e o service chamam o mesmo método. O service valida **antes** do UPDATE. Uma resposta do GitHub fora do formato (por exemplo, uma URL de outro host) vira `GithubIndisponivelException` e passa pela compensação, porque a issue já existe.

### D3. Cliente: repo pelo nome, conferido pelo id
O #105 (D3) descartou a rota `GET /repositories/{id}` por não ser documentada. Para manter essa decisão, esta fatia usa as rotas documentadas pelo nome e confere o id:
- `buscarRepositorio(installationId, nome) → RepoGithub(id, nome, privado)`: `GET /repos/{owner}/{repo}` com o token da instalação. O Spring segue o 301 de um repo renomeado. O `full_name` devolvido é normalizado para minúsculas.
- `criarIssue(installationId, nome, repoIdEsperado, titulo, corpo) → IssueCriada(numero, url)`: `POST /repos/{owner}/{repo}/issues` com `{ title, body }`. O `body` é omitido quando vazio. A resposta precisa ter `number`, `html_url` e `repository_url`. Antes de criar, o service chama `buscarRepositorio` e compara `id == projeto.githubRepoId`. Se forem diferentes, o repo foi apagado e recriado com o mesmo nome, e a resposta é `GithubIndisponivelException` sem criar nada.
- `fecharIssue(installationId, nome, numero)`: `PATCH /repos/{owner}/{repo}/issues/{n}` com `{ state: "closed", state_reason: "not_planned" }`.

A prévia também chama `buscarRepositorio` e faz a mesma comparação. Por isso, um POST custa duas chamadas ao GitHub (buscar e criar). É aceitável num fluxo manual. O nome canônico devolvido pelo GitHub é o que vai para `tarefa.github_repo`. Se o repo tiver sido renomeado, o vínculo fica com o nome atual, e o projeto continua com o nome antigo até ser religado (risco já registrado no #105).

Um POST num repo renomeado recebe 307 do GitHub, que mantém o método. Para não depender de redirect em POST, o `criarIssue` usa o `full_name` que o `buscarRepositorio` acabou de devolver.

### D4. 403 vira "Permissão do GitHub ausente" nas chamadas com o token da instalação
Hoje o `exigirSucesso` trata qualquer 401 ou 403 como problema do JWT do App. Nas três chamadas novas, que usam o token da instalação:
- **401:** tira o token do cache, como já acontece na `listarRepositorios`, e responde `GithubIndisponivelException`.
- **403:** responde `PermissaoGithubAusenteException` (502, "Permissão do GitHub ausente"). Isso inclui o rate limit secundário, que também usa 403. Na prática, quase sempre é falta da permissão Issues, e a mensagem continua útil. O WARN do log registra o status.
- **404** e **410:** respondem `GithubIndisponivelException`.

As chamadas que já existem não mudam.

### D5. Elegibilidade e exceções novas (`shared/exception`)
O `elegivel` aplica estas regras, em ordem:
1. Tarefa do usuário e não apagada. Se não, 404 `TarefaNaoEncontradaException` (a exceção que já existe).
2. Tarefa com `githubRepo != null`. Se sim, 409.
3. `projetoId == null`, projeto não encontrado, projeto arquivado ou `githubRepoId == null`. Em qualquer desses casos, 422.
4. Integração indisponível: 503. Fica por último, para que os erros de dados apareçam primeiro, mesmo sem a integração configurada.
5. Instalação do usuário ausente: não deveria acontecer, pela invariante do #105. Se acontecer, responde 422 com o mesmo título, por segurança.

| Exceção | Status | Título |
|---|---|---|
| `TarefaJaLigadaAIssueException` | 409 | "Tarefa já ligada a uma issue" |
| `ProjetoSemRepoGithubException` | 422 | "Projeto sem repositório do GitHub" |
| `PermissaoGithubAusenteException` | 502 | "Permissão do GitHub ausente" |

O nome `TarefaNaoElegivelException` já existe (é usado pelo plano), então não é reaproveitado.

### D6. API e DTOs
- `GET /tarefas/{id}/github-issue/previa` → `PreviaIssueGithubResponse(String repo, boolean privado, String titulo, String corpo)`, com todos os campos não nulos e `corpo` igual a `""` quando a tarefa não tem descrição.
- `POST /tarefas/{id}/github-issue` com `@RequestBody(required = false) @Valid CriarIssueGithubRequest` → `201 TarefaResponse`.
- `CriarIssueGithubRequest(@Nullable @Size(max = 256) @Pattern(regexp = "(?s).*\\S.*") String titulo, @Nullable @Size(max = 65536) String corpo)`. **Omitido ou `null`** significa "usar o valor da tarefa", e **`""`** no corpo significa "issue sem corpo". O Jackson já diferencia `null` de `""`, então não são necessárias flags `*Presente`. O título não é aparado: o usuário vê exatamente o que digitou. Só o título em branco é recusado.

Os dois ficam no `TarefaController`, que delega ao `GithubIssueTarefaService`. O prefixo continua `/tarefas`, então o proxy não muda.

### D7. Web
- `tarefaApi.ts` ganha `buscarPreviaIssueGithub(id)` e `criarIssueGithub(id, { titulo, corpo })`, com os tipos tirados do `schema.d.ts`.
- `CriarIssueGithubDialog.tsx` (novo, em `src/tarefa/`) recebe `tarefaId`, `aberto`, `aoFechar` e `aoCriar(tarefa)`. Ao abrir, carrega a prévia e mostra um destes estados: carregando, erro, ou o formulário com título e corpo. O aviso de repo público é um `role="alert"` acima dos campos. Um `ref` com flag barra o clique duplo, como nas outras telas.
- No `TarefaDrawer`, o botão aparece quando `!deletada && !tarefa.githubRepo && projetosAtivos.find(p => p.id === projetoId)?.githubRepo`. Os projetos arquivados não estão em `projetosAtivos`, o que bate com o 422 do backend. Com sucesso, o drawer atualiza o estado com a tarefa devolvida e chama `aoAtualizar`.
- Os erros são mapeados por `status` e `title`. No 409, o drawer recarrega a tarefa.

### D8. Android
- `RotinaApi` ganha `previaIssueGithub(id)` e `criarIssueGithub(id, titulo, corpo)`. O `Modelos.kt` ganha `PreviaIssueGithub`.
- Função pura `podeCriarIssueGithub(tarefa, projeto: Projeto?)` em `dominio/IssueGithub.kt`, testada no `jvmTest` com as regras do botão.
- Função pura `mensagemErroIssueGithub(status, title)` com o mapeamento dos erros da spec, também testada.
- No `TarefaDetalheTela`, o botão usa o projeto salvo da tarefa procurado em `opcoesProjeto.ativos`, a lista de projetos ativos que a tela já carrega, como o web faz com `projetosAtivos`. Não há chamada extra. O estado do diálogo (prévia, texto, envio e erros) fica no `EditarTarefaViewModel`, para ser testado sem Compose, e o diálogo é um `AlertDialog` com dois `OutlinedTextField`.

### D9. Anti-loop para a #107 (registro)
Uma issue criada com o token da instalação chega no `issues.opened` com `issue.performed_via_github_app.id` igual a `APP_GITHUB_APP_ID` e `sender.login` igual a `<slug>[bot]`. A #107 MUST ignorar esses eventos por esse sinal, sem depender do vínculo já estar gravado (o webhook pode chegar antes do commit do passo 4). A busca pelo vínculo continua como segunda linha de defesa. Vamos deixar um comentário na issue #107 apontando para esta decisão.

### D10. Configuração do App
Em `docs/deploy/https-producao.md`: **Repository permissions → Issues: Read and write**. Explicar que quem já instalou precisa aceitar a atualização no GitHub e que, até aceitar, a criação responde "Permissão do GitHub ausente".

## Risks / Trade-offs

- **[Issue órfã visível por alguns segundos]** → Só acontece em clique duplo vindo de dois dispositivos, ou em falha do banco. Ela é fechada como "not planned", e se o fechamento falhar fica o WARN com repo e número.
- **[Duas chamadas ao GitHub por criação]** → A busca do repo detecta um repo recriado com o mesmo nome e evita depender de redirect em POST. O custo é cerca de 1 segundo a mais numa ação manual.
- **[403 do rate limit secundário aparece como "permissão ausente"]** → A mensagem pode enganar em casos raros. O status fica no WARN do log.
- **[Texto publicado num repo que ficou público entre a prévia e o POST]** → A janela é de segundos e a escolha foi consciente. O POST não consulta a visibilidade de novo.
- **[Webhook da #107 antes do commit]** → Coberto pelo D9, quando a #107 for implementada.
- **[Tarefa apagada durante a criação]** → O UPDATE afeta 0 linhas, a issue é compensada e a resposta é 409. A mensagem "já tem issue" não descreve bem o que aconteceu, mas é um caso raríssimo.

## Migration Plan

1. Não há migration nem prefixo de proxy novo.
2. No App do GitHub, adicionar **Issues: Read and write**. Quem já instalou aceita a atualização no GitHub. Nenhuma instalação está em produção.
3. Rollback: remover os endpoints. Os vínculos já gravados continuam válidos para o código da #103.

## Open Questions

Nenhuma. As decisões foram tomadas na exploração: UPDATE condicional com compensação, prévia editável no servidor, e os padrões de elegibilidade.
