# Design

## Context

`HabitoCard` renderiza até 5 botões em `.habito-card__acoes` (`flex-shrink:0`), enquanto `.habito-card__principal` tem `flex:1`: em 360 px o título é quem encolhe. `TarefaCard` já usa `Popover` (Esc fecha e devolve o foco, `fecharAoEscolher`) com `.menu-acoes`. `cumprido` só existe em `HabitoDoDia` (`/habitos/do-dia`); `HabitosPage` usa `listarHabitos`, paginado e filtrado por tags.

## Goals / Non-Goals

**Goals:** card em uma linha de ações a 360 px; Concluir e Iniciar a 1 clique; selo "Feito hoje" sem mudar contrato.

**Non-Goals:** drawer (H-10), arrasto, backend, Home (`HabitoDoDiaLista`), desfazer conclusão.

## Decisions

- **Menu com `Popover` + `.menu-acoes`**, igual ao `TarefaCard`. Alternativa (menu novo) descartada: duplica foco/Esc já testados.
- **✓ e ⏸ só com ícone** (`btn--icon`), com `aria-label` e `title` iguais aos atuais ("Concluir Ler", "Pausar sessão de Ler"), para os testes por nome continuarem valendo.
- **Selo por junção no front:** `HabitosPage` chama `listarHabitosDoDia()` (data de hoje) junto da lista e passa `feitoHoje` ao card por id. Alternativa: campo novo em `HabitoResponse` (backend, `openapi.json`, mobile) — descartada por custo e por o dado do dia ser por data. Falha na consulta é engolida (sem selo), pois é informação auxiliar.
- **Recarga do selo:** refaz a consulta quando a lista recarrega e após concluir pelo card (`refrescarDoDia` já é chamado), para o selo aparecer sem F5.
- **Feito => só Editar:** `podeSessaoHabito` continua igual; o card esconde Iniciar/✓ quando `feitoHoje`.
- **Pausar desabilitado em sessão:** hoje o botão some quando `emAndamento`; no menu vira item `disabled` com dica, pelo critério da issue.

## Risks / Trade-offs

- [Concluir de novo no mesmo dia fica indisponível pelo card] → aceito; o drawer/histórico e a Home continuam.
- [Uma requisição a mais por carga] → leve, em paralelo com a lista.
- [Conflito de arquivos com `habito-drawer-estado` e `habito-validacao-por-campo`] → este change não toca o drawer; só `HabitoCard`, `HabitosPage` e CSS.
- [Mock de `useSessaoAtiva`/`listarHabitosDoDia` em testes existentes] → ajustar `HabitosPage.test.tsx`.
