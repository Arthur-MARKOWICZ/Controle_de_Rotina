# Proposal

## Why

Issue #128 (H-08 da #120). A duração do hábito é um `input type="number"` com `min=15 step=15`: pouco amigável, e a regra "múltiplo de 15" só aparece no hint e no erro após "Salvar" (digitar 20 passa até o submit). Os atalhos de dias já mostraram que um toque para o caso comum funciona melhor.

## What Changes

- **Web (opção 1 do comparativo `.ui-opcoes/h08-duracao-atalhos.html`)**: no hábito "Por tempo", a duração vira um grupo de chips 15 · 30 · 45 · 60 · 90 mais o chip "Outro", que revela um campo numérico em minutos. O total legível ("1h 30min") aparece ao lado.
- Valor atual fora da lista (ex.: 75 ao editar) abre "Outro" já com o número.
- Teclado: chips por Tab, acionados por Enter/Espaço.
- Hábito "Por quantidade" não mostra duração; a meta continua um campo livre.
- Regra e mensagens de validação não mudam (≥ 15, múltiplo de 15; vazio → "Informe a duração em minutos.").
- Sem mudança de API, DTO, proxy ou mobile.

## Capabilities

### New Capabilities
- `ui-habito-duracao`: como o formulário web de hábito por tempo escolhe e mostra a duração.

### Modified Capabilities
<!-- nenhuma -->

## Impact

- Web: `frontend/frontend-web/src/habito/HabitoCampos.tsx` (+ testes) e `styles/habitos.css`. `habitoForm.ts` não muda.
- Conflito de arquivos: a change `habito-validacao-por-campo` (#126) também altera `HabitoCampos.tsx` (tarefa 1.4 aberta); abrir o PR depois dela. O `id="habito-duracao"`, `aria-invalid` e `aria-describedby="habito-duracao-erro"` passam a ficar no campo "Outro" (ou no grupo de chips quando "Outro" está fechado).
