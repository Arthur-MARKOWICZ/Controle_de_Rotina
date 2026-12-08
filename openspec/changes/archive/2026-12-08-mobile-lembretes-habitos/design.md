# Design

## Context

Motivação e escopo em proposal.md; requisitos em `specs/mobile-habito-lembrete/spec.md`. O que existe e restringe a abordagem (change `mobile-lembretes-locais`, L1–L8):

- `AgendadorLembretes` e `ExecutorLembrete` são por `TipoLembrete` (RESUMO, PRAZO): um trabalho único do WorkManager por tipo, `ultimoDia` por tipo, tolerância de 2 h e restrição de rede. Isso não serve para N avisos por dia com precisão de minutos.
- `PreferenciasLocais` é um par chave/valor de strings (DataStore). Não há banco local.
- O worker usa `deps` do processo (mesmo `ApiHttp` e `Mutex` de refresh, L2). Isso continua obrigatório: um segundo `ApiHttp` revogaria a família de refresh.
- `GET /habitos/do-dia` já aceita `?data=` e o mobile tem `RotinaApi.habitosDoDia(data)`. O campo `lembretesMinutosAntes` chega pela H-02 (`habito-lembretes-horario`, tarefa 3.3); esta change só o consome.
- `Notificacao` tem `tipo: TipoLembrete`, que também dirige id fixo, preferências e a tela de lembretes. `DestinoLembrete` só tem PLANO e TAREFAS; `Aba.HABITOS` existe.

## Goals / Non-Goals

**Goals:**
- Regras de instante, tolerância, decisão de notificar e texto 100% puras em `shared/commonMain`, testadas na JVM com `Clock` e fuso fixos.
- Casca Android fina: alarme, receiver, worker e notificação.
- Nenhum risco de logout por corrida de refresh.

**Non-Goals:**
- Alarme exato (`SCHEDULE_EXACT_ALARM`), edição dos lembretes no app, resumo "o que falta" configurável (#120 item 2), iOS.
- Interruptor global de lembretes de hábito no app: o controle é por hábito, na web.

## Decisions

### H1. `AlarmManager.setAndAllowWhileIdle` + trabalho curto, WorkManager só no diário
Cada (hábito, antecedência, dia) vira um alarme. O `BroadcastReceiver` não faz rede: enfileira um `OneTimeWorkRequest` expedido (`OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST`) com a chave do aviso, e esse worker chama o executor. Receiver não pode esperar a API (limite de ~10 s do broadcast).
*Alternativas:* WorkManager com delay não garante minutos e, com a restrição de rede, atrasa o aviso. Alarme exato exige `SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM` e política da Play Store, sem ganho real aqui. Em Doze o alarme inexato pode atrasar alguns minutos, e a tolerância de 10 min (H4) cobre isso.

### H2. Agenda local persistida: a fonte de verdade dos avisos
`AgendaHabitos` guarda em `PreferenciasLocais` (uma chave, JSON) a lista de avisos agendados: `chave = "<habitoId>|<dia>|<min>"`, `habitoId`, `titulo`, `dia`, `alvo` (instante ISO), `antecedencia`, `cumprido`, `exibido`. Ela serve a quatro coisas: (1) cancelar o que sobrou, já que o `AlarmManager` não lista alarmes; (2) reagendar após reboot; (3) cache de fallback quando a API falha (decisão do usuário: notificar com o cache); (4) contar avisos futuros para o status da tela.
- Reagendar = calcular o conjunto desejado a partir de hoje/amanhã e fazer diff contra a agenda: cancela o que saiu, agenda o que entrou, atualiza `titulo`/`cumprido` do que ficou.
- Entradas com `alvo` mais velho que 1 dia são podadas a cada reagendamento.
- Contém títulos de hábito, então é apagada no logout (spec "Reboot, logout e isolamento") e nunca vai para backup (`allowBackup=false` já existe).
*Alternativa:* um alarme por hábito identificado só por `PendingIntent` com `data` única, sem agenda. Descartada: não dá para cancelar o que saiu do do-dia nem tem cache.

### H3. Quando agendar (cobertura sem abrir o app)
Três gatilhos chamam o mesmo `AgendarHabitos.executar(agora)`:
1. `HabitosViewModel.carregar()` com sucesso (inclui voltar ao primeiro plano, pois a tela já recarrega por `retornos`) e a conclusão de um hábito.
2. Worker diário `lembrete-habitos-diario`: `OneTimeWorkRequest` reencadeado para o próximo 00:05 local, mesma técnica de L3 (recalcula a cada dia e acompanha troca de fuso). Reencadeia sempre, mesmo em falha de API (`Result.success`).
3. `BOOT_COMPLETED`: reconstrói os alarmes a partir da agenda local, sem rede.
O executor busca `habitosDoDia(hoje)` e `habitosDoDia(amanhã)`. Do dia de amanhã só entram avisos com instante até 00:09 de amanhã (spec "Cobertura sem abrir o app"); o resto é agendado pela execução de amanhã. Avisos com instante no passado são ignorados.
*Alternativa:* agendar vários dias à frente. Descartada: a recorrência é por dia da semana e muda na web, então janela longa fica velha.

### H4. Decisão de notificar, pura
`decidirAviso(entrada, agora, estadoApi: Cumprido | Pendente | Ausente | Falha)`:
- instante: `agora < alvo − 5 min` → ainda cedo (não deveria ter disparado); `agora > alvo + 10 min` → `FORA_DA_JANELA` (tolerância própria de hábito, constante `TOLERANCIA_HABITO`, separada dos 2 h de `TOLERANCIA_LEMBRETE`);
- `exibido` → `JA_DISPAROU`; sem permissão → `SEM_PERMISSAO`;
- API ok: `Cumprido`/`Ausente` → `NADA_A_AVISAR`; `Pendente` → notifica;
- `Falha` com entrada na agenda → decide pelo `cumprido` do cache; `SessaoExpirada` → `SEM_SESSAO` (sem notificar e sem reencadear).
O resultado reaproveita `ResultadoLembrete`/`MotivoPulo` (acrescenta `FORA_DA_JANELA` já existente; `JA_DISPAROU`, `SEM_PERMISSAO`, `SEM_SESSAO` idem). A ordem das checagens segue o `ExecutorLembrete` atual.

### H5. `Notificacao` ganha identidade própria
`Notificacao.id: Int` já existia (1001/1002 para os dois tipos antigos, derivado de `TipoLembrete`). Para hábito, o id é um hash estável da chave do aviso dentro da faixa reservada `ID_AVISO_HABITO_MIN = 20000` (`ehIdAvisoHabito` a reconhece), de modo que os avisos não se substituam. `tipo` deixa de ser obrigatório (`TipoLembrete?`): não se cria `TipoLembrete.HABITO`, pois o enum dirige preferências por tipo e a lista da `LembretesTela`. `DestinoLembrete` ganha `HABITOS` → `Aba.HABITOS` em `abaDoDestino`. `limparTodas()` também remove as de hábito (pela faixa de id).
*Alternativa:* `TipoLembrete.HABITO`. Descartada pelo efeito colateral nas preferências e na tela.

### H6. Concluir no app silencia o resto do dia
Ao concluir (ou ao `carregar` mostrar `cumprido`), o VM chama `AgendarHabitos.reconciliar(habitos)`: marca `cumprido` na agenda e cancela os alarmes do hábito para hoje. O recheck no disparo (H4) segue sendo a garantia quando a conclusão foi feita na web.

### H7. Status na tela de lembretes
`LembretesViewModel` expõe `StatusHabitos(agendadosHoje: Int, bloqueado: Boolean, semHabitos: Boolean)` derivado da agenda e da permissão, e `LembretesTela` mostra uma linha. Sem permissão, a linha oferece a mesma ação "Permitir"/"Abrir configurações" já existente no fluxo de bloqueio. A permissão nunca é pedida ao agendar. É um acréscimo de uma linha no padrão visual existente, não uma mudança de layout.

### H8. Mapeamento no Android
`AgendadorAlarmeHabitos` implementa a interface `AgendadorHabitos { agendar(chave, em); cancelar(chave); agendarDiario(em); cancelarDiario() }` (o 00:05 diário também passa por ela; `SemNotificacao` ganha a implementação vazia). `PendingIntent` imutável com `data = rotina://habito/<chave>` para ser único e estável; `FLAG_UPDATE_CURRENT` substitui. `ReceptorAlarmeHabito` e `ReceptorBoot` no manifest (`RECEIVE_BOOT_COMPLETED`); `MainActivity` já trata o extra de destino, só aprende `HABITOS`.

## Risks / Trade-offs

- [Doze atrasa o alarme além de 10 min] → o aviso é descartado, não entregue atrasado; aceito: um lembrete tardio é pior do que nenhum.
- [Fabricantes que matam alarmes (otimização de bateria)] → fora do controle do app; o worker diário e a reabertura reagendam, e o status na tela mostra o que está agendado.
- [Notificar pelo cache pode avisar hábito já cumprido na web] → escolha explícita (spec "Fallback com cache"); só ocorre sem rede.
- [Agenda local com títulos] → apagada no logout; sem backup; só campos necessários.
- [H-02 não entrou ainda] → sem `lembretesMinutosAntes` a lista vem vazia e nada é agendado; esta change deve ser implementada sobre a H-02 (branch ou merge).
- [Sessão renovada pelo worker no processo frio] → mesma mitigação de L2 (grafo do processo).
- [Concorrência: reagendamento da UI e do worker ao mesmo tempo] → `Mutex` em `AgendarHabitos.executar` e gravação da agenda atômica (uma chave).

## Migration Plan

- Nada a migrar: sem agenda, o primeiro `carregar()` ou o worker diário cria tudo. O worker diário é enfileirado ao autenticar (`aoAutenticar`) e cancelado no logout.
- Rollback: remover os receivers e o worker; alarmes já agendados são ignorados porque o receiver deixa de existir.

## Open Questions

- Ordem de merge: implementar depois da H-02 ou sobre a branch dela. Não muda specs nem tarefas.
