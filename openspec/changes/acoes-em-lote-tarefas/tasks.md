## 1. Backend e contrato

- [x] 1.1 DTOs, enum de ação, exceção de lote inválido e `POST /tarefas/lote`
- [x] 1.2 Serviço de lote: resolver ids ou filtro, transação por item, falha parcial, ownership
- [x] 1.3 Ações: prazo/sem prazo, projeto/sem projeto, adicionar/remover tags, concluir-direto, excluir/restaurar com cascata
- [x] 1.4 Allowlist MCP para `POST /tarefas/lote`; ITs 1+3+3 e testes de filtro JWT
- [x] 1.5 Regenerar `contract/openapi.json` e `schema.d.ts` (web e MCP)
- [x] 1.6 `POST /tarefas/lote/previa-exclusao` com contagem de cascata, isolamento e 403 para MCP

## 2. Web

- [x] 2.1 Cliente `acoesTarefasLote` e testes da matriz de API
- [x] 2.2 Seleção na `TarefasPage` (página, filtro, Shift+clique, subtarefas) e barra de ações
- [x] 2.3 Diálogos de prazo/projeto/tags, confirmação de exclusão com contagem, toast Desfazer, falha parcial
- [x] 2.4 Teclado (Espaço, Esc, Ctrl+A), `AtalhosAjudaDialog`, CSS mobile; testes 1+3+3

## 3. Android

- [x] 3.1 Modelos e `RotinaApi.acoesTarefasLote`; fake e testes de contrato
- [x] 3.2 Seleção e ações em `TarefasViewModel`/`TarefasTela`; testes 1+3+3

## 4. MCP

- [x] 4.1 Cliente, tool `acoes_lote_tarefas`, `MCP_TOOL_NAMES`, README; testes 1+3+3 e typecheck

## 5. Fechamento

- [x] 5.1 Suítes backend, web, mobile e MCP com gates de cobertura; `openspec validate --strict`
- [x] 5.2 Conferir no navegador seleção, Shift+clique, atalho, barra, exclusão com contagem e mobile
