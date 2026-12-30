# Tasks

## 1. Extração

- [x] 1.1 Extrair `HabitoMetricaControle` e manter `HabitoMetricaItem` com o mesmo DOM da Home; verificar com os testes atuais de `HabitoMetricaItem*` e `HabitoDoDiaLista*` sem alterá-los.

## 2. Lista /habitos

- [x] 2.1 `HabitosPage` carrega `/habitos/do-dia` com a data BRT, guarda o mapa do dia e trata falha com aviso + "Tentar de novo".
- [x] 2.2 `HabitoCard` mostra o contador nos elegíveis, selo de métrica, Editar no menu, texto "Não agendado para hoje" e contador bloqueado na falha.
- [x] 2.3 CSS das classes novas em `habitos.css`, sem tokens novos.

## 3. Testes e gates

- [x] 3.1 Testes novos cobrindo elegíveis/inelegíveis, −1/+1/+5, valor exato, reversão, selo/streak, falha do `do-dia`, ausência de `<li>` aninhado, Editar no menu e os 21 critérios de aceite.
- [x] 3.2 `npm run lint`, `npm run test:coverage` (≥ 93% linhas / 89% branches), `npm run build` e `npm run gerar:contrato` sem diff.
- [x] 3.3 Conferência visual em 320 px, 360 px e desktop, inclusive falha do `do-dia`.
