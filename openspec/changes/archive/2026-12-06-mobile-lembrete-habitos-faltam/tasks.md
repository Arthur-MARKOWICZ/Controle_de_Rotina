# Tasks

Cada grupo traz seus próprios testes (regra 1 + 3 + 3, `Clock` e fuso fixos, BRT nos limites). Rodar com `cd mobile && ./gradlew :shared:jvmTest`.

## 1. Regras puras

- [x] 1.1 Em `dominio/`, criar `MAX_HORARIOS_HABITOS = 6`, `HORARIO_PADRAO_HABITOS = 18:00`, `HorarioHabitos`, `adicionarHorario`/`removerHorario`/`alternarHorario` (ordenado, sem duplicar, limite) e verificar com testes: adiciona e ordena; duplicado → `Duplicado` sem mudar a lista; 7º → `LimiteAtingido`; lista vazia; remover inexistente não muda; alternar só o horário pedido.
- [x] 1.2 Criar `montarFaltamHoje(habitos, hora)` e verificar com testes de texto: 3 pendentes ("Faltam 3 hábitos hoje: Ler, Treinar e mais 1"); 2; 1 ("Falta 1 hábito hoje: Ler"); todos cumpridos → `null`; lista vazia → `null`; métrica parcial (`cumprido=false` com valor) conta; 10 pendentes → "mais 8".

- [x] 1.3 Criar `TAMANHO_PAGINA_FALTANTES = 10` e `paginarFaltantes(pendentes, expandido, pagina)` e verificar com testes: recolhido → 3; 23 itens expandido → páginas 10/10/3 com `inicio–fim`; exatamente 10 → uma página; lista vazia → vazio; página negativa ou além da última é ajustada; `temAnterior`/`temProxima` nas pontas.

## 2. Preferências e agendador

- [x] 2.1 Criar `PreferenciasHabitosFaltam` (geral, lista `HH:mm|1`, `ultimoDia` por horário; leitura descarta inválidos/duplicados, ordena e corta em 6; remover apaga `ultimoDia`) e verificar com testes: round-trip; item inválido descartado; lista corrompida → vazia sem exceção; `ultimoDia` independente entre horários; remover apaga o registro; geral ligado e lista vazia usa o padrão 18:00.
- [x] 2.2 Criar `AgendadorHabitosFaltam` em `lembrete/Plataforma.kt` (+ vazio em `SemNotificacao`) e a lógica real (agendar/cancelar por horário, cancelar todos, diff ao ligar/desligar) é verificada pelos testes de `LembretesViewModel` (4.1) e `LembretesNaSessaoTest` (4.3); o fake em `FakesLembrete.kt` serve só a eles (sem teste próprio de fake).

## 3. Executor

- [x] 3.1 Criar `ExecutorHabitosFaltam.executar(hora)` e verificar com fakes (≥ 7): dois horários e 3 pendentes → duas notificações "Faltam 3"; tudo cumprido → nada; do-dia vazio → nada; já disparou no dia → nada e sem chamar a API; horário removido/desligado → `DESLIGADO`; API 500 e HTML do proxy → silencioso e reagenda amanhã; sessão expirada → não reagenda; sem permissão → `SEM_PERMISSAO` sem alterar preferências; execução fora de 2 h → `FORA_DA_JANELA`; virada 23:30 BRT reseta o "já disparou". Confirmar no teste que o do-dia só traz hábitos ativos do dia (contrato de `HabitosDoDia`).
- [x] 3.2 Em `Notificacao`, tornar `tipo` nulo e adicionar `id` (1001/1002 inalterados; hábitos `10000 + minutoDoDia`), `DestinoLembrete.HABITOS` → `Aba.HABITOS` e `limparTodas()`; verificar com testes: ids antigos iguais, id distinto por horário, destino abre a aba Hábitos, extra desconhecido → `null`, `ConteudoLembreteTest` continua verde.

## 4. ViewModel e dependências

- [x] 4.1 Estender `LembretesViewModel` com `EstadoHabitosFaltam` (carregar, ligar geral pedindo permissão, adicionar/remover/alternar horário, reagendar só o diff, `reagendarLigados`) e verificar com testes: ligar sem permissão recusada → desligado e `bloqueado`; adicionar duplicado/7º não agenda; remover cancela o agendamento; desligar geral cancela todos e preserva a lista; religar reagenda só os ligados; bloqueado considera o novo lembrete.
- [x] 4.2 Estender o `LembretesViewModel` com `FaltantesHoje` (`Carregando | Pronto | Erro`, `expandido`, `pagina`; carregar `habitosDoDia(hoje)` em `carregar()`, `expandir`/`recolher`/`proxima`/`anterior`) e verificar com testes: 23 pendentes recolhido mostra 3; expandir e avançar até 21–23; recolher zera a página; recarga que encolhe ajusta a página; API 500 e HTML do proxy → `Erro` sem lançar e sem alterar os horários; nada pendente → estado vazio; `SessaoExpirada` não vira `Erro` de cartão.
- [x] 4.3 Ligar em `AppDependencias` (`aoAutenticar` reagenda; `encerrarSessaoLocal` cancela tudo e limpa notificações) e verificar com teste de `LembretesNaSessaoTest`: logout cancela os 3 horários; novo login reagenda os ligados.

## 5. UI e Android

- [x] 5.1 Criar o cartão "Hábitos pendentes" em `LembretesTela` (Switch geral, linhas com horário/Excluir/Switch, "+ Adicionar horário" com `DialogoHorario`, contador "N de 6", aviso de limite e de duplicado, `contentDescription` por linha) e o cartão "Faltam hoje (N)" (3 itens, "Ver todos (N-3 a mais)", páginas de 10, "Recolher", erro e vazio) conforme `.ui-opcoes/mobile-lembrete-habitos-faltam.html` opção 6. Textos em funções puras de `dominio/TextosHabitosFaltam.kt`, verificadas por `TextosHabitosFaltamTest` (≥ 7) e pelos testes de estado do ViewModel.
- [x] 5.2 Implementar o agendador Android por horário (nome único `lembrete-habitos-<HHmm>`, `REPLACE`, hora no `inputData`, mesma restrição de rede) e rotear o worker para `ExecutorHabitosFaltam`; `MainActivity` abre a aba Hábitos pelo destino. A lógica pura (`rotaDoTrabalho`, `nomeTrabalhoHabitos`, `horaDoTrabalho`, `ehIdNotificacaoHabitos` na faixa 10000..11439) fica em `shared/lembrete/RegrasPlataforma.kt`, verificada em `RegrasPlataformaTest`; `:androidApp:compileDebugKotlin` verifica a casca.

## 6. Fechamento

- [x] 6.1 Rodar `cd mobile && ./gradlew :shared:jvmTest :shared:koverHtmlReportJvm :shared:koverVerifyJvm`, subir o piso do Kover em `shared/build.gradle.kts` ao novo valor medido (arredondado para baixo) e verificar que o gate passa.

## Workflow follow-up

- Smoke manual pendente (5.1.m): abrir Perfil > Lembretes no aparelho/emulador e conferir layout, Anterior/Próxima desabilitados nas pontas, avisos de limite/duplicado, erro de rede e `contentDescription` (TalkBack). Não executado no ambiente de implementação.
- Smoke manual pendente (5.2.m): dois horários a 1 minuto geram duas notificações com a contagem atual; remover um cancela o dele; logout limpa as notificações de hábitos da bandeja. Não executado no ambiente de implementação.

- Arquivar a change depois da revisão do PR e atualizar `mobile-lembretes-locais` se já estiver arquivada.
