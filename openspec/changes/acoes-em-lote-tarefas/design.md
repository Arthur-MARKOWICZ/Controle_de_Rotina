# Design

## Context

A lista web pagina e filtra em `GET /tarefas`. Ações unitárias já existem: `PATCH /tarefas/{id}`, `DELETE`, `POST .../restore` e `POST .../concluir-direto`. Tags hoje só são substituídas no PATCH. O Android lista só tarefas abertas. O MCP não exclui nem restaura tarefa unitária. Ver proposal.md.

## Goals / Non-Goals

**Goals:** um endpoint de lote reutilizado por web, Android e MCP; falha parcial com transação por item; seleção por ids ou pelo mesmo filtro da listagem.

**Non-Goals:** migração, plano Pro, visão Excluídas no Android, tools unitárias de exclusão no MCP.

## Decisions

- **`POST /tarefas/lote`**: um corpo com `acao`, `ids` XOR `filtro`, e os campos da ação (`prazo`/`semPrazo`, `projetoId`/`semProjeto`, `tagIds`). Teto 500, igual a `PUT /tarefas/ordem`. Alternativa descartada: N chamadas no cliente — não atravessa páginas e não devolve falha parcial estruturada.
- **Filtro no corpo**: o mesmo `TarefaFiltro` da listagem, sem paginação. Resolve os ids no servidor com o `usuarioId` autenticado.
- **Transação por item**: o serviço de lote não abre uma transação única. Cada item chama o caso de uso já existente (ou um helper pontual) em transação própria (`REQUIRES_NEW`). Falha vira `falhas[]` com o `title`/`detail` do ProblemDetail.
- **Tags incrementais**: `adicionarTags` faz união; `removerTags` faz diferença. Não reutilizar substituição total no lote.
- **Remover prazo**: o PATCH atual não limpa prazo (`null` = manter). O lote usa um método de entidade que zera o prazo; se o status era `ATRASADA`, volta a `PENDENTE`. Recorrência sem prazo falha o item.
- **Concluir**: reusa `concluirDireto`. Com bloco aberto no plano do dia, duração do bloco; senão, restante da estimativa — o equivalente em lote de concluir a tarefa, sem diálogo de duração por item.
- **Cascata**: na exclusão, processar pais antes das filhas; se a filha já foi excluída pela cascata, conta como aplicada. Na restauração, o mesmo critério se o pai já restaurou a filha. `idsExcluidos` inclui a cascata.
- **Prévia de exclusão**: `POST /tarefas/lote/previa-exclusao` conta o total distinto de tarefas ativas e descendentes ativos, sem alterar nada. Web e Android usam essa contagem no diálogo. A rota fica fora da allowlist MCP.
- **MCP**: incluir `POST /tarefas/lote` na allowlist do agente. Tools unitárias `delete_tarefa`/`restore_tarefa` continuam ausentes. A tool de lote aceita só prazo, projeto, tags e concluir. `EXCLUIR` e `RESTAURAR` em lote respondem 403 para token `origem=MCP`.
- **Web**: estado de seleção na página; `Ctrl+A`/`Cmd+A` seleciona a página (não conflita com N, G, Ctrl+K, ?); `Esc` limpa seleção se não houver `dialog[open]`. Barra fixa no padrão da capacidade, com padding no mobile.
- **Android**: modo de seleção na lista atual; sem restaurar em lote.

## Risks / Trade-offs

- [Lote de 500 conclusões é mais lento] → teto 500 e transação por item; o cliente mostra ocupado.
- [Filtro `bloqueada` carrega o conjunto] → mesmo caminho da listagem.
- [Allowlist MCP inclui o endpoint de lote] → o controller recusa `EXCLUIR` e `RESTAURAR` para o agente; tools unitárias de delete seguem bloqueadas.
- [Ctrl+A no browser] → `preventDefault` só na página de tarefas e fora de campo editável.

## Migration Plan

Sem migração. Rollback: remover o endpoint e a UI; dados já alterados permanecem como qualquer PATCH/DELETE unitário.
