# Tasks

## 1. Conclusão do restante (TarefaExecucaoAvulsaService)

- [x] 1.1 Adicionar `concluirRestante(usuarioId, tarefaId)` retornando `Optional<ResultadoConclusao>`: vazio se a tarefa tem filhos, está bloqueada por espera ou não tem restante; senão materializa slot avulso de `restanteMinutos` no dia de hoje em BRT (`Clock`) e chama `concluirTarefaDiretoNoBloco`. Verificar: `mvn test -Dtest=TarefaExecucaoAvulsaServiceTest` passa.
- [x] 1.2 Testes "1+3+3" do método em `TarefaExecucaoAvulsaServiceTest`, com `Clock` fixo (inclusive 01:30 BRT virando o dia em UTC): feliz (60 min inteiros), tempo parcial (só o restante), ignora bloco do plano do dia, vazio para pai / bloqueada / sem restante / tarefa de outro usuário / soft-deleted, e nunca passa da estimativa. Verificar: o teste falha sem a implementação e passa com ela.

## 2. Webhook (GithubWebhookService)

- [x] 2.1 Em `processarIssueFechada`, chamar `concluirRestante` primeiro; se vazio, manter `atualizar(FINALIZADA)` atual com a captura de `TarefaBloqueadaException`. Verificar: `mvn test -Dtest=GithubWebhookServiceTest` passa.
- [x] 2.2 Testes "1+3+3" em `GithubWebhookServiceTest`: feliz (60 min e `FINALIZADA`), tempo parcial prévio, redelivery do mesmo `X-GitHub-Delivery` sem duplicar tempo nem XP, tarefa já `FINALIZADA`, pai sem tempo, subtarefa propagando ao pai, bloqueada por espera, PR, instalação desconhecida, tarefa apagada e tarefa de outro usuário (nada muda, 2xx); e que o estado não mudou nas anomalias. Verificar: cada cenário do spec delta tem ao menos um teste.
- [x] 2.3 Teste de integração (IT) do fluxo completo: webhook assinado, então tarefa `FINALIZADA`, soma de execuções igual à estimativa e XP único após dois envios. Verificar: IT passa com Postgres de teste.

## 3. Spec e gate

- [x] 3.1 Rodar `mvn test` no backend e verificar que o gate JaCoCo passa; subir o limite em `pom.xml` (`jacoco.minimo.*`) se o piso medido aumentou. Confirmar que `ContratoOpenApiIT` continua verde sem regenerar o contrato.

## 4. Correções do verify

- [x] 4.1 IT: pai com uma subtarefa aberta vinculada; fechar a issue da subtarefa deixa a subtarefa `FINALIZADA` com os minutos creditados e o pai `FINALIZADA`. Verificar: o IT passa.
- [x] 4.2 IT: tarefa com 60 min já `CONCLUIDO` e ainda `EM_PROGRESSO` (conclusão manual antes do webhook); o webhook deixa 1 execução, 60 min, um único XP e `FINALIZADA`. Verificar: o IT passa.
- [x] 4.3 ITs de transação: webhook `closed` de tarefa bloqueada por espera e de tarefa pai responde 2xx e a linha de `webhook_delivery` fica gravada (sem `UnexpectedRollbackException`). Verificar: os ITs passam.
- [x] 4.4 Redelivery com o MESMO `X-GitHub-Delivery` em `issues.closed` (IT): segundo envio não credita tempo nem XP. Verificar: o IT passa.
- [x] 4.5 `concluirRestante` e o fallback do webhook ignoram tarefa `CANCELADA` (sem `atualizar(FINALIZADA)`), com testes unitário e IT (status e tempo inalterados). Verificar: os testes passam.
- [x] 4.6 Javadoc em `concluirDireto` apontando para `concluirRestante` (por que são caminhos separados). Verificar: compila.
- [x] 4.7 Rodar `mvn test` completo montando a raiz do repo e confirmar o gate JaCoCo; subir o piso em `pom.xml` só se o novo piso medido (arredondado para baixo) for maior.

## Workflow follow-up

- Após o archive, conferir que `openspec/specs/github-sugestao/spec.md` contém o requisito "Issue fechada credita o tempo restante da estimativa".
