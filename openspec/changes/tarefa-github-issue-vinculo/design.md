# Design

## Context

Motivação e escopo: ver `proposal.md`. Requisitos: `specs/tarefa-github` e `specs/ui-tarefa-github`.

Estado atual:
- `Tarefa` é uma entidade JPA com soft delete (`deleted_at`), `@Table(name = "tarefa")`, sem `@Version`.
- O `TarefaResponse` é montado só na última sobrecarga de `TarefaResponse.from(...)`; nenhum outro lugar chama o construtor. Os campos novos entram ali.
- A V29 deixou as FKs para `usuario` em `ON DELETE CASCADE`. Apagar a conta apaga as tarefas e, com elas, os vínculos.
- O export (`ExportService`) monta `TarefaExport` a partir da entidade, sem filtrar apagadas.
- O web e o Android ainda não têm nenhum link externo, então não há componente para reaproveitar.
- O Spring Boot já ignora propriedades desconhecidas no JSON de entrada. Por isso, campos de vínculo enviados em POST/PATCH são descartados sem configuração extra.

## Goals / Non-Goals

**Goals:**
- O banco é a fonte da verdade das regras de vínculo: unicidade, tudo ou nada, número positivo e formato do repo. A #106 e a #107 herdam essas garantias sem repetir validação.
- Um único ponto de escrita no domínio, pronto para a #106 e a #107, sem exposição HTTP.

**Non-Goals:**
- Traduzir a violação de unicidade em 409 HTTP. Não existe caminho HTTP de escrita nesta fatia; a #106 faz o mapeamento quando criar o seu.
- Guardar o id global da issue no GitHub (ver Riscos).

## Decisions

### D1. Três colunas, URL guardada mesmo sendo derivável
`github_repo varchar(140)`, `github_issue_numero integer`, `github_issue_url varchar(500)`.

A URL seria derivável de repo e número (`https://github.com/{repo}/issues/{n}`). Mesmo assim ela é guardada, porque é o `html_url` que o GitHub devolve na #106 e na #107. Guardar o valor recebido evita que o cliente monte URL e mantém o link certo mesmo que o formato mude.

Alternativa descartada: só `githubIssueUrl`, como no plano antigo. Sem repo e número em colunas próprias, a unicidade e a consulta anti-loop da #107 dependeriam de interpretar a URL.

### D2. Unicidade sem filtro de soft delete
`ALTER TABLE tarefa ADD CONSTRAINT uk_tarefa_github_issue UNIQUE (usuario_id, github_repo, github_issue_numero)`.

No Postgres, `NULL` não colide em `UNIQUE`, então tarefas sem vínculo não são afetadas.

Escolhido em vez de um índice parcial `WHERE deleted_at IS NULL` por dois motivos:
- A tarefa apagada continua dona da issue, então o anti-loop da #107 é uma consulta simples.
- Restaurar uma tarefa nunca colide com outra.

Custo aceito: uma issue ligada a uma tarefa apagada não gera tarefa nova. Para recuperar, o usuário restaura a tarefa.

### D3. Regras de formato em `CHECK` no banco
```
CHECK ((github_repo IS NULL AND github_issue_numero IS NULL AND github_issue_url IS NULL)
    OR (github_repo IS NOT NULL AND github_issue_numero IS NOT NULL AND github_issue_url IS NOT NULL))
CHECK (github_issue_numero IS NULL OR github_issue_numero > 0)
CHECK (github_repo IS NULL OR github_repo ~ '^[a-z0-9._-]+/[a-z0-9._-]+$')
```
O regex do repo já exige minúsculas, então o banco também barra um repo gravado sem normalizar.

Alternativa descartada: validar só na entidade. A #107 pode gravar por outro caminho (aceitar sugestão), e o banco é o único ponto comum a todos.

### D4. Escrita só pelo método de domínio `Tarefa.vincularIssueGithub(repo, numero, url, updatedAt)`
- Normaliza o repo com `trim().toLowerCase(Locale.ROOT)`.
- Valida antes do banco e lança `IllegalArgumentException` para repo nulo ou fora do formato, número ≤ 0 e URL que não comece com `https://github.com/`.
- Lança `IllegalStateException` se a tarefa já tiver vínculo. A #106 transforma isso em 409.
- Recebe `updatedAt`, como os demais métodos que alteram a tarefa.

Não há setters públicos para os três campos. Nenhum service ou controller chama o método nesta fatia; só os testes e, depois, a #106 e a #107.

A validação na entidade dá erro claro em teste unitário. Os `CHECK` do D3 garantem o resto, caso alguém grave por SQL.

### D5. Link no cliente com validação defensiva
O servidor é a única fonte dos dados, mas o cliente não confia cegamente em `href`. Uma URL `javascript:` vinda de um bug ou de dado antigo seria XSS no web.

- **Web**: utilitário puro `issueGithubLink(tarefa)` que devolve `{ href, rotulo, nomeAcessivel } | null`, mais o componente `IssueGithubLink`, usado no `TarefaCard` e no `TarefaDrawer`. O componente exige `href` começando com `https://github.com/` e `githubIssueNumero` presente.
- **Android**: a mesma regra numa função pura em `dominio` (`linkIssueGithub(tarefa): LinkIssue?`), testada em `commonTest`. A `TarefaDetalheTela` usa `LocalUriHandler.current.openUri`.
- Os campos novos no modelo `Tarefa` do mobile têm default `null`, para decodificar respostas sem as chaves.

Alternativa descartada: montar a URL no cliente a partir de repo e número. Duplicaria a regra e divergiria do `html_url` real.

### D6. No `TarefaDrawer`, o link fica fora do formulário
O link aparece junto às informações de leitura do detalhe, perto do projeto vinculado, e não como campo do `TarefaForm`. Assim fica claro que não é editável, e ele continua visível com a tarefa apagada (formulário desabilitado). No `TarefaCard`, o link vai junto aos badges de projeto e tags. O card não é clicável (só o título abre o drawer), então o link não precisa de `stopPropagation`.

## Risks / Trade-offs

- **Repo renomeado ou transferido no GitHub** → `github_repo` e a URL ficam antigos. O GitHub redireciona a URL antiga, então o link continua funcionando, mas o anti-loop da #107 pode não reconhecer a issue pelo nome novo. Mitigação futura: guardar `issue.id` global (coluna nova, aditiva). Fica registrado para a #107 decidir.
- **Issue ligada a tarefa apagada nunca mais vira tarefa** → é intencional (D2). A #108 pode mostrar "já ligada a uma tarefa apagada" se surgir demanda.
- **`CHECK` com regex restringe nomes de repo** → GitHub aceita só `[A-Za-z0-9._-]` em owner e repo, então, depois de passar para minúsculas, o regex cobre todos os nomes válidos.
- **Campos novos no contrato** → mudança aditiva e anulável. Clientes antigos ignoram os campos.

## Migration Plan

1. `V30__tarefa_github_issue.sql`: `ADD COLUMN` dos três campos anuláveis, mais as constraints `UNIQUE` e `CHECK`. As tarefas existentes ficam com tudo `NULL`, então não há backfill e as constraints passam.
2. Deploy normal; não há ordem entre backend e clientes, porque o front e o Android tratam os campos ausentes como sem vínculo.
3. Rollback: migration reversa manual (`DROP CONSTRAINT` e `DROP COLUMN`). Como nada grava vínculo nesta fatia, nenhum dado se perde.

## Open Questions

- Guardar `github_issue_id` (id global) para resistir a renomear ou transferir o repo? Decisão adiada para a #107, sem impacto nesta fatia.
