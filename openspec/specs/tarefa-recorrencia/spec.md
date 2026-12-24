# tarefa-recorrencia Specification

## Purpose
Tarefas que se repetem (diária, semanal ou mensal): regra, criação da próxima ocorrência e encerramento da série.

## Requirements

### Requirement: Regra de recorrência em tarefa raiz com prazo
O sistema SHALL permitir definir, alterar e remover em uma tarefa raiz a recorrência `DIARIA`, `SEMANAL` ou `MENSAL` e a opção de copiar subtarefas (padrão: copiar). Recorrência em tarefa sem prazo ou em subtarefa MUST ser recusada com 400 sem alterar nada. Em alteração, campo ausente mantém a regra e `recorrencia: null` a remove.

#### Scenario: Criar tarefa semanal
- **WHEN** o usuário cria uma tarefa com prazo futuro e recorrência `SEMANAL`
- **THEN** a resposta traz a recorrência e a opção de copiar subtarefas

#### Scenario: Recorrência sem prazo
- **WHEN** a recorrência é enviada para tarefa sem prazo
- **THEN** o sistema responde 400 com ProblemDetail identificando o erro e nada é gravado

#### Scenario: Recorrência em subtarefa
- **WHEN** a recorrência é enviada para uma subtarefa
- **THEN** o sistema responde 400 e a subtarefa continua sem regra

#### Scenario: Valor desconhecido
- **WHEN** a alteração envia uma recorrência que não é `DIARIA`, `SEMANAL` nem `MENSAL`
- **THEN** o sistema responde 400 e nada é gravado

#### Scenario: Remover a regra
- **WHEN** o usuário envia `recorrencia: null`
- **THEN** concluir a tarefa depois não cria ocorrência

#### Scenario: Tarefa de outro usuário
- **WHEN** um usuário tenta definir recorrência em tarefa de outro
- **THEN** o sistema responde 404 e a tarefa não muda

### Requirement: Conclusão cria a próxima ocorrência uma única vez
Quando uma tarefa recorrente passa a `FINALIZADA` por qualquer caminho (edição de status, execução ou timer, conclusão direta, todas as subtarefas concluídas, fechamento de issue do GitHub), o sistema SHALL criar, na mesma transação, a próxima ocorrência `PENDENTE`. Cada ocorrência MUST gerar no máximo uma sucessora, mesmo com reabertura, repetição ou concorrência.

#### Scenario: Concluir pelo timer
- **WHEN** o tempo concluído atinge a duração de uma tarefa recorrente
- **THEN** existe uma nova ocorrência pendente

#### Scenario: Concluir, reabrir e concluir de novo
- **WHEN** a mesma ocorrência é concluída duas vezes
- **THEN** existe uma única sucessora e a segunda conclusão não falha

#### Scenario: Conclusões concorrentes
- **WHEN** duas requisições concluem a mesma ocorrência ao mesmo tempo
- **THEN** existe uma única sucessora

#### Scenario: Sucessora excluída
- **WHEN** a sucessora foi excluída e a ocorrência anterior é concluída de novo
- **THEN** nenhuma outra ocorrência é criada

#### Scenario: Conclusão recusada
- **WHEN** a conclusão é recusada porque a tarefa está bloqueada por espera
- **THEN** nenhuma ocorrência é criada

### Requirement: Prazo pelo calendário
O prazo da sucessora SHALL ser o prazo anterior avançado em períodos inteiros (dia, semana ou mês), no horário de `America/Sao_Paulo`, até ficar no futuro, avançando ao menos um período. Na recorrência mensal o dia do mês original MUST ser preservado, usando o último dia quando o mês é mais curto.

#### Scenario: Conclusão atrasada
- **WHEN** uma tarefa semanal com prazo numa sexta é concluída na terça seguinte
- **THEN** o prazo da sucessora é a sexta seguinte à conclusão, no mesmo horário

#### Scenario: Conclusão antecipada
- **WHEN** a tarefa é concluída antes do prazo
- **THEN** o prazo da sucessora é o prazo atual mais um período

#### Scenario: Virada de mês
- **WHEN** uma tarefa mensal com prazo em 31/01 é concluída em janeiro e a sucessora é concluída em fevereiro
- **THEN** os prazos seguintes são o último dia de fevereiro e depois 31/03

#### Scenario: Virada de ano
- **WHEN** uma tarefa diária com prazo em 31/12 às 23:30 é concluída nesse dia
- **THEN** o prazo da sucessora é 01/01 do ano seguinte às 23:30

### Requirement: Conteúdo da próxima ocorrência
A sucessora SHALL copiar título, descrição, prioridade, duração, projeto (se não arquivado), tags e a regra. MUST NOT copiar objetivos, esperas, vínculo de issue, execuções nem XP. Se a opção de copiar subtarefas estiver ligada, SHALL recriar como pendentes, sem prazo e na mesma ordem, todas as subtarefas não excluídas.

#### Scenario: Copiando subtarefas
- **WHEN** a opção está ligada e a tarefa concluída tem duas subtarefas
- **THEN** a sucessora tem duas subtarefas pendentes e a duração da mãe é a soma delas

#### Scenario: Sem copiar subtarefas
- **WHEN** a opção está desligada
- **THEN** a sucessora não tem subtarefas

#### Scenario: Tags trocadas na conclusão da última subtarefa
- **WHEN** o mesmo pedido finaliza a última subtarefa e troca as tags dela
- **THEN** a cópia da subtarefa tem as tags novas

#### Scenario: Projeto arquivado
- **WHEN** o projeto da tarefa foi arquivado antes da conclusão
- **THEN** a sucessora é criada sem projeto

### Requirement: Efeitos da criação da próxima ocorrência
A criação SHALL ter os mesmos efeitos de uma tarefa criada manualmente (entrada no planejamento e issue automática do projeto; conclusão feita por agente MCP não cria issue). Projeto, tags e subtarefas copiados SHALL refletir o estado final do pedido que concluiu a ocorrência.

#### Scenario: Agente conclui
- **WHEN** um agente MCP conclui uma ocorrência de projeto com issue automática
- **THEN** a sucessora e as subtarefas são criadas sem issue

### Requirement: Cancelamento e exclusão
Cancelar uma ocorrência SHALL encerrar a repetição, removendo a regra dela, salvo quando a requisição pedir explicitamente a próxima ocorrência, caso em que a sucessora é criada pelas mesmas regras e a ocorrência fica `CANCELADA`, sem XP. O pedido de próxima ocorrência sem cancelamento de tarefa recorrente MUST ser recusado com 400. Excluir a ocorrência MUST NOT criar sucessora.

#### Scenario: Encerrar ao cancelar
- **WHEN** a tarefa recorrente é cancelada sem pedir a próxima
- **THEN** nenhuma ocorrência é criada e a tarefa fica sem regra

#### Scenario: Reabrir ou concluir depois de encerrar
- **WHEN** a ocorrência encerrada é reaberta e concluída, ou uma execução aberta dela é concluída
- **THEN** nenhuma ocorrência é criada

#### Scenario: Pular para a próxima
- **WHEN** a tarefa é cancelada pedindo a próxima
- **THEN** a sucessora é criada e a ocorrência fica cancelada

#### Scenario: Pedido sem cancelamento
- **WHEN** a próxima ocorrência é pedida sem status `CANCELADA` ou em tarefa sem recorrência
- **THEN** o sistema responde 400 e nada muda

#### Scenario: Excluir
- **WHEN** a ocorrência é excluída
- **THEN** nenhuma ocorrência é criada
