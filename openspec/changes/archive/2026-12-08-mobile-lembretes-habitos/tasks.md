# Tasks

Pré-requisito: a H-02 (`habito-lembretes-horario`, tarefa 3.3) já deve estar na base, com `HabitoDoDia.lembretesMinutosAntes`. Cada grupo traz seus próprios testes (regra 1 + 3 + 3, Clock fixo em BRT).

## 1. Regras puras de instante e decisão

- [x] 1.1 Em `dominio/`, criar `instantesDosAvisos(habito, dia, fuso)` (ignora antecedências fora de {0,5,10}, ordena, sem duplicar) e `TOLERANCIA_HABITO = 10.minutes`; verificar com testes: 07:00 {0,10} → 06:50 e 07:00; valor 15 ignorado; lista vazia; 00:05 com 10 → 23:55 do dia anterior.
- [x] 1.2 Criar `selecionarAvisosParaAgendar(hoje, amanha, agora, fuso)` (hoje inteiro; amanhã só instantes até 00:09; descarta instantes passados) e verificar com testes: hábito 00:00 "na hora" amanhã entra; 07:00 amanhã não entra; app aberto às 06:55 só agenda 07:00; tudo no passado → vazio; virada 23:59 BRT; troca de fuso recalcula.
- [x] 1.3 Criar `decidirAviso(entrada, agora, estadoApi, permitido)` com os motivos de H4 e verificar com testes (≥ 7): pendente notifica; cumprido e ausente silenciam; execução às 07:05 de um aviso das 06:50 descartada; adiantada 5 min aceita; já exibido não repete; falha com cache não cumprido notifica; falha com cache cumprido silencia; falha sem cache silencia; sessão expirada → `SEM_SESSAO`; sem permissão → `SEM_PERMISSAO`.
- [x] 1.4 Criar `montarAvisoHabito(entrada)` ("Ler — começa em 10 min" / "Ler — agora") e `Notificacao.id`/`DestinoLembrete.HABITOS` (+ `abaDoDestino` → `Aba.HABITOS`, `destinoDoExtra`); verificar com testes de texto, id estável e distinto por (hábito, antecedência, dia), extra desconhecido → `null`, e que os ids 1001/1002 dos lembretes antigos não mudam (`ConteudoLembreteTest` continua verde).

## 2. Agenda local e agendamento

- [x] 2.1 Criar `AgendaHabitos` sobre `PreferenciasLocais` (JSON em uma chave: ler, gravar, podar entradas com mais de 1 dia, limpar) e verificar com testes: round-trip; JSON inválido ou vazio → agenda vazia sem exceção; poda; limpar apaga; isolamento depois do limpar.
- [x] 2.2 Criar `AgendadorHabitos` (interface em `lembrete/Plataforma.kt`, `SemNotificacao` implementa vazia) e `AgendarHabitos.executar(agora)` (busca hoje e amanhã, diff contra a agenda, atualiza `titulo`/`cumprido`, `Mutex`); verificar com fakes: reagendar substitui sem duplicar; lista vazia cancela os antigos; hábito que saiu do do-dia cancela; falha de API mantém a agenda; sessão expirada não lança; chamadas concorrentes não duplicam.
- [x] 2.3 Criar `AgendarHabitos.reconciliar(habitos)` e ligar em `HabitosViewModel` (`carregar()` com sucesso e conclusão): hábito cumprido cancela os alarmes restantes de hoje; verificar com testes de VM: concluir às 06:40 cancela 06:50 e 07:00; carregar sem mudança não mexe; erro de carga não agenda nem cancela.

## 3. Executor do disparo

- [x] 3.1 Criar `ExecutorAvisoHabito.executar(chave)` (consulta `habitosDoDia(dia)`, decide por `decidirAviso`, exibe, marca `exibido`, nunca lança erro de API, nunca notifica erro) e verificar com fakes (≥ 7): feliz; cumprido; ausente; API 500 com cache; HTML do proxy com cache; sem rede e sem cache; sessão expirada; segunda execução do mesmo aviso não repete; sem permissão → `Pulada(SEM_PERMISSAO)` sem alterar a agenda.
- [x] 3.2 Ligar em `AppDependencias` (agendador de hábitos, agenda, executor), em `encerrarSessaoLocal` (cancelar todos, limpar agenda e notificações de hábito) e em `aoAutenticar` (reagendar); verificar com teste de `AppDependencias`/`SessaoViewModel`: logout cancela e esvazia; novo login não herda entradas.

## 4. Casca Android

- [ ] 4.1 Implementar `AgendadorAlarmeHabitos` (`setAndAllowWhileIdle`, `PendingIntent` imutável com `data` única e `FLAG_UPDATE_CURRENT`) e `ReceptorAlarmeHabito` (enfileira trabalho expedido, sem rede no receiver); verificar com teste JVM das regras de plataforma extraídas (chave → `data`/request code estável, atraso não negativo) e smoke manual: alarme a 1 min dispara a notificação. _Código e testes JVM prontos; smoke manual (alarme a 1 min) NÃO executado, por isso segue aberta._
- [ ] 4.2 Implementar `ReceptorBoot` (`RECEIVE_BOOT_COMPLETED`, recria alarmes futuros da agenda, descarta os passados) e o worker diário `lembrete-habitos-diario` (próximo 00:05 local, reencadeia mesmo com falha da API, enfileirado ao autenticar e cancelado no logout); verificar: teste JVM do cálculo do próximo 00:05 (virada de dia, troca de fuso) e smoke manual com `adb shell cmd alarm`/reboot do emulador. _Código e testes JVM prontos; smoke manual (`adb shell cmd alarm`/reboot) NÃO executado, por isso segue aberta._
- [ ] 4.3 `NotificadorAndroid.exibir` usa `Notificacao.id`, `limparTodas` remove as de hábito pelos ids da agenda, `MainActivity` abre a aba Hábitos pelo extra; atualizar `AndroidManifest.xml`; verificar: duas notificações no mesmo horário ficam separadas e o toque abre Hábitos (smoke manual). _Código pronto; smoke manual (duas notificações, toque abre Hábitos) NÃO executado, por isso segue aberta._

## 5. Status na tela de lembretes

- [x] 5.1 `LembretesViewModel` expõe `StatusHabitos` (agendados hoje, bloqueado, sem hábitos) e `LembretesTela` mostra a linha com a ação de liberar a permissão existente; verificar com testes de VM (≥ 7): 3 avisos futuros; bloqueado sem permissão; sem hábitos; liberar abre configurações; recusa persiste após `onResume`; nunca pede permissão ao agendar; agenda vazia.
- [ ] 5.2 Conferir a linha no emulador (claro e escuro) e verificar que o resto da tela de lembretes não mudou. _NÃO executada: exige emulador._

## 6. Fechamento

- [x] 6.1 Rodar `cd mobile && ./gradlew :shared:jvmTest :shared:koverHtmlReportJvm :shared:koverVerifyJvm`, elevar o piso do Kover ao novo valor medido (limite só sobe) e verificar o gate verde.
- [ ] 6.2 Verificação ponta a ponta com a H-02 integrada: hábito 07:00 com {0,10} criado na web gera 06:50 e 07:00 no aparelho; concluí-lo antes silencia; dia não agendado não avisa; sem permissão aparece o status bloqueado. _NÃO executada: exige aparelho/emulador com a H-02 integrada._
- [ ] 6.3 Registrar na issue #123 que o critério "API falha → falha silenciosa" virou "API falha → notifica pelo cache" e verificar o texto no PR. _NÃO feita: é comentário na issue #123 do GitHub, a cargo do usuário._
