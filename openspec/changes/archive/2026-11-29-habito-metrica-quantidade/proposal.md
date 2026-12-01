# Proposal

## Why

Hoje todo hábito é medido em tempo: tem `duracaoMinutos`, vira um bloco com timer e o XP sai de `minutos × peso`. Hábitos como "ler 20 páginas" ou "fazer 10 flexões" não cabem nisso: o usuário só consegue registrá-los como minutos inventados (issue #110). No celular falta também um jeito rápido de ir marcando o progresso ao longo do dia, sem timer nem diálogo.

## What Changes

- **Hábito ganha `tipo`**: `TEMPO` (comportamento atual, inalterado) ou `METRICA`. O tipo é escolhido na criação e não muda depois.
- **Hábito `METRICA`** tem `unidade` (texto curto, ex.: "páginas") e `metaDiaria` (inteiro ≥ 1) e **não tem duração**: não vira `BlocoPlano`, não tem timer/`iniciar`/`concluir-direto`, não entra no planner, na capacidade nem em `minutosAlocados` do calendário. Aparece no dia (lista do dia/calendário de hábitos) como contador.
- **Marcador rápido**: novo `POST /habitos/{id}/metrica/lancamentos` com `delta` (inteiro, positivo ou negativo) soma ao valor do dia em BRT. O valor do dia nunca fica abaixo de 0 e pode passar da meta (25/20). Também é possível definir o valor absoluto do dia.
- **Estado do dia derivado do valor**: `VAZIO` (0), `PARCIAL` (0 < valor < meta, com marcador visual de "não fez tudo"), `COMPLETO` (valor ≥ meta; `superou` quando valor > meta).
- **XP proporcional e ao vivo**: `XP = round(XP_CHEIO × min(valor, meta) / meta)`, com mínimo de 1 quando valor > 0 e teto em `XP_CHEIO` (10). Existe **um** evento de XP por (hábito, dia), recalculado a cada lançamento, com desfazer (o `xp_total` e o nível acompanham o delta, inclusive para baixo).
- **Sequência**: o dia conta quando valor > 0 (qualquer progresso). Desfazer até 0 remove o cumprimento do dia e a sequência é recalculada.
- **Histórico**: `GET /habitos/{id}/metrica/historico` lista por dia valor, meta do dia (cópia da meta vigente no dia), estado e XP.
- **UI (web e Android)**: criação de hábito com escolha de tipo; card do hábito de métrica com `12/20 págs`, botões +1/+5 e −1, marcador âmbar no parcial e verde no completo; histórico no detalhe.
- **Contrato/export**: campos novos em `contract/openapi.json`, tipos gerados (web, MCP), modelos Kotlin e export LGPD.

Fora do escopo: animações de conclusão (issue #111, que se apoiará no XP ao vivo daqui); métrica em **tarefa**; mais de uma métrica por hábito; lançar em dias passados; mudar a unidade/tipo depois de criado; ranking ou metas semanais.

**BREAKING (interno)**: `TipoXpEvento` e o `CHECK` de `xp_evento.tipo` ganham `HABITO_METRICA_DIA`; o evento passa a ser atualizável e removível (hoje é só inserção). Respostas de hábito ganham `tipo` e `duracaoMinutos` passa a ser nulável para `METRICA`.

## Capabilities

### New Capabilities
- `habito-metrica`: hábito por quantidade (tipo, unidade, meta, lançamentos do dia, estado parcial/completo, XP proporcional recalculado, sequência por valor > 0 e histórico por dia).
- `ui-habito-metrica`: criação do hábito por métrica, card do dia com marcador rápido (+/−), marcador visual de parcial/completo/superou e histórico no detalhe (web e Android).

### Modified Capabilities
<!-- Nenhuma capability existente muda de requisito: `habito-historico` e `ui-habito-sessao` continuam valendo para hábitos TEMPO. -->

## Impact

- **Backend**: migrações (`habito.tipo`, `unidade`, `meta_diaria`, `duracao_minutos` nulável + CHECKs, tabela `habito_metrica_dia` com UNIQUE (habito_id, data), ampliação do CHECK de `xp_evento.tipo`); `Habito`, `CriarHabitoRequest`/`AtualizarHabitoRequest`/`HabitoResponse`/`HabitoDoDiaResponse`; novo serviço de métrica; `XpEvento` (ajuste/remoção) e `XpConcessaoService` (delta em `xp_total`/nível sob `findByIdForUpdate`); `HabitoStreakService` (recálculo por registros de métrica); `HabitoDoDiaService`; guardas em `iniciar`/`concluir-direto`/planner para hábito `METRICA`; `ExportService`/`ExportResponse`.
- **API**: novos endpoints sob `/habitos` (prefixo existente, **sem mudança de proxy**); regenerar `contract/openapi.json`, `schema.d.ts` do front e do MCP.
- **Frontend web**: `habitoApi.ts`, formulário de hábito, `HabitoDoDiaLista`, drawer com histórico.
- **Mobile Android**: `RotinaApi.kt`, modelos, tela de hábitos do dia (marcador rápido).
- **Testes**: regra "1 + 3 + 3" por unidade; elevar a catraca de cobertura ao fechar.
