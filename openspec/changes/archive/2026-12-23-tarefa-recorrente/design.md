## Context

`Tarefa` não tem noção de repetição. Uma tarefa vira `FINALIZADA` em quatro pontos: `TarefaService.atualizar` (também usado pelo webhook do GitHub), `TarefaHierarquia` (pai finalizado pelas filhas), `ExecucaoService.atualizarTarefaAposConcluir` e `ExecucaoService.finalizarPaiSeTodosFilhosFinalizados`. A hierarquia não chama `save` (dirty checking). `TarefaCriadaEvent` dispara a issue automática.

## Goals / Non-Goals

**Goals:** criar a sucessora na mesma transação da conclusão, no máximo uma por ocorrência, com datas corretas em BRT.

**Non-Goals:** entidade de série, job de geração, ocorrências futuras antecipadas, intervalos customizados, configuração em mobile/MCP/quick-add.

## Decisions

- **Colunas em `tarefa`, sem tabela de regra**: `recorrencia` (varchar, nula), `recorrencia_copiar_subtarefas` (boolean), `recorrencia_dia_mes` (dia âncora do mensal) e `recorrencia_anterior_id` (FK para a ocorrência que a gerou) com índice único. A regra vive na ocorrência e é copiada adiante; não há "série" para administrar. O dia âncora é redefinido quando o usuário muda o prazo ou a regra.
- **Um `TarefaRecorrenciaService.gerarProxima(tarefa)`** chamado pelos quatro pontos e pelo "pular". Ele faz: ignora sem regra ou subtarefa; trava a linha de origem (`PESSIMISTIC_WRITE`); sai se já existe tarefa com `recorrencia_anterior_id = origem` (inclusive soft-deleted); cria a sucessora e filhas; vincula tags; chama o gerador de proposta e publica `TarefaCriadaEvent`/`TarefaAlteradaEvent`. O `TarefaCriadaEvent` passa por `TarefaCriadaEvent.publicar`, o mesmo guard da criação manual: sessão de agente MCP não gera issue.
- **Cascata por último no PATCH**: em `TarefaService.atualizar` a cascata de status roda depois de projeto e tags, para que a cópia disparada pela última subtarefa leve o estado final do pedido. O índice único é a rede de segurança.
  - Alternativa descartada: evento JPA/`@TransactionalEventListener`. A hierarquia não salva via repositório e um listener pós-commit perderia a atomicidade.
  - Não reutilizar `TarefaService.criar`: criaria ciclo de dependência com a hierarquia e aceita entrada de usuário que aqui não existe.
- **Data**: converter o prazo para `ZonedDateTime` BRT; avançar n períodos (n ≥ 1) até ser posterior a `clock.instant()`, sempre somando a partir do prazo de origem; no mensal, `min(diaAncora, tamanhoDoMês)`.
- **API**: `recorrencia` e `recorrenciaCopiarSubtarefas` em criar, atualizar e responder; `proximaOcorrencia: boolean` só na atualização, válido apenas com `status=CANCELADA`. `recorrencia` segue o padrão `projetoIdPresente` do deserializador para distinguir ausente de `null`. Padrão ao cancelar (mobile, MCP): encerra. Cancelar sem `proximaOcorrencia` apaga a regra da ocorrência (mesmo que o pedido reenvie `recorrencia`), para que reabrir ou concluir uma execução aberta não retome a série. O webhook do GitHub não cancela.
- **Web em edição**: prazo igual ao salvo não é validado nem enviado, para que uma recorrente vencida possa ser salva, encerrada ou pulada sem deslocar a base da série. Valor de enum desconhecido no PATCH responde 400.

## Risks / Trade-offs

- [Concluiu cedo: a próxima já aparece e o planner pode agendá-la antes] → aceito; data de início fica fora do escopo.
- [Projeto com issue automática ganha uma issue por ocorrência] → é o comportamento de qualquer tarefa criada; desligável no projeto.
- [Caminho de conclusão novo esquecer a chamada] → um teste por caminho.
- [Subtarefa cancelada volta como pendente na cópia] → é checklist; o usuário exclui a que não quiser.
- [PRs 275 e 276 abertos podem tomar o número da migração ou regenerar o contrato] → usar o próximo número livre no apply e regenerar o contrato após rebase.

## Migration Plan

Migração só adiciona colunas anuláveis/com default; rollback do app continua lendo a tabela.
