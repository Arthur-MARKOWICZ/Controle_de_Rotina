# Proposal

## Why

Reorganizar várias tarefas depois de uma semana ruim ainda é feito uma a uma (issue #239). A lista de tarefas não tem seleção múltipla nem ações em lote.

## What Changes

- Endpoint `POST /tarefas/lote` aplica uma ação a várias tarefas do usuário autenticado, por lista de `ids` ou pelo mesmo filtro da listagem (todas as páginas).
- Ações: alterar prazo (ou remover), alterar projeto (ou remover), adicionar tags, remover tags, concluir (mesma regra de `concluir-direto`, com XP), excluir (soft delete) e restaurar.
- Falha parcial: tarefas válidas são aplicadas; as inválidas voltam em `falhas` com `id`, `titulo` e `motivo`. Cada item corre em transação própria.
- Exclusão em lote devolve os IDs efetivamente excluídos (incluindo cascata de subtarefas) para o Desfazer.
- Web: seleção múltipla (página, Shift+clique, selecionar todas do filtro), barra de ações, confirmação de exclusão com contagem, toast Desfazer, teclado e acessibilidade.
- Android: seleção múltipla e as mesmas ações na lista de tarefas abertas. Restaurar em lote fica de fora porque o app não tem a visão Excluídas.
- MCP: ferramenta de lote no endpoint novo, com `ids` ou filtro.
- Contrato OpenAPI e tipos gerados (web e MCP).

Fora do escopo: trava de plano Pro, migração Flyway, visão Excluídas no Android, exclusão/restauração unitária no MCP (`delete_tarefa` / `restore_tarefa` continuam ausentes), alteração das ações unitárias já existentes.

## Capabilities

### New Capabilities
- `tarefa-acoes-lote`: endpoint de lote, seleção por ids ou filtro, falha parcial, ownership e cascata de exclusão/restauração.
- `ui-tarefa-acoes-lote`: seleção múltipla, barra de ações, confirmação, Desfazer, teclado e layout mobile na lista web.
- `mobile-tarefa-acoes-lote`: seleção múltipla e ações em lote na lista Android.
- `mcp-tarefa-acoes-lote`: ferramenta MCP de ações em lote em tarefas.

### Modified Capabilities
- `mcp-ferramentas-rotina`: a superfície de tools passa a incluir a ferramenta de lote; exclusão/restauração unitárias continuam fora.

## Impact

- Backend: pacote `tarefa` (controller, serviço de lote, DTOs), allowlist do agente MCP para `POST /tarefas/lote`.
- Web, Android e MCP consomem o endpoint novo sob o prefixo `/tarefas` já existente no proxy.
- `contract/openapi.json` e `schema.d.ts` (web e MCP). Sem dependência nova e sem migração.
