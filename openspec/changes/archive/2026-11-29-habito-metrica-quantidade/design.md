# Design

## Context

Hoje todo hábito vira `BlocoPlano` com `duracao_minutos` (`NOT NULL`, `CHECK >= 1`) e uma `Execucao` 1:1; planner, capacidade, calendário, histórico e XP (`minutos × peso`) leem essa duração. `habito.duracao_minutos` também é `NOT NULL` (15..., múltiplo de 15). O XP é `xp_evento` imutável, só inserção, `UNIQUE (tipo, origem_id)`, `CHECK (quantidade > 0)` e `CHECK (tipo IN ('BLOCO_CONCLUIDO','TAREFA_FINALIZADA'))`; `usuario.xp_total` e `nivel` são colunas atualizadas sob `UsuarioRepository.findByIdForUpdate`, e o nível é derivado de `xp_total` por `XpMotor.progresso`. A sequência (`HabitoStreakService`) é incremental (`+1` se o dia agendado anterior foi cumprido) com quebra preguiçosa na leitura; ambas leem `Execucao CONCLUIDO`. Motivação e escopo: ver `proposal.md`; requisitos: ver `specs/`.

## Goals / Non-Goals

**Goals:**
- Hábito `METRICA` totalmente fora do caminho bloco/execução/planner, sem tocar a lógica de tempo existente.
- XP e sequência corretos sob toques rápidos, repetidos e de desfazer.
- Mesmo contrato para web e Android.

**Non-Goals:**
- Reaproveitar `Execucao` para métrica, ou unificar os dois tipos num só modelo de cumprimento.
- Lançar em dias passados, múltiplas métricas por hábito, conversão métrica↔tempo.
- Animações (issue #111): só garantimos que cada lançamento devolve XP do dia e `xp` anterior para ela se apoiar.

## Decisions

### D1. Um só `habito`, com `tipo` e colunas opcionais
`habito` ganha `tipo` (`TEMPO` padrão), `unidade`, `meta_diaria`, e `duracao_minutos` vira nulável. CHECKs de tabela fecham a combinação: `TEMPO` ⇒ `duracao_minutos` NOT NULL, `unidade`/`meta_diaria` NULL; `METRICA` ⇒ o inverso, com `meta_diaria BETWEEN 1 AND 100000` e `char_length(unidade) BETWEEN 1 AND 30`. A validação na API devolve 400 com os `title` da spec antes de chegar ao banco.
*Alternativa:* tabela/entidade `HabitoMetrica` separada. Rejeitada: duplicaria listagem, ordem, pausa, tags, objetivos, soft-delete e export, que já funcionam por `habito`.

### D2. Registro diário próprio, sem `Execucao`
Nova tabela `habito_metrica_dia (id, usuario_id, habito_id, data, valor, meta_dia, xp, created_at, updated_at)` com `UNIQUE (habito_id, data)` e `CHECK (valor >= 0)`. `meta_dia` é copiada da meta vigente na criação da linha (preserva histórico quando a meta muda). `xp` guarda o XP vigente do dia para o delta ser calculado sem reler o evento.
*Alternativa:* `Execucao` com bloco de duração fictícia. Rejeitada: contamina capacidade, histórico de minutos e XP por minuto com dado inventado.

### D3. Lançamento é uma transação serializada pelo usuário
`POST .../lancamentos` e `PUT .../dia` rodam em `@Transactional` assim: (1) `findByIdForUpdate(usuarioId)` (o mesmo lock do XP atual, o que serializa todos os toques do usuário); (2) busca/cria a linha do dia; (3) aplica `delta` com piso 0 (ou define o valor); (4) recalcula `xp`, sequência e estado; (5) ajusta evento e `xp_total`. Dois toques simultâneos ficam em fila no lock e cada um vê o valor já somado, sem delta duplicado. Um lançamento único é pequeno e a contenção é só do próprio usuário.
*Alternativa:* `UPDATE ... SET valor = valor + :delta` atômico sem lock de usuário. Rejeitada: o XP e o `xp_total` ainda precisariam de lock, então não simplifica.

### D4. XP vivo como `xp_evento` atualizável
`TipoXpEvento.HABITO_METRICA_DIA`, `origem_id` = id do `habito_metrica_dia` (o `UNIQUE (tipo, origem_id)` já garante 1 por dia). Migração amplia o `CHECK` de `tipo`. `XpEvento` ganha `atualizarQuantidade(...)`; evento é **removido** quando o valor volta a 0 (por causa do `CHECK quantidade > 0`). Fórmula pura em `XpMotor.xpMetricaDia(valor, meta)` = `valor == 0 ? 0 : max(1, round(10 × min(valor, meta) / meta))`, com `XP_CHEIO` = 10 como constante. `xp_total` recebe o delta (positivo ou negativo, piso 0) e `nivel` é sempre recalculado por `XpMotor.progresso(xp_total)`, então **o nível pode descer** ao desfazer.
*Alternativa:* um evento por toque (log append-only). Rejeitada: o desfazer exigiria eventos negativos, o `CHECK > 0` cai e o histórico de XP fica ruidoso.

### D5. Sequência recalculada, não incremental
Para `METRICA`, depois de cada mudança, `HabitoStreakService` recalcula `streakAtual` caminhando de trás para frente pelos dias agendados a partir do dia lançado (hoje) enquanto houver `habito_metrica_dia.valor > 0`, e atualiza `melhorStreak = max(melhorStreak, streakAtual)` (recorde nunca desce). A quebra preguiçosa para `METRICA` consulta `habito_metrica_dia` em vez de `Execucao`. Um método novo, o fluxo de tempo fica intocado.
*Alternativa:* manter o incremento e reverter com `-1` no desfazer. Rejeitada: frágil com lançamentos fora de ordem e edição de valor absoluto.

### D6. Estado derivado, não persistido
`VAZIO/PARCIAL/COMPLETO/superou` é calculado de `valor` e `meta_dia` em `HabitoMetricaDiaCalculo` (função pura). Nada de coluna de estado para não divergir.

### D7. Isolamento do planner e da execução
Guardas explícitas: o planner (`PlannerGeracaoService`/`MotorAlocacao`) e `HabitoSlotAvulsoService` filtram `tipo = TEMPO`; `iniciar`/`concluir-direto` respondem 409 para `METRICA`. `duracaoMinutos` nulável percorre DTOs, export e Kotlin como `@Nullable`. `HabitoDoDiaResponse` ganha `tipo`, `unidade`, `metaDiaria`, `valor`, `estado`, `superou`, `xpDoDia`, nulos quando `TEMPO`.

Valor do dia tem teto de 10.000.000 (evita estouro de inteiro) e criar `TEMPO` sem duração passa a responder 400 "Campos incompatíveis com o tipo do hábito" no lugar do "Dados inválidos" do bean validation: mudança visível ao cliente, aceita por unificar as mensagens de combinação por tipo.

### D8. Endpoints sob `/habitos`
`POST /habitos/{id}/metrica/lancamentos`, `PUT /habitos/{id}/metrica/dia`, `GET /habitos/{id}/metrica/historico`. Prefixo `/habitos` já existe no proxy (`vite.config.ts`, `nginx.conf`, `API_PROXY.md`): **nenhuma mudança de proxy**. Regenerar `contract/openapi.json` e os `schema.d.ts` (web e MCP); campos de resposta que podem ser nulos recebem `@Nullable`.

### D9. UI otimista com reconciliação
O card aplica o toque localmente, serializa as chamadas por hábito (fila) e, ao fim de cada resposta, adota o valor do servidor; em falha reverte para o último valor confirmado e mostra erro. O Android usa a mesma lógica no ViewModel.

## Risks / Trade-offs

- [Nível desce ao desfazer] → comportamento aceito e descrito na spec; o usuário só vê descer o que ele mesmo desfez no próprio dia.
- [Farm de XP por abre-e-fecha] → o XP é função do valor do dia com teto de 10 por hábito/dia; desfazer devolve o XP, então não há ganho líquido.
- [Lock por usuário em toda mutação] → mesma contenção do XP atual; carga de um usuário só.
- [`duracao_minutos` nulável quebra suposições] → guardas em serviços e `@Nullable` no contrato; testes ≥ 7 por unidade tocada, e o contrato (`ContratoOpenApiIT`) falha se um DTO ficar inconsistente.
- [Streak de métrica diverge do de tempo] → só o dia com valor > 0 conta, regra explícita na spec; a lógica de tempo não muda.
- [Mudar a meta no meio do dia] → a linha do dia guarda `meta_dia` do primeiro lançamento; a mudança vale a partir do dia seguinte.

## Migration Plan

1. Migração Flyway: colunas e CHECKs em `habito` (linhas existentes viram `TEMPO`), tabela `habito_metrica_dia`, ampliação do CHECK de `xp_evento.tipo`. É aditiva e compatível com o app antigo, porque clientes que não enviam `tipo` criam `TEMPO`.
2. Deploy do backend antes de web/Android (campos novos são opcionais na leitura).
3. Rollback: reverter o deploy; a migração fica (aditiva). Registros de métrica ficam inertes.

## Open Questions

- Texto exato das mensagens de erro da UI e a cor/ícone do marcador "Parcial" podem ser fechados na implementação, seguindo a skill de UI/UX do projeto.
