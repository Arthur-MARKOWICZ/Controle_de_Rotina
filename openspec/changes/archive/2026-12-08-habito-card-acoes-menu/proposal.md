# Proposal

## Why

O card da lista `/habitos` mostra até 5 botões lado a lado (Iniciar, Concluir, Editar, Pausar, Excluir). A 360 px o bloco de ações não encolhe e espreme o título, Excluir tem o mesmo peso de Editar e a lista não diz se o hábito de hoje já foi cumprido. Issue #132 (H-12), sub-issue de #120. A dependência H-10 (#130) já deixa Pausar/Reativar/Excluir no drawer.

## What Changes

- Ações do card reduzidas a: Iniciar + ✓ (Concluir, só ícone) ou Finalizar + ⏸ (Pausar sessão, só ícone), mais um menu "⋯" (`Mais ações de <título>`).
- Menu "⋯": Editar/Ver, Pausar ou Reativar, Excluir (perigo) ou Restaurar. Pausar fica desabilitado com a dica "Indisponível com sessão ativa" quando a sessão ativa é do hábito.
- Selo "✓ Feito hoje" à esquerda da linha de meta, em verde, com borda esquerda verde de 3 px no card. Hábito feito hoje mostra só Editar (sem Iniciar/✓) e o menu.
- O dado vem de `listarHabitosDoDia()` juntado por id em `HabitosPage`; sem mudança de contrato, backend ou mobile. Falha nessa consulta: card normal, sem selo e sem erro bloqueante.
- Sem mudança no arrastar para reordenar nem no proxy.
- Opção 2 do comparativo `.ui-opcoes/h12-card-habito-acoes.html`.

## Capabilities

### New Capabilities
- `ui-habito-card-acoes`: ações principais, menu "⋯" e selo "Feito hoje" no card de hábito da lista web.

### Modified Capabilities
- `ui-habito-sessao`: Concluir e Pausar sessão no card passam a ser botões só com ícone (nome acessível mantido).

## Impact

- `frontend/frontend-web/src/habito/HabitoCard.tsx`, `habito/pages/HabitosPage.tsx`, `styles/habitos.css`; reaproveita `feedback/Popover` e `.menu-acoes`.
- Testes `HabitoCard.test.tsx`, `HabitoCard.conclusao.test.tsx`, `HabitosPage.test.tsx` mudam: Pausar/Excluir/Reativar/Restaurar passam a ficar no menu.
- Fora de escopo: drawer, arrasto, backend, `HabitoDoDiaLista` (Home).
