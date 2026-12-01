# Tasks

Regra de testes do projeto: cada unidade com lógica tem ≥ 7 cenários (1 feliz + 3 anomalias + 3 erros), com `Clock` fixo em BRT nos limites. Backend: `cd backend && mvn test`. Front: `cd frontend/frontend-web && npm run test:coverage` e `npm run build` (typecheck dos testes; mocks com `vi.mocked(...)`). Mobile: `cd mobile && ./gradlew :shared:jvmTest`. Mudou DTO/endpoint: regenerar o contrato (ver `AGENTS.md`).

## 1. Modelo e migração (backend)

- [x] 1.1 Criar a migração com `habito.tipo` (padrão `TEMPO`), `unidade`, `meta_diaria`, `duracao_minutos` nulável, CHECKs de combinação por tipo, tabela `habito_metrica_dia` (`UNIQUE (habito_id, data)`, `CHECK valor >= 0`) e ampliação do `CHECK` de `xp_evento.tipo` com `HABITO_METRICA_DIA`. Verificar com `mvn test` (Flyway aplica) e um IT que tenta inserir `METRICA` com duração, `TEMPO` com meta, meta 0, unidade vazia e valor −1 e recebe violação de check em todos
- [x] 1.2 Atualizar `Habito` (tipo, unidade, metaDiaria, duração nulável, `tipo` imutável), `TipoHabito`, `CriarHabitoRequest`/`AtualizarHabitoRequest`/`HabitoResponse` e `HabitoService` com as validações e os `title` de erro da spec ("Meta diária inválida" com `metaMaxima`, "Campos incompatíveis com o tipo do hábito", "Tipo do hábito não pode mudar"). Verificar em `HabitoServiceTest`/`HabitoIT` (≥ 7): criar sem tipo → `TEMPO`, criar `METRICA` válido, meta 0/100001 → 400 com `$.title` e `$.metaMaxima`, campos misturados → 400, unidade em branco/31 chars → 400, trocar tipo → 400 sem alterar, hábito `TEMPO` existente continua igual

## 2. Cálculo, XP ao vivo e sequência (backend)

- [x] 2.1 Criar `HabitoMetricaDiaCalculo` (estado `VAZIO/PARCIAL/COMPLETO`, `superou`) e `XpMotor.xpMetricaDia(valor, meta)` (`max(1, round(10 × min(valor, meta)/meta))`, 0 com valor 0). Verificar em testes unitários (≥ 7 cada): 0, 1, meta−1, meta, meta+1, meta 1, meta 100000, arredondamento 0,5, mínimo de 1 XP com meta 100 e valor 1
- [x] 2.2 Tornar `XpEvento` atualizável (`atualizarQuantidade`) e criar em `XpConcessaoService` o ajuste do evento do dia (criar/atualizar/remover quando 0) aplicando o delta em `xp_total` com piso 0 e `nivel` por `XpMotor.progresso`, sob `findByIdForUpdate`. Verificar em `XpConcessaoServiceTest` (≥ 7): criar, subir, teto na meta sem mudança, descer, zerar remove o evento, nível desce ao desfazer, `xp_total` nunca negativo, evento de bloco/tarefa existentes seguem imutáveis
- [x] 2.3 Adicionar a recomputação da sequência de `METRICA` em `HabitoStreakService` (caminha pelos dias agendados com `valor > 0`, recorde `melhorStreak` nunca desce) e a quebra preguiçosa por `habito_metrica_dia`. Verificar em `HabitoStreakServiceTest` (≥ 7, `Clock` fixo): +1 com valor 1, sequência 3→4, desfazer a 0 volta a 3, dia agendado sem valor quebra, dia fora de `diasSemana` ignorado, virada de semana e meia-noite BRT, `TEMPO` inalterado

## 3. Serviço e endpoints de métrica (backend)

- [x] 3.1 Criar `HabitoMetricaService` com `lancar(delta)` e `definirValor(valor)` na transação da decisão D3 (lock do usuário, linha do dia com `meta_dia` copiada, piso 0, XP, sequência, estado) e as exceções da spec (409 "Hábito não é de métrica", 409 "Hábito não elegível", 400 "Delta inválido", 400 "Valor inválido", 404 "Hábito não encontrado"). Verificar em `HabitoMetricaServiceTest` (≥ 7) cobrindo todos os cenários de lançamento, valor absoluto, estado e XP da spec, com `Clock` fixo à meia-noite BRT
- [x] 3.2 Expor `POST /habitos/{id}/metrica/lancamentos` e `PUT /habitos/{id}/metrica/dia` no `HabitoController` com DTOs (`valor`, `metaDia`, `estado`, `superou`, `xpDoDia`, `xpAnterior`). Verificar em `HabitoMetricaIT` (≥ 7): 200 abaixo/acima da meta, desfazer abaixo de 0, delta 0 → 400 `$.title`, hábito `TEMPO` → 409, outro usuário → 404, sem token → 401, e dois lançamentos concorrentes (threads) terminam com o valor somado e um único evento de XP consistente
- [x] 3.3 Implementar `GET /habitos/{id}/metrica/historico` (84 dias padrão, máx. 366, decrescente, só `valor > 0`, uma query sem N+1). Verificar em IT (≥ 7): parcial e superou em ordem, vazio, só `dataDe` → 400 "Intervalo inválido", invertido, 367 dias, outro usuário → 404, meta editada depois preserva `metaDia`

## 4. Integração com o resto do backend

- [x] 4.1 Isolar `METRICA`: filtrar `tipo = TEMPO` no planner (`PlannerGeracaoService`/`MotorAlocacao`), em `HabitoSlotAvulsoService`, capacidade e `minutosAlocados`; devolver 409 "Hábito de métrica não usa timer" em `iniciar`/`concluir-direto`. Verificar em testes (≥ 7): planner com um hábito `TEMPO` e um `METRICA` aloca só o primeiro, capacidade inalterada, `iniciar` e `concluir-direto` → 409 sem execução/bloco/XP, `TEMPO` continua funcionando
- [x] 4.2 Estender `HabitoDoDiaService`/`HabitoDoDiaResponse` (`tipo`, `unidade`, `metaDiaria`, `valor`, `estado`, `superou`, `xpDoDia`; `cumprido` = valor > 0) e o calendário de hábitos do dia. Verificar em IT (≥ 7): dia com 12/20, dia sem lançamento, `TEMPO` sem campos novos, pausado e removido fora, dia fora de `diasSemana`, intervalo de calendário, sem N+1
- [x] 4.3 Incluir `tipo`, `unidade`, `metaDiaria` e `habito_metrica_dia` no `ExportResponse`/`ExportService` e remover registros e eventos de métrica na exclusão de conta. Verificar em `ExportServiceTest`/IT de exclusão (≥ 7): export com dois dias de métrica, usuário sem métrica, exclusão sem resíduo em `habito_metrica_dia` nem `xp_evento`, dados de outro usuário intactos

## 5. Contrato

- [x] 5.1 Anotar `@Nullable` nos campos de resposta que podem ser nulos (`duracaoMinutos`, `unidade`, `metaDiaria`, campos de métrica do do-dia), rodar `cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, depois `npm run gerar:contrato` no front e `pnpm gerar:contrato` no `mcp`, e commitar `openapi.json` e os `schema.d.ts`. Verificar com `ContratoOpenApiIT` sem `atualizar` verde e `npm run build` e `pnpm build` compilando

## 6. Web

- [x] 6.1 Em `habitoApi.ts`: `lancarMetrica(habitoId, delta)`, `definirValorMetrica(habitoId, valor)`, `buscarHistoricoMetrica(...)` e os tipos novos, e a criação/edição com `tipo`. Verificar em `habitoApi.test.ts` a matriz 2xx, 400 (mensagem do `title`), 401→refresh, 404, 409, 500/timeout, HTML do proxy/JSON inválido
- [x] 6.2 Formulário (`HabitoDrawer`): seletor "Por tempo / Por quantidade", campos de unidade e meta, duração escondida em métrica, tipo fixo no editar, validação "Informe uma meta entre 1 e 100000." Verificar em `HabitoDrawer.test.tsx` (≥ 7): criar métrica envia o payload certo sem `duracaoMinutos`, criar tempo inalterado, meta vazia/0/100001 não chama a API, erro 400 do servidor mostra a mensagem e mantém o formulário, editar mostra o tipo fixo
- [x] 6.3 Criar o componente do card de métrica (`valor/meta unidade`, +1/+5/−1, valor exato por toque, barra limitada a 100%, "Parcial"/"Meta batida"/"Superou +N" com texto além da cor, "+N XP") com fila de chamadas por hábito, otimismo e reversão em falha, usado em `HabitoDoDiaLista`, `HabitoCard` e `HomePage`. Verificar em testes (≥ 7): +5 atualiza na hora e envia `delta` 5, falha 500/timeout/HTML reverte com erro, −1 desabilitado em 0, três toques rápidos terminam no valor do servidor, valor exato válido e inválido, XP sobe e desce, hábito `TEMPO` continua com Iniciar/Concluir
- [x] 6.4 Seção de histórico de métrica no detalhe (84 dias, estado vazio, erro com "Tentar de novo"). Verificar em teste (≥ 7): parcial e superou em ordem, vazio, 500 com recarregar, 404, HTML do proxy, não aparece em hábito `TEMPO`
- [x] 6.5 Conferir no app rodando (`npm run dev` com backend local): criar hábito por quantidade, tocar +1/+5/−1, ver parcial → completo → superou, XP e nível mudando, recarregar e conferir persistência, em desktop e 375 px sem estouro de layout. Verificar por captura de tela e console sem erros

## 7. Android

- [x] 7.1 Em `RotinaApi.kt` e nos modelos: campos novos como opcionais (tolerar hábito `TEMPO` e servidor sem eles), `lancarMetrica`, `definirValorMetrica`, e validação contra `contract/openapi.json`. Verificar com `./gradlew :shared:jvmTest` (≥ 7: 2xx, 400, 401→refresh, 404, 409, 500/timeout, HTML/JSON inválido)
- [x] 7.2 Tela de hábitos do dia: marcador rápido com +1/+5/−1, valor exato, estado visual, XP e reversão sem rede. A criação de hábito não existe no Android (ele mostra "criados na versão web"), então o seletor de tipo vale só para a web. Verificar em testes do ViewModel (≥ 7: lançar, falha reverte, sem rede, zero, valor exato, concorrência de toques, `TEMPO` inalterado). A passada manual no emulador ficou de fora por falta de AVD na máquina de desenvolvimento

## 8. Cobertura e fechamento

- [x] 8.1 Rodar `mvn test`, `npm run test:coverage && npm run build`, `pnpm test:coverage` (mcp) e `./gradlew :shared:jvmTest :shared:koverVerifyJvm`; subir os pisos (`jacoco.minimo.*`, `test.coverage.thresholds`, `kover {}`) ao novo medido, arredondado para baixo. Verificar que todos os gates passam
- [x] 8.2 Atualizar `plans/negocio/habitos.md` (hábito por métrica, fora do plano, XP ao vivo) e a ordem de `ordem_execucao/docs.md` com a issue #110. Verificar com o diff dos dois arquivos

## Workflow follow-up

- Issue #111 (animações ao concluir hábito/tarefa) deve consumir `xpAnterior`/`xpDoDia` devolvidos pelos lançamentos.
- Arquivar esta change depois da revisão (`/openspec-archive-change`).
