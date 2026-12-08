# Design

## Context

Motivação em proposal.md; requisitos em `specs/mobile-lembrete-habitos-faltam/spec.md`. O que existe hoje (`mobile-lembretes-locais`, L1–L8):

- `TipoLembrete` (RESUMO, PRAZO) tem **um** horário, `ligado` e `ultimoDia` por tipo, guardados como `lembrete.<tipo>.ligado|horario|ultimoDia` em `PreferenciasLembretes` (sobre `PreferenciasLocais`, chave/valor de strings).
- `AgendadorLembretes` agenda um `OneTimeWorkRequest` único por tipo (`AgendadorWorkManager.nome(tipo)`, `REPLACE`), que se reencadeia no `ExecutorLembrete` para o próximo dia. Tolerância de 2 h (`TOLERANCIA_LEMBRETE`) e janela via `diaDoDisparo`.
- `ExecutorLembrete.decidir` devolve `Pulada(motivo)` ou `Exibida`; falha de API é silenciosa e `SessaoExpirada` não reagenda.
- `LembretesTela` itera `TipoLembrete.entries` e mostra um cartão com Switch + botão "Horário" + `DialogoHorario` (TimePicker). `LembretesViewModel` espelha as preferências.
- `Notificacao` tem `tipo: TipoLembrete` e o id Android deriva dele (`TipoLembrete.idNotificacao()`); `DestinoLembrete` só tem PLANO e TAREFAS.
- `RotinaApi.habitosDoDia(data)` já traz `cumprido`, `titulo` e `lembretesMinutosAntes`; esta change só usa `cumprido` e o título.
- A change `mobile-lembretes-habitos` (H-03, não aplicada) também prevê `Notificacao.id` e `DestinoLembrete.HABITOS`.

## Goals / Non-Goals

**Goals:**
- Lista de horários, limite, validação, ordenação, janela do dia e texto 100% puros em `shared/commonMain`, testados na JVM com `Clock` e fuso fixos.
- Reaproveitar o executor/agendador/worker existentes, parametrizados por horário, sem tocar no comportamento de Resumo e Prazo.

**Non-Goals:**
- Limite configurável, texto personalizável, alarme exato, notificação com ações, iOS.
- Aviso por hábito individual (H-03).

## Decisions

### D1. Fora do enum `TipoLembrete`
`TipoLembrete` dirige `LembretesTela`, `LembretesViewModel` e as preferências com **um** horário por tipo. Um `HABITOS` ali exigiria `if (tipo == HABITOS)` em todos esses pontos. Em vez disso há um tipo próprio: `HorarioHabitos(hora: LocalTime, ligado: Boolean)` e `PreferenciasHabitosFaltam`, e a tela ganha um cartão dedicado depois do loop dos tipos.
*Alternativa:* `TipoLembrete.HABITOS` com lista. Descartada pelo efeito espalhado nos pontos acima.

### D2. Armazenamento
Em `PreferenciasLocais`: `lembrete.habitos.ligado` ("true"/"false"), `lembrete.habitos.horarios` (itens `HH:mm|1` ou `HH:mm|0` separados por vírgula) e `lembrete.habitos.ultimoDia.<HHmm>` (um por horário). A leitura valida cada item com `lerHorario`, descarta inválidos e duplicados, ordena e corta em 6. Remover um horário apaga seu `ultimoDia`. Sem horários salvos e geral ligado → `[18:00|1]` (padrão, `HORARIO_PADRAO_HABITOS`).
*Alternativa:* JSON. Descartada: formato e dependência a mais para uma lista de 6 itens.

### D3. Limite e regras puras
`MAX_HORARIOS_HABITOS = 6` e `adicionarHorario(lista, hora)` → `Resultado` (`Adicionado(lista)`, `Duplicado`, `LimiteAtingido`), `removerHorario`, `alternarHorario`. Pura, sem relógio. Resolve a decisão em aberto da issue (limite 6).

### D4. Agendamento por horário (WorkManager)
`AgendadorHabitosFaltam { agendar(hora, em); cancelar(hora); cancelarTodos() }`, em `lembrete/Plataforma.kt` (com implementação vazia em `SemNotificacao`). A implementação Android reaproveita o `LembreteWorker`/`AgendadorWorkManager` com nome único `lembrete-habitos-<HHmm>` e `REPLACE`, mesma restrição de rede e mesmo reencadeamento do dia seguinte. O worker recebe a hora no `inputData`. Mudar a lista reagenda só o que mudou (o diff é cancelar removidos/desligados e agendar ligados).
*Alternativa:* um único worker diário que agenda os N horários. Descartada: o tipo atual já é "um trabalho por horário, reencadeado", e remover um horário cancela só o dele.

### D5. Executor
`ExecutorHabitosFaltam.executar(hora)`, na mesma ordem de `ExecutorLembrete`: geral ligado e horário ligado → `diaDoDisparo(agora, hora, fuso)` → `ultimoDia(hora)` → permissão → `api.habitosDoDia(dia)`. Filtra `cumprido == false`; zero → `NADA_A_AVISAR`. Exibe, marca `ultimoDia(hora)`. Reagenda o próximo disparo desse horário, exceto em `SEM_SESSAO`, desligado ou horário removido (quando a hora não está mais na lista o executor pula com `DESLIGADO`). Reaproveita `ResultadoLembrete`/`MotivoPulo`.
O do-dia só devolve hábitos agendados para o dia e ativos; pausados e arquivados não entram, então "só agendados e ativos" da issue é garantido pela API (verificado na tarefa 3.1).

### D6. Texto
`montarFaltamHoje(habitos, hora): Notificacao?` (a `hora` define o id da notificação, D7) pura: `null` sem pendentes; 1 → "Falta 1 hábito hoje: A"; 2 → "Faltam 2 hábitos hoje: A e B"; ≥3 → "Faltam N hábitos hoje: A, B e mais K". Ordem: a do-dia (a da API). Título "Hábitos de hoje".

### D7. Notificação e destino
`Notificacao.tipo` vira `TipoLembrete?` e ganha `id: Int`; os tipos antigos mantêm os ids de hoje (1001/1002) e o de hábitos pendentes usa `10000 + minutoDoDia` (um por horário, estável, sem colidir com os antigos nem com a faixa ≥ 2000 prevista na H-03 se for por hash). `DestinoLembrete.HABITOS` → `Aba.HABITOS`. Se a H-03 entrar antes, reaproveita-se o que ela criou e só se acrescenta o id de hábitos pendentes. `limparTodas()` remove também as de hábitos pendentes.

### D8. Tela
Novo cartão "Hábitos pendentes" em `LembretesTela`: título e descrição, Switch geral; abaixo, uma linha por horário (hora em destaque, texto "Só avisa se faltar algum hábito", botão "Excluir" e Switch próprio) e "+ Adicionar horário" com contador "3 de 6 horários" (desabilitado no limite com aviso "Limite de 6 horários por dia"). Reaproveita `DialogoHorario` e `Confirmar`. Duplicado mostra "Esse horário já existe". Switches das linhas ficam desabilitados com o geral desligado. A linha de horário não mostra prévia de texto: a contagem do aviso só existe no disparo. A contagem ao vivo fica no cartão "Faltam hoje" (D10).
`LembretesViewModel` expõe `EstadoHabitosFaltam(ligado, horarios, bloqueado)`; o aviso de "Notificações bloqueadas" passa a considerar também este lembrete ligado.

### D9. Logout e reagendamento
`encerrarSessaoLocal` chama `cancelarTodos()` do novo agendador; `aoAutenticar` reagenda os horários ligados (se o geral estiver ligado), junto de `reagendarLigados()`. As preferências ficam (como as dos outros tipos).

### D10. Cartão "Faltam hoje", paginação pura
`paginarFaltantes(pendentes, expandido, pagina)` pura em `dominio/`: recolhido devolve `take(3)`; expandido devolve a fatia de 10 (`TAMANHO_PAGINA_FALTANTES = 10`), `inicio`, `fim`, `total`, `temAnterior`, `temProxima`; a página pedida é ajustada ao intervalo `0..ultima`. O estado (`expandido`, `pagina`) mora no `LembretesViewModel`; recolher zera a página. O VM busca `api.habitosDoDia(hoje)` em `carregar()` (a tela já chama ao abrir e ao voltar das configurações, via `retornosAoPrimeiroPlano`), filtra `cumprido == false` e guarda `Carregando | Pronto(lista) | Erro`. Falha de API vira `Erro` (mensagem no cartão), nunca lança nem mexe nos horários; `SessaoExpirada` segue o fluxo global de sessão. Texto da linha: título do hábito; sem ações. Mesmo `titulo` e ordem de `montarFaltamHoje` (D6), para a lista e o aviso concordarem.
*Alternativas:* paginar no servidor (`/habitos/do-dia` não é paginado, a lista é pequena e já vem inteira); scroll infinito (descartado a pedido: paginação explícita de 10).

## Risks / Trade-offs

- [Chamada extra a `/habitos/do-dia` ao abrir a tela] → é a leitura que o app já faz em Hábitos; sem cache novo, e falha só afeta o cartão.
- [Lista de pendentes na tela pode divergir do aviso se um hábito for cumprido entre os dois] → esperado; o aviso recalcula no disparo.
- [Dois níveis de liga/desliga confundem] → linhas desabilitadas com o geral desligado e texto claro; opção escolhida pelo usuário no comparativo.
- [Janela de 2 h faz o aviso chegar com contagem de "agora", não do horário exato] → desejado: a contagem é consultada na execução.
- [WorkManager é inexato; Doze pode adiar] → tolerância de 2 h cobre; passado disso o aviso do dia é pulado (comportamento atual dos outros tipos).
- [Até 6 trabalhos agendados por usuário] → dentro do orçamento do WorkManager; o limite existe para isso.
- [Conflito de merge com a H-03 em `Notificacao`/`DestinoLembrete`] → mudanças pequenas e aditivas; ordem de merge livre.

## Migration Plan

Nada a migrar: sem preferências salvas o lembrete começa desligado. Rollback: remover o cartão e o agendador; trabalhos já agendados terminam sem efeito (executor pula quando o geral está desligado/ausente).
