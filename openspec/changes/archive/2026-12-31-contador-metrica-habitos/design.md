# Design

## Context

`HabitoMetricaItem` renderiza um `<li>` com o contador e só aparece via `HabitoDoDiaLista` na Home e no Calendário. `HabitoCard` também é um `<li>`, então o item da Home não pode ser aninhado no card. `HabitosPage` já chama `listarHabitosDoDia()` em paralelo, mas guarda só o conjunto de `cumprido` e trata falha em silêncio.

## Goals / Non-Goals

**Goals:** contador no card elegível de `/habitos`; selo de métrica; Editar no menu; falha do `do-dia` visível e recuperável; Home e Calendário intactos.

**Non-Goals:** backend, contrato, Android, MCP, timer, detalhe `/habitos/:id`, mudar o visual da Home.

## Decisions

- **Hook `useHabitoMetrica`.** A fila otimista, o valor exato e os efeitos de XP ficam no hook. `HabitoMetricaItem` continua sendo o `<li>` da Home e do Calendário, com o mesmo DOM, e só consome o hook.
- **Componente `HabitoMetricaControle`.** Usado só pelo card de `/habitos`, dentro de um `<div class="habito-card__metrica">`. É nesse componente que entram foco ao fechar o valor exato, Esc, foco de −1 para +1, `aria-live` e `aria-valuetext`. A Home não renderiza esse componente.
- **Selo no cabeçalho.** No card, o selo de estado fica na linha de meta; o controle não repete `habito-metrica__estado`.
- **Estado do dia na página.** `HabitosPage` guarda a data da carga, o mapa do `do-dia` e a falha. Depois do lançamento, `onAtualizado` aplica `MetricaDia` no estado local (valor, XP, streak, selo). Recargas em voo não sobrescrevem atualizações mais novas (`cargaSeq` + versão por hábito).
- **Falha do `do-dia`.** Aviso único com `InlineAlert` e "Tentar de novo". Cards `METRICA` ativos agendados hoje pelos `diasSemana` mostram o contador bloqueado "—/N", nunca 0. TEMPO segue sem selo e com as ações atuais.
- **Celebração.** O `<li class="habito-card habito-card--com-metrica">` recebe `position: relative` para os efeitos existentes.

## Risks / Trade-offs

- [Testes atuais da Home] → não alterar `HabitoMetricaItem*.test.tsx` nem `HabitoDoDiaLista*.test.tsx`.
- [Meta do cabeçalho vs meta do dia] → o contador usa a meta do `do-dia`; divergência do cabeçalho fica para outra issue.
- [Teste antigo de falha silenciosa do `do-dia` em `HabitosPage.test.tsx`] → a spec nova exige o aviso; esse teste da página precisa acompanhar o comportamento novo.
