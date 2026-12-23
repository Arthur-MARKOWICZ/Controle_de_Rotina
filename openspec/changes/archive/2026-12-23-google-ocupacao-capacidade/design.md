# Design

## Context

- `CapacidadeResolvidaService` é o único ponto que resolve a capacidade (usado por `PlannerGeracaoService`, `PlanoAjusteService`, `CalendarioService`). `horas` é inteiro, sem horário.
- `GoogleCalendarSyncService` já roda por usuário com lease, renovação de token, tratamento de revogação e job a cada 5 min.
- O escopo atual (`calendar.app.created`) não lê a agenda do usuário.

## Goals / Non-Goals

**Goals:** desconto correto sem chamada ao Google no caminho do plano; nenhuma informação de evento guardada.

**Non-Goals:** ver "Fora de escopo" no proposal; push notifications e `syncToken` do Google.

## Decisions

- **`events.list` na agenda `primary`, não `freeBusy`.** `freeBusy` devolve só intervalos já fundidos: um dia inteiro "ocupado" engoliria as reuniões do dia e não dá para ignorá-lo. Escopo `calendar.events.owned.readonly` (o mais estreito que cobre a agenda principal). Pedir `fields=items(status,transparency,start,end,attendees(self,responseStatus)),nextPageToken` (sem título), `singleEvents=true`, `eventTypes=default,focusTime,outOfOffice,fromGmail`.
- **Cache por dia.** Migration V43 (a V42 é do feed iCal): em `google_calendar_conexao`, `permissao_agenda boolean`, `ocupacao_inicio time`, `ocupacao_fim time`; tabela `google_calendar_ocupacao(conexao_id, data_dia, minutos)` com PK composta e `ON DELETE CASCADE`. A leitura substitui hoje..hoje+30 em uma transação, só depois de ler todas as páginas; dias passados ficam. Mudar ou apagar a janela apaga as linhas. Alternativa (ler ao gerar o plano) rejeitada: latência, chamada HTTP perto de transação e falha do Google no caminho crítico.
- **Leitura dentro da rodada de sync existente**, depois da reconciliação de tarefas, reaproveitando lease, token e revogação. Frescor de até 5 min; `PUT ocupacao` agenda uma rodada na hora. A paginação truncada conta como falha.
- **Cálculo em função pura** (eventos, janela, dias → minutos por dia), no estilo de `DiferencaGoogle`, com `America/Sao_Paulo` e `Clock` fixo nos testes.
- **Desconto no resolver.** `CapacidadeResolvidaResponse` ganha `minutosOcupados` e um método de minutos disponíveis `max(0, horas*60 - ocupados)`, usado nos três consumidores. A consulta só considera conexão `ATIVA` com janela. `horas` não muda, para não quebrar a edição de capacidade. `CalendarioDiaResponse.capacidadeMinutos` passa a ser o disponível e ganha `minutosOcupados`.
- **Subtrair da capacidade declarada** (decisão do usuário). Alternativa: `min(declarada, janela livre)`, menos agressiva quando a capacidade é menor que a janela; trocar é uma linha se o desconto parecer exagerado.
- **Permissão** vem do `scope` devolvido na troca do código, não do que foi pedido (o Google permite desmarcar). Ampliar a permissão exige também `calendar.app.created` no token novo e reaproveita `reativar` (recria o calendário se a conta for outra). Não revogar o token antigo: revogaria o consentimento inteiro.

## Risks / Trade-offs

- [O escopo de leitura pode exigir verificação do app pelo Google; classe do escopo não confirmada na documentação] → conferir no console antes do deploy; é opt-in, quem não ativa não vê a tela.
- [O escopo permite ler títulos, mesmo que o app não peça] → `fields` restrito, nada persistido além de minutos, texto no card.
- [Ocupação velha se o Google ficar fora por muito tempo] → aceito; o desconto volta a atualizar no próximo ciclo.
- [Reconsentir com outra conta Google deixa o calendário antigo órfão na conta anterior] → aceito, raro.
- [`events.list` a cada 5 min por usuário] → uma chamada por rodada no volume atual; muito abaixo da cota.

## Migration Plan

1. Adicionar o escopo na tela de consentimento do Google Cloud.
2. Deploy normal (V43 só acrescenta colunas e tabela; a V41 já é do Slack e a V42 do feed iCal). Conexões existentes seguem sem desconto até o usuário autorizar.
3. Rollback: voltar a imagem; colunas e tabela extras são inofensivas.
