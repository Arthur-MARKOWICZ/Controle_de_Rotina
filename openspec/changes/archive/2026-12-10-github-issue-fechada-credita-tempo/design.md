# Design

## Context

`GithubWebhookService.processarIssueFechada` localiza a tarefa e chama `tarefaService.atualizar(FINALIZADA)`, que só muda status. O webhook inteiro roda em uma `@Transactional` que registra o `X-GitHub-Delivery` na mesma transação (`registrarSeNovo`). Ver `proposal.md` para a motivação.

A conclusão direta existente (`TarefaExecucaoAvulsaService.concluirDireto`) tem dois desvios para este caso:

- Com bloco aberto no plano aprovado do dia, credita a duração do bloco e ignora os minutos pedidos. Pode deixar a tarefa `EM_PROGRESSO` (bloco menor que o restante) ou passar da estimativa (bloco maior).
- Lança `TarefaNaoElegivelException` para tarefa com filhos, e `exigirDuracaoValida` lança `DuracaoSessaoInvalidaException` quando não há restante.

`ExecucaoService.concluirTarefaDiretoNoBloco` já resolve soma de tempo, `FINALIZADA` quando o total alcança a estimativa, cascata para o pai e XP idempotente por `execucao.id`.

## Goals / Non-Goals

**Goals:**
- Creditar exatamente o restante da estimativa, uma vez, pelo caminho de conclusão direta existente.
- Manter 2xx e o comportamento atual (só status) nos casos em que não há tempo a creditar.

**Non-Goals:**
- Reutilizar blocos do plano aprovado.
- Qualquer mudança de contrato (DTO, endpoint, enum) ou de banco.

## Decisions

**1. Método novo `TarefaExecucaoAvulsaService.concluirRestante(usuarioId, tarefaId)`, sempre com slot avulso.**
Calcula `restante = slotAvulsoService.restanteMinutos(...)`, materializa um slot avulso de `restante` minutos no dia `LocalDate.now(clock.withZone(PeriodoBRT.ZONE))` e chama `concluirTarefaDiretoNoBloco`. Garante os critérios de tempo exato e teto da estimativa.
Alternativa descartada: reusar `concluirDireto`. Menos código, mas herda os dois desvios do bloco do plano e exigiria forçar `FINALIZADA` depois, separando tempo de status.

**2. Elegibilidade sem exceção de controle de fluxo.**
`concluirRestante` retorna `Optional<ResultadoConclusao>`, vazio quando a tarefa tem filhos, está bloqueada por espera ou não tem restante. Quem chama, o webhook, cai no `atualizar(FINALIZADA)` de hoje nesses casos.
Motivo: o webhook roda numa transação única com o registro do delivery. Uma exceção de um método `@Transactional` interno, mesmo capturada, marca a transação como rollback-only e faria o commit falhar com `UnexpectedRollbackException`, desfazendo também o delivery. Verificar antes evita isso. A captura atual de `TarefaBloqueadaException` do `atualizar` permanece.

**3. Crédito e delivery na mesma transação.**
Se a conclusão falhar, o delivery é desfeito e o GitHub pode reentregar, sem perder nem duplicar tempo. A duplicata vem coberta por três camadas: `registrarSeNovo` (mesmo delivery), early return para tarefa já `FINALIZADA`, e XP por `execucao.id`.

**4. Dia do crédito.**
Data de fechamento em BRT via `Clock` injetado, não `issue.closed_at` nem o dia planejado da tarefa. O dia planejado pode já ter passado, e o instante de processamento é testável com `Clock` fixo.

**5. Tarefa `CANCELADA` não é reaberta pelo webhook.**
Hoje o fallback `atualizar(FINALIZADA)` ressuscitaria uma tarefa cancelada. Passa a ser no-op (2xx, nada muda), alinhado a "sem efeito quando não há o que concluir". É uma mudança de comportamento deliberada: fechar a issue não deve desfazer um cancelamento do usuário.

**6. Tarefa sem estimativa.**
`Tarefa.duracaoMinutos` é `int` não nulo, então "sem duração" vira restante 0: `concluirRestante` devolve vazio e a tarefa só finaliza, sem tempo. Decisão registrada aqui; a issue 140 não é alterada.

## Risks / Trade-offs

- [Bloco do plano de hoje fica aberto para uma tarefa já concluída] → Aceito. O bloco aparece como concluído por tempo e a tarefa já está `FINALIZADA`; o usuário concluiu fora do plano.
- [Corrida: usuário conclui manualmente ao mesmo tempo que o webhook] → A soma de tempo é recalculada dentro da transação e o restante vira 0, então a segunda conclusão cai em "sem restante" e só garante `FINALIZADA`. Cobrir com teste.
- [Webhook atrasado credita no dia errado] → Aceito: o dia é o do processamento, que é a data do fechamento na prática.
