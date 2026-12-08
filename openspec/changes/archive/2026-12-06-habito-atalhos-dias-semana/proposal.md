# Proposal

## Why

Marcar "todo dia" num hábito exige 7 cliques nos chips, e o formulário de criação começa sem nenhum dia. Issue #121 (H-01, sub-issue da #120): faltam atalhos para os conjuntos mais comuns.

## What Changes

- Acima dos chips de dias do formulário de hábito (criar e editar), três botões de atalho com `aria-pressed`: **Todos os dias** (Seg–Dom), **Dias úteis** (Seg–Sex) e **Fins de semana** (Sáb, Dom), cada um com o intervalo escrito embaixo, mais um botão **Limpar**.
- O atalho substitui o conjunto de dias (não soma) e fica ativo só quando o conjunto selecionado é exatamente o dele. Clicar num atalho já ativo não desmarca; para zerar, Limpar.
- Os chips continuam funcionando para ajuste fino.
- Em criação o formulário continua sem dias por padrão. A mensagem de erro de "nenhum dia" passa a mencionar os atalhos.
- Atalhos desabilitados em hábito excluído, sem alterar os dias.

Fora de escopo: erro ancorado ao grupo de dias (H-06), presets configuráveis, mudança na API ou no mobile.

## Capabilities

### New Capabilities
- `ui-habito-dias-semana`: seleção dos dias da semana no formulário de hábito web, com atalhos de conjunto e validação de pelo menos um dia.

### Modified Capabilities

## Impact

- Front web apenas: `habito/HabitoCampos.tsx`, `habito/validation/habitoForm.ts` (constantes dos conjuntos, texto do erro), `styles/habitos.css`, e testes correspondentes.
- Sem mudança de DTO, contrato OpenAPI nem proxy.
