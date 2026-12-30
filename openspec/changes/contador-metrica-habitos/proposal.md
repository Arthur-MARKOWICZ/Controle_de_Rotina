# Proposal

## Why

Na lista `/habitos`, o card de um hábito por quantidade mostra só Editar e o menu "⋯". Não há como registrar o progresso do dia nessa tela; o contador já existe na Home e no Calendário. Issue #274.

## What Changes

- Extrair `HabitoMetricaControle` a partir de `HabitoMetricaItem`, mantendo o DOM e o comportamento da Home e do Calendário.
- No card elegível de `/habitos`, mostrar o contador (−1, +1, +5 e valor exato) numa linha própria de largura total.
- Selo próprio da métrica no cabeçalho ("Parcial" / "Meta batida" / "Superou +N") no lugar de "✓ Feito hoje".
- "Editar" vai para o menu "⋯" nos cards de métrica elegíveis.
- Se `/habitos/do-dia` falhar: aviso único no topo com "Tentar de novo" e contador bloqueado "—/N".
- Pausados, excluídos e fora do dia ficam sem contador.
- Foco, Esc e `aria-live` novos valem só no contexto de `/habitos`.

## Capabilities

### New Capabilities

### Modified Capabilities

- `ui-habito-card-acoes`: ações, selo e falha do `do-dia` no card de `/habitos`.
- `ui-habito-metrica`: contador de quantidade na lista `/habitos`.

## Impact

- Somente `frontend/frontend-web/` (lista `/habitos`, card, estilos e testes).
- Sem backend, Flyway, OpenAPI, Android, MCP, timer ou `/habitos/:id`.
- Home e Calendário não mudam de visual nem de comportamento.
