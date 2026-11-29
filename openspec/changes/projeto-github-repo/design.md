# Design

## Context

Motivação e escopo: ver `proposal.md`. Requisitos: `specs/projeto-github` e `specs/ui-projeto-github`.

Estado atual:
- O `GithubAppClient` (#104) só fala como o App (JWT RS256). Ele tem `buscarInstalacao` e `desinstalar`, traduz rede, timeout, 5xx, 401 e 403 para `GithubIndisponivelException` (502) e expõe `disponivel()`. O installation token ficou explicitamente para esta fatia.
- O `IntegracaoGithubService.desconectar` primeiro chama `desinstalar` no GitHub e só depois `repository.delete`, sem transação explícita. A regra da #104 é que nenhuma chamada HTTP ao GitHub aconteça dentro de uma transação de escrita.
- O `ProjetoService.atualizar` é `@Transactional` no método inteiro e substitui tags e objetivos quando o campo vem no request. O `AtualizarProjetoRequest` tem um desserializador próprio, com flags `*Presente` para diferenciar campo ausente de `null`.
- A V30 (`tarefa.github_repo`) fixou o formato do nome do repo: minúsculas, regex `^[a-z0-9._-]+/[a-z0-9._-]+$` e `varchar(140)`.
- O `ApiExceptionHandler` traduz `DataIntegrityViolationException` pelo nome da constraint (`uk_github_instalacao_*`).
- No web, o `ApiError` guarda só `status`, `message` e `title` do ProblemDetail. As propriedades extras (como `projetoId`) se perdem no `lerErroApi`.
- A conexão (#104) é tratada como funcionando, inclusive para instalações de organização. A verificação de posse (A2) é aplicada na change `github-app-conexao` e não muda nada aqui.

## Goals / Non-Goals

**Goals:**
- O id global do repo como chave de roteamento, que resiste a renomear e transferir o repo. O nome serve para exibição e para a #106.
- Nenhuma chamada ao GitHub dentro de transação de escrita, nem no `PATCH` do projeto nem no desconectar.
- Um único lugar que obtém e guarda em cache o installation token, para a #106 e a #107 reutilizarem.

**Non-Goals:**
- Paginar a listagem na nossa API. A lista é limitada pelo que a instalação acessa e volta inteira.
- Cache da lista de repositórios. Cada abertura do seletor consulta o GitHub.
- Atualizar `github_repo` quando o repo é renomeado. A #107 pode fazer isso ao receber o webhook, buscando pelo id.

## Decisions

### D1. Migration V32: id + nome, tudo ou nada, único por usuário
```sql
ALTER TABLE projeto
    ADD COLUMN github_repo_id BIGINT,
    ADD COLUMN github_repo VARCHAR(140);
ALTER TABLE projeto ADD CONSTRAINT uk_projeto_github_repo UNIQUE (usuario_id, github_repo_id);
ALTER TABLE projeto ADD CONSTRAINT ck_projeto_github_completo CHECK (
    (github_repo_id IS NULL AND github_repo IS NULL)
    OR (github_repo_id IS NOT NULL AND github_repo IS NOT NULL));
ALTER TABLE projeto ADD CONSTRAINT ck_projeto_github_repo_id CHECK (github_repo_id IS NULL OR github_repo_id > 0);
ALTER TABLE projeto ADD CONSTRAINT ck_projeto_github_repo CHECK (github_repo IS NULL OR github_repo ~ '^[a-z0-9._-]+/[a-z0-9._-]+$');
```
- A unicidade é por usuário e vale também para projetos arquivados. Na prática ela também é global, porque um repo pertence a uma única instalação e cada instalação a um único usuário (`uk_github_instalacao_installation`). Mesmo assim, a constraint fica por usuário: é o que o requisito diz e não depende dessa cadeia.
- O `UNIQUE` já cria o índice `(usuario_id, github_repo_id)` que a #107 vai usar para achar o projeto.

Alternativa descartada: guardar só o nome, como na V30. Renomear o repo quebraria o roteamento do webhook sem nenhum aviso.

### D2. Installation token no `GithubAppClient`, com cache em memória
- `tokenDaInstalacao(installationId)` faz `POST /app/installations/{id}/access_tokens` com o JWT do App e lê `token` e `expires_at`.
- O cache é um `ConcurrentHashMap<Long, TokenInstalacao(token, expiraEm)>`. O token é renovado quando `clock.instant() >= expiraEm − 5min`. Duas renovações simultâneas são inofensivas (vence a última) e por isso não há lock.
- O token sai do cache em `desinstalar(id)` e quando uma chamada com ele recebe 401. Nesse segundo caso a resposta é 502 e a próxima chamada pede um token novo.
- Se o GitHub responder 404 ao pedir o token (instalação removida pelo lado do GitHub, antes da #107), a resposta é 502 com log `WARN`. Ver Riscos.
- O token nunca vai para o log, para o banco nem para o export.

Alternativa descartada: pedir um token novo a cada chamada. Funciona, mas gasta uma assinatura RSA e uma ida ao GitHub a mais por operação, e a #107 vai chamar isso por webhook.

### D3. Uma operação de listagem, também usada para validar
- `listarRepositorios(installationId)` chama `GET /installation/repositories?per_page=100&page=n` até juntar `total_count` ou vir uma página vazia. O limite é de **30 páginas** (3.000 repos); acima disso, loga `WARN` e devolve o que juntou.
- O resultado é `List<RepoGithub(long id, String nome, boolean privado)>`, com `nome = full_name.toLowerCase(Locale.ROOT)`. Um item sem `id` ou `full_name` torna a resposta malformada e vira 502.
- **Para validar** o `githubRepoId` do `PATCH`, o serviço lista os repos e procura o id. Se não achar, responde 403.

Alternativa descartada: `GET /repositories/{id}`. É uma chamada a menos, mas a rota por id não aparece na referência REST oficial, e com o installation token o resultado de "existe, mas fora da instalação" não fica claro. A listagem é documentada e já é necessária para o seletor.

### D4. `RepositorioGithubService` em `integracao/github`
- `listar(usuarioId)`: com a integração indisponível, 503. Sem vínculo, `GithubNaoConectadoException` (409). Caso contrário, devolve `client.listarRepositorios(installationId)`.
- `resolver(usuarioId, repoId)`: `listar` + busca pelo id. Se não achar, `RepositorioForaDaInstalacaoException(repoId)` (403).
- Controller: `GET /integracoes/github/repositorios` no `IntegracaoGithubController`, devolvendo `List<RepositorioGithubResponse>`.

O 409 "GitHub não conectado" é uma exceção **nova**. O `ContaGithubNaoConectadaException` (404) da #104 continua valendo só para o `DELETE /integracoes/github`. Num `PATCH /projetos/{id}`, um 404 seria confundido com "projeto não encontrado".

### D5. `PATCH /projetos/{id}`: resolve fora da transação, grava dentro
O `ProjetoService.atualizar` deixa de ser `@Transactional` no método inteiro e passa a usar o `TransactionTemplate`:
1. **Leitura** (transação read-only): carrega o projeto do usuário (404 se for de outro usuário) e decide se precisa consultar o GitHub: só quando `githubRepoIdPresente`, o valor não é `null` e é diferente do atual.
2. **GitHub** (fora de transação): `repositorioGithubService.resolver(usuarioId, repoId)` → `RepoGithub`. Os erros 503, 409, 403 e 502 saem daqui, antes de qualquer escrita.
3. **Escrita** (transação): recarrega o projeto e aplica nome, descrição, tags, objetivos e o repo. Para o repo, `findByUsuarioIdAndGithubRepoId` em outro projeto lança `RepositorioJaLigadoException(projetoId)` (409). O `null` desliga.

Como o passo 2 vem antes de qualquer escrita, um 403 ou 502 não deixa o nome mudado pela metade. Duas ligações simultâneas passam pelo passo 3 juntas, e o `uk_projeto_github_repo` decide: o `ApiExceptionHandler` traduz a violação para o mesmo 409, sem `projetoId`, porque o handler não sabe qual projeto venceu.

Alternativa descartada: manter `@Transactional` e chamar o GitHub dentro. A conexão do banco ficaria presa até cerca de 13s (timeouts da #104).
Alternativa descartada: orquestrar no controller. Espalharia a regra de "quando consultar o GitHub" fora do service.

### D6. Domínio e request
- `Projeto.ligarRepoGithub(long id, String nome, Instant)` normaliza o nome para minúsculas e valida o formato da V30 e o `id > 0`, lançando `IllegalArgumentException`. `Projeto.desligarRepoGithub(Instant)` zera os dois campos. Não há setters públicos.
- No `AtualizarProjetoRequest`, entram `@Nullable @Positive Long githubRepoId` e `@Schema(hidden = true) boolean githubRepoIdPresente`, lidos no desserializador como `tagIds`. Um valor que não é número dá 400 pelo tratamento padrão de JSON inválido.
- No `ProjetoResponse`, entram `@Nullable Long githubRepoId` e `@Nullable String githubRepo`, preenchidos na última sobrecarga de `from(...)`.
- O `CriarProjetoRequest` não muda: ligar o repo só acontece na edição.

### D7. Desconectar limpa os projetos na mesma transação do delete
No `IntegracaoGithubService.desconectar`, depois do `client.desinstalar` com sucesso (ou com 404), um `TransactionTemplate` executa:
- `projetoRepository.desligarReposGithub(usuarioId, agora)`: `@Modifying` com `UPDATE projeto SET github_repo_id = NULL, github_repo = NULL, updated_at = :agora WHERE usuario_id = :usuarioId AND github_repo_id IS NOT NULL`;
- `repository.delete(instalacao)`.

Se o GitHub falhar, nada disso roda e os projetos continuam com o repo. A dependência `integracao/github → projeto/repository` segue a direção certa: a integração conhece o domínio, e não o contrário.

A exclusão de conta não precisa de nada, porque a cascata da V29 apaga os projetos.

### D8. Exceções novas (`shared/exception`)
| Exceção | Status | Título | Propriedade |
|---|---|---|---|
| `GithubNaoConectadoException` | 409 | "GitHub não conectado" | — |
| `RepositorioForaDaInstalacaoException` | 403 | "Repositório fora da instalação" | `githubRepoId` |
| `RepositorioJaLigadoException` | 409 | "Repositório já ligado a outro projeto" | `projetoId` (ausente quando vem da constraint) |

O `ApiExceptionHandler` ganha um caso para `uk_projeto_github_repo`.

### D9. Export
`ExportResponse.ProjetoExport` ganha `@Nullable Long githubRepoId` e `@Nullable String githubRepo`. É uma mudança aditiva, então o `VERSAO_ATUAL` continua 1.

### D10. Web: seção autocontida no hub do projeto
- `src/projeto/components/RepositorioGithubSecao.tsx` recebe o projeto e um `onAtualizado(projeto)`. Ele carrega o status com `buscarStatusGithub()` ao montar. Se o status falhar, a seção fica oculta, como se a integração estivesse indisponível: é um recurso secundário, e o hub não pode quebrar por causa dele.
- A lista de repos só é carregada quando o seletor abre, com `listarRepositoriosGithub()`, novo no `integracaoGithubApi.ts`.
- Salvar e desligar chamam `atualizarProjeto(id, { githubRepoId })` com **só** esse campo. Isso não interfere no submit do formulário principal, que continua sem enviar `githubRepoId` (ausente = não mexe).
- Um `ref` com flag barra o clique duplo, como nas outras páginas. O desligar usa o `useConfirmDialog` que já existe.
- Para o link "ver projeto" no 409, o `ApiError` ganha `propriedades?: Record<string, unknown>`, preenchido pelo `lerErroApi` com os campos do ProblemDetail que não são padrão. A mudança é aditiva e os chamadores atuais não mudam.
- O link do repo é montado como `https://github.com/${githubRepo}` somente quando o nome bate com o regex da V30. Fora disso, aparece só o texto.

### D11. Android
`Modelos.kt`: `Projeto` ganha `githubRepoId: Long? = null` e `githubRepo: String? = null`. Os valores padrão garantem compatibilidade com respostas antigas. Uma função pura `rotuloRepoGithub(projeto): String?` devolve `null` para nulo ou vazio e é testada no `jvmTest`. O `ProjetosTela` mostra essa linha abaixo do nome.

### D12. Configuração do App (documentação)
Em `docs/deploy/https-producao.md`: **Repository permissions → Metadata: read-only**. Ao instalar, o usuário escolhe "All repositories" ou "Only select repositories", e só os escolhidos aparecem no seletor. As permissões de Issues entram na #106.

## Risks / Trade-offs

- **[Instalação removida pelo GitHub antes da #107]** → O vínculo local fica, o pedido de token responde 404 e a listagem e o `PATCH` respondem 502. O usuário resolve desconectando e conectando de novo (o `DELETE` trata 404 como sucesso). A #107 fecha isso com o `installation.deleted`.
- **[Repo removido do acesso da instalação]** → O projeto mantém o repo. Religar o mesmo repo não consulta o GitHub (mesmo id), então só a #106 vai perceber o problema (502/422). A #107 pode tratar `installation_repositories.removed`.
- **[Listagem lenta em instalações grandes]** → Até 30 chamadas sequenciais. É aceitável para um caso de uso pessoal, e o `WARN` mostra quando o limite é atingido.
- **[Validar listando tudo]** → Um `PATCH` custa N páginas. Com `per_page=100`, isso é 1 chamada para quase todos os usuários.
- **[Cache por instância]** → Com mais de uma réplica, cada uma pede o próprio token. Isso não quebra nada: o GitHub aceita vários tokens válidos ao mesmo tempo.
- **[Nome desatualizado após renomear o repo]** → Só afeta a exibição e a #106 (o GitHub redireciona o nome antigo). Religar o repo atualiza o nome, e a #107 pode atualizar pelo id.
- **[`atualizar` deixa de ser `@Transactional` no método inteiro]** → Duas transações curtas em vez de uma. Entre a leitura e a escrita, outro `PATCH` pode mudar o projeto, mas a escrita recarrega a entidade e vence a última, como já acontece hoje entre requisições.

## Migration Plan

1. Aplicar antes a atualização A2 da `github-app-conexao` (mesma branch).
2. A V32 é aditiva: os projetos existentes ficam sem repo.
3. No App do GitHub, adicionar **Metadata: read-only**. Instalações que já existem precisam aceitar a nova permissão no GitHub, mas nenhuma está em produção.
4. Não há prefixo de proxy novo, então não é preciso fazer rebuild do nginx por esse motivo.
5. Rollback: a V32 pode ficar no banco, porque código antigo ignora as colunas.
