# Proposal

## Why

No drawer de hábito, Tags e Objetivos (opcionais) aparecem antes do Título, e Duração, Dias e Horário ficam abaixo da dobra em 1280×720. O campo mais importante vem em 3º lugar e o primeiro hábito exige rolar. Issue #127 (H-07), sub-issue de #120.

## What Changes

- Nova ordem do formulário, igual em criar e editar: Título → Como medir → Duração (ou Unidade + Meta) → Dias → Horário e lembretes → Organização (Tags, Objetivos, Descrição).
- "Organização" vira uma seção recolhível: recolhida ao criar; ao editar, aberta se houver tag, objetivo ou descrição.
- Título recebe foco ao abrir o drawer em modo criar.
- Erro de campo dentro de Organização abre a seção e foca o campo.
- Sem mudança de contrato, validações ou API (opção 1 do comparativo `.ui-opcoes/habito-form-h07.html`).

## Capabilities

### New Capabilities
- `ui-habito-formulario-ordem`: ordem dos campos, seção Organização recolhível, foco inicial e ordem de tab do formulário web de hábito.

### Modified Capabilities

## Impact

- `frontend/frontend-web/src/habito/HabitoCampos.tsx`, `HabitoDrawer.tsx` e `styles/habitos.css`; testes `HabitoCampos*.test.tsx` e `HabitoDrawer*.test.tsx`.
- Sem backend, sem OpenAPI, sem proxy, sem mobile.
- Toca o mesmo arquivo da change `habito-validacao-por-campo` (H-06, 8/14 tasks): aplicar depois de concluí-la.
- Fora de escopo: atalhos de duração (H-08), microcopy (H-11), "Lembrar-me" além de manter o bloco atual de lembretes.
