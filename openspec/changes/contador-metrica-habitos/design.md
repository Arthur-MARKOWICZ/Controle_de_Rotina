# Design

## Context

`HabitoMetricaItem` renderiza um `<li>` com o contador e só aparece via `HabitoDoDiaLista` na Home e no Calendário. `HabitoCard` também é um `<li>`, então o item da Home não pode ser aninhado no card. `HabitosPage` já chama `listarHabitosDoDia()` em paralelo, mas guarda só o conjunto de `cumprido` e trata falha em silêncio.

## Goals / Non-Goals

**Goals:** contador no card elegível de `/habitos`; selo de métrica; Editar no menu; falha do `do-dia` visível e recuperável; Home e Calendário intactos.

**Non-Goals:** backend, contrato, Android, MCP, timer, detalhe `/habitos/:id`, mudar o visual da Home.

## Decisions

- **`HabitoMetricaControle` compartilhado.** A fila otimista, o valor exato, a barra e os botões saem de `HabitoMetricaItem`. O item da Home continua sendo o `<li>` atual e só delega o miolo. O card renderiza o controle dentro de um `<div class="habito-card__metrica">`.
- **Variante `lista`.** Foco ao fechar o valor exato, Esc, foco de −1 para +1, `aria-live` e `aria-valuetext` entram só com `variante="lista"`. A Home permanece com o comportamento atual.
- **Selo no cabeçalho.** No card, o selo de estado fica na linha de meta; o controle não repete `habito-metrica__estado`.
- **Estado do dia na página.** `HabitosPage` guarda a data da carga, o mapa do `do-dia` e a falha. Depois do lançamento, `onAtualizado` aplica `MetricaDia` no estado local (valor, XP, streak, selo). Recargas em voo não sobrescrevem atualizações mais novas (`cargaSeq` + versão por hábito).
- **Falha do `do-dia`.** Aviso único com `InlineAlert` e "Tentar de novo". Cards `METRICA` ativos agendados hoje pelos `diasSemana` mostram o contador bloqueado "—/N", nunca 0. TEMPO segue sem selo e com as ações atuais.
- **Celebração.** O `<li class="habito-card habito-card--com-metrica">` recebe `position: relative` para os efeitos existentes.

## Risks / Trade-offs

- [Testes atuais da Home] → não alterar `HabitoMetricaItem*.test.tsx` nem `HabitoDoDiaLista*.test.tsx`.
- [Meta do cabeçalho vs meta do dia] → o contador usa a meta do `do-dia`; divergência do cabeçalho fica para outra issue.
- [Teste antigo de falha silenciosa do `do-dia` em `HabitosPage.test.tsx`] → a spec nova exige o aviso; esse teste da página precisa acompanhar o comportamento novo.
