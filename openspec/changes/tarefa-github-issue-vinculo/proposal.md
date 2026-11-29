# Proposal

## Why

A integração com o GitHub (issue #58) precisa de um lugar para registrar que uma tarefa corresponde a uma issue. As próximas fatias dependem disso: criar a issue a partir da tarefa (#106) e transformar uma issue aberta em tarefa (#107). Esta fatia (issue #103) cria esse vínculo e a regra anti-loop que impede que a mesma issue gere duas tarefas.

## What Changes

- **Banco (migration V30)**: `tarefa` ganha três colunas anuláveis: `github_repo` (`owner/nome`, sempre em minúsculas), `github_issue_numero` e `github_issue_url`. Duas regras novas:
  - `UNIQUE (usuario_id, github_repo, github_issue_numero)`, valendo também para tarefas apagadas (soft delete). Uma tarefa apagada continua dona da issue.
  - `CHECK` que exige os três campos preenchidos ou os três nulos.
- **Entidade `Tarefa`**: um único método de domínio grava o vínculo e normaliza o repo. Nenhum endpoint usa esse método nesta fatia; ele existe para a #106 e a #107.
- **`TarefaResponse`**: devolve `githubRepo`, `githubIssueNumero` e `githubIssueUrl`, todos `@Nullable`, em todas as rotas que já devolvem tarefa.
- **Export LGPD (`GET /me/export`)**: `TarefaExport` passa a incluir os três campos.
- **Contrato**: regenerar `contract/openapi.json` e os `schema.d.ts` do web e do MCP; atualizar o modelo `Tarefa` do mobile.
- **Web**: o detalhe da tarefa (`TarefaDrawer`) e o card (`TarefaCard`) mostram o link "Issue #N" quando há vínculo. O link abre em nova aba (`target="_blank"`, `rel="noopener noreferrer"`) e só é exibido se a URL for `https://github.com/...`.
- **Android**: a `TarefaDetalheTela` mostra o mesmo link e abre no navegador, com a mesma checagem de URL.
- **Plano antigo**: `plans/negocio/projetos/github-link.md` (URL digitada à mão) é marcado como substituído pela #58.

Fora de escopo:
- Qualquer forma de **gravar** ou **remover** o vínculo pela API, inclusive PATCH com URL manual e desvincular.
- Criar issue (#106), webhook e sugestões (#107), repositório no Projeto (#105), GitHub App (#104), sincronizar status.
- Pull requests.

## Capabilities

### New Capabilities
- `tarefa-github`: vínculo entre uma tarefa e uma issue do GitHub na API. Cobre o formato dos campos, a unicidade por usuário, incluindo tarefas apagadas (base do anti-loop), a coerência dos três campos, a exposição na resposta da tarefa e no export LGPD.
- `ui-tarefa-github`: exibição do vínculo com a issue no web e no Android, com link externo seguro.

### Modified Capabilities
<!-- Nenhuma. O export LGPD (`conta-titular`) ainda não está em openspec/specs (a change dele não foi arquivada). Por isso o requisito do export entra em `tarefa-github`. -->

## Impact

- **Backend**:
  - Nova migration `V30__tarefa_github_issue.sql`.
  - `tarefa/entity/Tarefa`, `tarefa/dto/TarefaResponse`.
  - `usuario/dto/ExportResponse.TarefaExport`, `usuario/service/ExportService`.
  - Sem endpoint novo, sem prefixo novo e sem mudança de proxy.
- **Contrato**: o `TarefaResponse` e o export ganham campos anuláveis. É uma mudança aditiva e não quebra clientes.
- **Web**:
  - `TarefaDrawer`, `TarefaCard`.
  - Um componente pequeno de link e um utilitário que valida a URL.
- **Mobile**:
  - `api/Modelos.kt` (`Tarefa`), `ui/TarefaDetalheTela.kt`.
  - Uma função pura de domínio que valida a URL.
- **MCP**: só a regeneração dos tipos.
- **Riscos**:
  - Repo renomeado ou transferido no GitHub deixa `github_repo` e a URL desatualizados. Aceito nesta fatia (ver design).
  - Uma issue ligada a uma tarefa apagada nunca mais gera tarefa nova. É intencional (anti-loop).
