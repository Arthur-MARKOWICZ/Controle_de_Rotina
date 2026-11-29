# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3: um caminho feliz, três anomalias (verificando que o estado não mudou) e três erros (tipo concreto da exceção ou mensagem de erro exibida).
- Mocks do Vitest usam `vi.mocked(...)`.
- Não há endpoint novo nem prefixo novo, então não há mudança de proxy.

## 1. Banco e domínio

- [x] 1.1 Criar `backend/src/main/resources/db/migration/V30__tarefa_github_issue.sql` com:
  - `github_repo varchar(140)`, `github_issue_numero integer` e `github_issue_url varchar(500)`, todos anuláveis;
  - `uk_tarefa_github_issue UNIQUE (usuario_id, github_repo, github_issue_numero)`, sem filtro de soft delete;
  - os três `CHECK` do design D3 (tudo ou nada, número > 0, regex do repo em minúsculas).

  Verificar em `TarefaGithubVinculoMigrationIT` (Testcontainers, SQL direto):
  - **Feliz:** as tarefas existentes ficam com os três campos `NULL`.
  - **Anomalias:** o mesmo vínculo com outro usuário é aceito; o mesmo número em outro repo é aceito; várias tarefas sem vínculo convivem.
  - **Erros:** vínculo duplicado do mesmo usuário (inclusive com uma tarefa apagada) viola `uk_tarefa_github_issue`; vínculo parcial viola o CHECK; número 0 ou repo em maiúsculas viola o CHECK. Conferir o nome da constraint na exceção.
- [x] 1.2 Em `Tarefa`:
  - adicionar os três campos, sem setters públicos, e os getters;
  - adicionar `vincularIssueGithub(String repo, int numero, String url)`, seguindo o design D4 (normaliza para minúsculas, valida formato, lança `IllegalStateException` se já houver vínculo).

  Verificar em `TarefaTest`:
  - **Feliz:** vincula e guarda o repo normalizado.
  - **Anomalias:** `" Dono/Repo "` vira `"dono/repo"`; tarefa apagada pode ser vinculada; tentativa recusada não altera nenhum campo.
  - **Erros:** repo sem barra, número ≤ 0 e URL `http://` ou de outro host lançam `IllegalArgumentException`; segundo vínculo lança `IllegalStateException`.
- [x] 1.3 Criar `TarefaGithubVinculoIT` (repositório e JPA, Testcontainers), gravando pelo método de domínio:
  - **Feliz:** o vínculo persiste e é relido.
  - **Anomalias:** tarefa de A apagada e outra tarefa de A ligada à mesma issue → `DataIntegrityViolationException` e a segunda tarefa continua sem vínculo; `Dono/Repo` contra `dono/repo` colide; usuário B pode ligar a mesma issue.
  - **Anomalia extra:** a exclusão da conta de A (`UsuarioRepository.excluirPorId`) remove as tarefas vinculadas e libera a issue para um novo cadastro.

## 2. API e export

- [x] 2.1 Adicionar `@Nullable String githubRepo`, `@Nullable Integer githubIssueNumero` e `@Nullable String githubIssueUrl` ao `TarefaResponse`, preenchidos na última sobrecarga de `from(...)`. Verificar em `TarefaResponseTest`:
  - tarefa vinculada → os três preenchidos;
  - sem vínculo → os três `null`;
  - tarefa apagada vinculada → os três preenchidos e `deletada` true.
- [x] 2.2 Em `TarefaIT`, cobrir os requisitos "Tarefa expõe o vínculo" e "A API não grava o vínculo" (o vínculo é gravado por repositório no setup):
  - **Feliz:** `GET /tarefas/{id}` e a listagem trazem os campos.
  - **Anomalias:** `GET /tarefas?somenteDeletadas=true` traz o vínculo da apagada; `PATCH` com `githubIssueNumero` 99 e título novo muda só o título; `POST` com `githubRepo` cria a tarefa sem vínculo.
  - **Erros:** `GET` de tarefa vinculada de outro usuário → `404` e `$.title` igual ao das demais rotas de tarefa; `PATCH` inválido (duração 10) em tarefa vinculada → `400` "Dados inválidos" e o vínculo continua igual; sem token → `401` "Não autorizado".
- [x] 2.3 Adicionar os três campos `@Nullable` a `ExportResponse.TarefaExport` e preenchê-los em `ExportService`. Verificar:
  - `ExportIT` (o `ExportServiceTest` usa `EntityManager` mockado, então o mapeamento é provado com dados reais): tarefa vinculada, sem vínculo e apagada vinculada; a tarefa de B ligada à mesma issue não aparece.
- [x] 2.4 Regenerar o contrato:
  - `cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`
  - `cd frontend/frontend-web && npm run gerar:contrato`
  - `cd mcp && pnpm gerar:contrato`

  Verificar com `ContratoOpenApiIT` sem a flag e conferir no `openapi.json` que os três campos estão anuláveis em `TarefaResponse` e em `TarefaExport`.

## 3. Web

- [x] 3.1 Criar `frontend/frontend-web/src/tarefa/issueGithubLink.ts` com a função pura `issueGithubLink(tarefa)` (design D5). Verificar em `issueGithubLink.test.ts`:
  - **Feliz:** vínculo válido → `href`, rótulo "Issue #12" e nome acessível com repo e número.
  - **Anomalias:** campos `null`, campos ausentes e número ausente com URL presente → `null`.
  - **Erros:** `javascript:`, `http://github.com/...` e `https://evil.example/...` → `null`.
- [x] 3.2 Criar o componente `IssueGithubLink` (âncora com `target="_blank"`, `rel="noopener noreferrer"`, `aria-label`) e usá-lo no `TarefaCard` (junto aos badges) e no `TarefaDrawer` (área de leitura, fora do `TarefaForm`; design D6). Verificar em `TarefaCard.test.tsx` e `TarefaDrawer.test.tsx`:
  - link presente com os atributos;
  - o link do card é separado do link do título (não abre o drawer);
  - sem vínculo, não há link;
  - tarefa apagada no drawer mantém o link;
  - URL `javascript:` não renderiza link e o título aparece;
  - o formulário não tem campo de issue.

  Conferir no preview em desktop e em 375 px.
- [x] 3.3 Rodar `cd frontend/frontend-web && npm run build` (o `tsc -b` checa também os testes) e `npm run test:coverage`, e verificar que não fica abaixo do limite do `vite.config.ts`.

## 4. Android

- [x] 4.1 Adicionar `githubRepo`, `githubIssueNumero` e `githubIssueUrl` (default `null`) ao `Tarefa` em `mobile/shared/.../api/Modelos.kt`. Verificar com o teste de contrato dos modelos e com um caso de decodificação de JSON sem as chaves (sem falha, campos `null`).
- [x] 4.2 Criar a função pura `linkIssueGithub(tarefa): LinkIssue?` em `dominio`, com a mesma regra do web. Verificar em `commonTest`:
  - **Feliz:** vínculo válido.
  - **Anomalias:** campos `null`, número ausente e URL vazia → `null`.
  - **Erros:** `javascript:`, `http:` e outro host → `null`.
- [x] 4.3 Na `TarefaDetalheTela`, mostrar "Issue #N" quando `linkIssueGithub` devolver valor e abrir com `LocalUriHandler.current.openUri`. Verificar com `cd mobile && ./gradlew :shared:jvmTest :shared:koverVerifyJvm` e no emulador, tocando no link de uma tarefa vinculada por SQL. *(Conferência no emulador dispensada pelo autor em 2026-11-25: não havia emulador nem dispositivo; coberto por `jvmTest`, `IssueGithubTest` e compilação do `androidApp`.)*

## 5. Documentação e fechamento

- [x] 5.1 Marcar `plans/negocio/projetos/github-link.md` como substituído: um aviso no topo apontando para a #58 e para esta change, explicando que a URL digitada à mão foi trocada pelo vínculo repo + número. Conferir lendo o arquivo.
- [x] 5.2 Rodar `cd backend && mvn test` (JaCoCo dentro do limite) e `npx @fission-ai/openspec validate tarefa-github-issue-vinculo --strict`. Se a cobertura medida subir, elevar o limite da stack para o novo piso.

## Workflow follow-up

- Anotar na #107 a regra herdada: "existe tarefa com (usuário, repo, número), apagada ou não → ignora a issue", e a questão aberta do `github_issue_id`.
- Arquivar a change depois do merge do PR.
