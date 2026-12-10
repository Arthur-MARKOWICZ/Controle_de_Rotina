# Proposal

## Why

Hoje `issues.closed` só muda o status da tarefa vinculada para `FINALIZADA`. Nenhum tempo é registrado, então a tarefa concluída pelo GitHub fica fora das métricas e do XP, ao contrário de uma conclusão manual. Issue #140.

## What Changes

- Ao fechar a issue vinculada, o backend conclui a tarefa creditando o **tempo restante da estimativa** (`duracaoMinutos` menos o já concluído), pelo mesmo caminho da conclusão direta (`ExecucaoService.concluirTarefaDiretoNoBloco`). Tempo, XP e cascata de status se comportam como numa conclusão manual.
- Novo método `TarefaExecucaoAvulsaService.concluirRestante(usuarioId, tarefaId)`: materializa um slot avulso com exatamente o restante, no dia do fechamento em BRT (`Clock` injetado), e conclui. Nunca reusa bloco do plano, para não creditar mais nem menos que o restante.
- `GithubWebhookService.processarIssueFechada` passa a chamar esse método para tarefa folha (ou subtarefa) não bloqueada e com restante > 0.
- Tarefa com filhos, bloqueada por espera ou sem restante: mantém o comportamento atual (só `atualizar(FINALIZADA)`, sem tempo), com resposta 2xx.
- Crédito único: redelivery (`X-GitHub-Delivery`) e tarefa já `FINALIZADA` não duplicam tempo nem XP.

Fora de escopo: `issues.reopened` reabrir a tarefa ou desfazer o tempo; sincronizar título, corpo ou status depois da criação; campo para o usuário escolher o tempo no fechamento.

## Capabilities

### New Capabilities

Nenhuma.

### Modified Capabilities

- `github-sugestao`: o requisito "Issue fechada conclui tarefa vinculada" passa a exigir o crédito do tempo restante da estimativa, uma única vez, no dia do fechamento em BRT.

## Impact

- Backend: `GithubWebhookService`, `TarefaExecucaoAvulsaService` (método novo) e testes de ambos.
- Sem mudança de DTO, endpoint ou enum, então `contract/openapi.json` e o proxy do front não mudam.
- Sem migração de banco.
