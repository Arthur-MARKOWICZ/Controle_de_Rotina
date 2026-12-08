# Proposal

## Why

Issue #125 (H-05). Desmarcar e remarcar um dia reanexa o dia ao fim do array e o `JSON.stringify` do drawer passa a divergir do inicial, então o app pergunta "Descartar alterações?" sem nada ter mudado. O mesmo vale para `tagIds`/`objetivoIds` em outra ordem. Além do falso positivo, o usuário não vê se o formulário está alterado antes de tentar fechar.

## What Changes

- Dirty-check estável: dias comparados como conjunto, ids de tag/objetivo e antecedências de lembrete sem depender da ordem, em função pura `formularioAlterado()` em `habitoForm.ts`.
- Rodapé do drawer (opção 2 do comparativo `.ui-opcoes/habito-dirty-check.html`): indicador "● Alterações não salvas", **Salvar** só habilitado quando há mudança real (editar), e a confirmação de descarte passa a ser no próprio rodapé, no lugar do diálogo modal.
- Hábito excluído (somente leitura) nunca mostra indicador nem pede confirmação; fechar enquanto salva não abre a confirmação duas vezes.
- Decisão registrada, sem implementação: o mobile adotará "Salvar na barra + ponto + sheet" (opção 3) quando existir formulário de hábito no app; hoje `HabitosTela` só lista os hábitos do dia.

## Capabilities

### New Capabilities
- `ui-habito-descarte-alteracoes`: quando o formulário de hábito conta como alterado, como isso é sinalizado no rodapé e como o descarte é confirmado.

### Modified Capabilities

## Impact

- `frontend/frontend-web/src/habito/validation/habitoForm.ts` (+ teste), `HabitoDrawer.tsx` (+ teste), `styles/habitos.css`.
- Sem mudança de API, contrato OpenAPI, proxy ou mobile.
