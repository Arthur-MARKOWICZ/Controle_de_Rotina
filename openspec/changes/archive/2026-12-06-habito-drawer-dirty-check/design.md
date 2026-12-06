# Design

## Context

`HabitoDrawer.tsx` calcula `alterado` com três `JSON.stringify` e abre `useConfirmDialog` em `pedirFechar`. `alternarDia` em `HabitoCampos.tsx` reanexa o dia no fim; `lembretesMinutosAntes` já é mantido ordenado. O rodapé é passado ao `Drawer` via `footer`. O mobile (`HabitosTela`) só lista hábitos do dia, sem formulário; só `TarefaDetalheTela` tem `estado.alterado` + `Confirmar`. Comparativo visual: `.ui-opcoes/habito-dirty-check.html`.

## Goals / Non-Goals

**Goals:**
- Dirty-check correto e testável, sem depender da ordem.
- Estado "alterado" visível no rodapé e Salvar coerente com ele.

**Non-Goals:**
- Mobile (sem formulário de hábito hoje), rascunho automático, desfazer, mudança de API/contrato.

## Decisions

1. **`formularioAlterado(inicial, atual)` pura em `habitoForm.ts`**, recebendo `{values, tagIds, objetivoIds}`. Dias, tagIds, objetivoIds e lembretes comparados por conjunto (`mesmoConjuntoDias` já existe; ids por cópia ordenada). Demais campos por igualdade. Alternativa descartada: ordenar no `alternarDia` — não cobre tags/objetivos nem o estado inicial vindo do servidor.
2. **Estado `confirmandoSaida` (boolean) no drawer**, no lugar de `confirm()` e do `confirmandoRef`. `pedirFechar` ignora chamadas quando já confirmando ou `enviando`. Alternativa descartada: manter o modal — a opção escolhida (2) o substitui para o fechamento; `confirm` continua só para Excluir.
3. **Rodapé**: com `confirmandoSaida`, mostra "Descartar?" + Descartar + Continuar editando; senão o rodapé atual com o indicador à esquerda quando `alterado` e Salvar `disabled={!alterado}` só em modo editar. Criar mantém o botão sempre habilitado (a validação do submit já cobre). Estilo em `habitos.css`, tokens existentes (`--warning`), indicador com texto, não só cor.
4. **Foco e acessibilidade**: ao abrir a confirmação, foco em Continuar editando; o indicador usa `role="status"`.
5. **Mobile adiado**: ao existir formulário de hábito no app, usar "Salvar" na `TopAppBar` ativo só com mudança, ponto no título e bottom sheet com Salvar e sair / Descartar / Continuar editando, com o mesmo dirty-check por conjuntos. Fica como decisão para a change que criar esse formulário.

## Risks / Trade-offs

- Salvar desabilitado sem mudança altera um comportamento atual; mitigado por indicador e por manter Criar habilitado.
- O rodapé fica mais cheio em telas estreitas; o texto do indicador quebra linha acima dos botões em largura mobile.
- Campos novos no formulário precisam entrar em `formularioAlterado`; o teste de campos cobre isso.
