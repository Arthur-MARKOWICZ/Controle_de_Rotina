# Proposal

## Why

Achar uma tarefa, projeto ou hábito exige navegar até a tela certa, e criar, gerar o plano ou iniciar o timer exige saber onde cada botão está (issue #229).

## What Changes

- Paleta de comandos no app autenticado, aberta por **Ctrl+K** / **Cmd+K** e por um botão "Buscar" na barra superior.
- Busca única por título em tarefas em aberto, projetos ativos e hábitos não excluídos; escolher um resultado abre o item.
- Ações: nova tarefa, novo projeto, novo hábito, gerar plano de hoje, iniciar timer (tarefa ou hábito) e ir para as telas.
- Operável só com teclado; resultados e quantidade anunciados por leitor de tela.
- "Ctrl+K" passa a constar na ajuda de atalhos (`?`).

Fora do escopo: busca em descrição, tags, objetivos, tarefas finalizadas/canceladas e projetos arquivados; endpoint de busca no backend; app mobile.

## Capabilities

### New Capabilities
- `ui-paleta-comandos`: paleta de comandos e busca global da aplicação web.

### Modified Capabilities

Nenhuma.

## Impact

- Só `frontend/frontend-web`: novo componente em `src/layout/`, ajustes em `useAtalhosTeclado`, `AppShell`, `atalhos.ts`, `HomePage`, CSS e a regra de "bloco já aberto" extraída de `TarefaCard`.
- Sem mudança de API, contrato OpenAPI, proxy, banco ou dependências.
