# Design

## Context

Os chips ficam em `HabitoCampos.tsx` dentro de um `fieldset` que já recebe `disabled`. `habitoForm.ts` tem `DIAS_SEMANA_ORDEM` e `validarHabitoForm`; o erro de dias vira a mensagem única do `HabitoDrawer`. Layout escolhido na exploração: três cartões com intervalo escrito + Limpar.

## Goals / Non-Goals

**Goals:** atalhos por substituição, estado ativo derivado, mesmo comportamento em criar/editar.

**Non-Goals:** âncora do erro no grupo (H-06), presets por usuário, mobile.

## Decisions

- **Estado derivado, sem estado novo:** "ativo" = comparar `values.diasSemana` com o conjunto (ignorando ordem). Assim chips e atalhos nunca divergem. Alternativa (guardar o atalho escolhido) foi descartada por dessincronizar.
- **Conjuntos como constantes em `habitoForm.ts`** ao lado de `DIAS_SEMANA_ORDEM`, para testar sem renderizar.
- **Atalhos dentro do `fieldset disabled`:** hábito excluído os bloqueia sem código extra.
- **Texto do erro:** "Selecione pelo menos um dia da semana. Use os atalhos ou os dias." O prefixo original é mantido para os testes existentes.
- **Atalho ativo não desmarca** (toggle só no `aria-pressed` visual): evita ambiguidade com Limpar, como pede a issue.

## Risks / Trade-offs

- [Cartões ocupam mais altura que links] → linha com quebra no mobile; alvo mínimo 44px.
- [`aria-pressed` num botão que não desliga ao clicar] → rótulo claro e Limpar separado.
