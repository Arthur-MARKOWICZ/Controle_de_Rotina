# Spec Delta

## Purpose

Permite aplicar a mesma ação a várias tarefas do usuário autenticado, por lista de ids ou pelo filtro da listagem, com falha parcial e isolamento por item.

## ADDED Requirements

### Requirement: Prévia da exclusão em lote
O sistema SHALL expor `POST /tarefas/lote/previa-exclusao` autenticado. O pedido MUST informar exatamente um de `ids` (1 a 500) ou `filtro`. A resposta MUST devolver `totalAfetadas` com o total distinto de tarefas ativas do usuário e descendentes ativos atingidos em cascata. A prévia MUST NOT alterar tarefas. Pedido inválido MUST responder 400. Token de agente MCP MUST receber 403.

#### Scenario: Contagem com subtarefa ativa
- **WHEN** o usuário pede a prévia de um pai com filha ativa
- **THEN** `totalAfetadas` inclui o pai e a filha

#### Scenario: Isolamento por usuário
- **WHEN** o usuário inclui na prévia o id de uma tarefa de outro usuário
- **THEN** essa tarefa não entra em `totalAfetadas`

#### Scenario: Agente MCP
- **WHEN** o token `origem=MCP` chama a prévia
- **THEN** a API responde 403

### Requirement: Endpoint de lote com ids ou filtro
O sistema SHALL expor `POST /tarefas/lote` autenticado. O pedido MUST informar exatamente um de `ids` (1 a 500) ou `filtro` com os mesmos campos da listagem de tarefas. A seleção MUST restringir-se às tarefas do usuário autenticado. Pedido sem seleção, com os dois modos, com lote vazio, acima de 500, com `ids`/`tagIds` contendo `null` ou com mais de 100 `tagIds` MUST responder 400 sem alterar nada. Token de agente MCP MUST receber 403 em `EXCLUIR` e `RESTAURAR` e MUST NOT alterar as tarefas.

#### Scenario: Lote por ids
- **WHEN** o usuário envia `ids` de duas tarefas suas e uma ação válida
- **THEN** as duas tarefas são alteradas e a resposta lista as aplicadas

#### Scenario: Lote pelo filtro
- **WHEN** o usuário envia o mesmo filtro da listagem, atravessando páginas
- **THEN** a ação vale para todas as tarefas desse filtro do usuário, até o teto de 500

#### Scenario: Sem seleção
- **WHEN** o pedido não traz `ids` nem `filtro`
- **THEN** o sistema responde 400 com ProblemDetail e nada é alterado

#### Scenario: Ids e filtro juntos
- **WHEN** o pedido traz `ids` e `filtro` ao mesmo tempo
- **THEN** o sistema responde 400 e nada é alterado

#### Scenario: Tarefa de outro usuário
- **WHEN** a lista inclui o id de uma tarefa de outra conta
- **THEN** essa tarefa entra em `falhas` com motivo de não encontrada e não é alterada

#### Scenario: Agente MCP não exclui em lote
- **WHEN** um token `origem=MCP` pede `EXCLUIR` ou `RESTAURAR` em `POST /tarefas/lote`
- **THEN** o sistema responde 403 e as tarefas permanecem como estavam

#### Scenario: Agente MCP altera prazo em lote
- **WHEN** um token `origem=MCP` pede `ALTERAR_PRAZO` em lote
- **THEN** as tarefas válidas recebem o prazo

### Requirement: Ações de prazo, projeto e tags
O lote SHALL alterar prazo (data futura ou remoção), projeto (vínculo a projeto ativo do usuário ou remoção), adicionar tags às já existentes e remover tags das já existentes, sem substituir as demais tags. Prazo no passado, projeto arquivado ou de outro usuário e tag de outro usuário MUST falhar só naquele item.

#### Scenario: Definir prazo
- **WHEN** o lote pede um prazo futuro para tarefas válidas
- **THEN** o prazo é gravado e tarefas atrasadas com prazo futuro voltam a pendente

#### Scenario: Remover prazo
- **WHEN** o lote pede remoção de prazo
- **THEN** as tarefas ficam sem prazo

#### Scenario: Prazo no passado
- **WHEN** o prazo pedido está no passado
- **THEN** cada tarefa do lote entra em `falhas` com o motivo de prazo inválido e o prazo anterior permanece

#### Scenario: Vincular projeto
- **WHEN** o lote vincula as tarefas a um projeto ativo do usuário
- **THEN** o projeto é gravado

#### Scenario: Remover projeto
- **WHEN** o lote pede remoção de projeto
- **THEN** as tarefas ficam sem projeto

#### Scenario: Projeto arquivado
- **WHEN** o projeto informado está arquivado
- **THEN** os itens falham com o motivo de projeto arquivado e o vínculo anterior permanece

#### Scenario: Adicionar tags
- **WHEN** o lote adiciona uma tag a tarefas que já têm outras tags
- **THEN** a tag nova entra e as tags anteriores permanecem

#### Scenario: Remover tags
- **WHEN** o lote remove uma tag de tarefas que têm várias tags
- **THEN** só a tag pedida sai e as demais permanecem

#### Scenario: Remover tag de outro usuário
- **WHEN** o lote pede para remover uma tag que não pertence ao usuário
- **THEN** o item entra em `falhas` com motivo de tag não encontrada e as tags da tarefa permanecem

### Requirement: Concluir em lote com a regra de concluir-direto
Concluir em lote SHALL registrar execução e conceder XP com a mesma regra de `POST /tarefas/{id}/concluir-direto`. Se houver bloco aberto no plano aprovado do dia, credita a duração do bloco; senão credita o restante da estimativa. Tarefa bloqueada por espera, com subtarefas ativas, já finalizada, cancelada, excluída ou sem restante MUST falhar só naquele item. A resposta MUST trazer o XP total concedido.

#### Scenario: Concluir tarefas elegíveis
- **WHEN** o lote conclui duas tarefas folha com restante
- **THEN** cada uma registra execução, recebe XP e a resposta soma o XP concedido

#### Scenario: Tarefa bloqueada
- **WHEN** uma tarefa do lote está bloqueada por espera
- **THEN** ela entra em `falhas` e as demais elegíveis são concluídas

#### Scenario: Pai com subtarefas
- **WHEN** o lote tenta concluir uma tarefa com subtarefas ativas
- **THEN** essa tarefa entra em `falhas` e não recebe XP

#### Scenario: Já finalizada
- **WHEN** o lote tenta concluir uma tarefa já finalizada
- **THEN** essa tarefa entra em `falhas` e o XP não é concedido de novo

### Requirement: Excluir e restaurar em lote com cascata
Excluir em lote SHALL fazer soft delete. Restaurar em lote SHALL restaurar tarefas excluídas. Se pai e filhas estiverem no mesmo lote, a cascata MUST NOT gerar falha espúria: o resultado conta cada tarefa efetivamente excluída ou restaurada uma vez. A resposta de exclusão MUST devolver `idsExcluidos` para o Desfazer.

#### Scenario: Excluir várias
- **WHEN** o usuário exclui em lote duas tarefas ativas
- **THEN** as duas ficam excluídas e `idsExcluidos` traz os ids

#### Scenario: Pai e filha juntos
- **WHEN** o lote exclui um pai e uma subtarefa dele
- **THEN** ambos ficam excluídos, a filha não aparece como falha e `idsExcluidos` inclui a cascata

#### Scenario: Restaurar em lote
- **WHEN** o usuário restaura em lote tarefas da visão excluídas
- **THEN** as tarefas voltam ativas

#### Scenario: Restaurar pai e filha juntos
- **WHEN** o lote restaura um pai excluído e uma filha excluída
- **THEN** ambos voltam ativos sem falha espúria

#### Scenario: Excluir tarefa já excluída
- **WHEN** o lote pede exclusão de uma tarefa que já estava excluída antes do pedido
- **THEN** essa tarefa entra em `falhas` e não entra em `idsExcluidos`

#### Scenario: Restaurar tarefa já ativa
- **WHEN** o lote pede restauração de uma tarefa que já está ativa
- **THEN** essa tarefa entra em `falhas` e permanece ativa

### Requirement: Falha parcial e isolamento por item
O lote SHALL aplicar a ação em todas as tarefas válidas e MUST NOT abortar o lote inteiro por um item inválido. Cada item MUST correr isolado: a falha de um MUST NOT desfazer os demais. A resposta MUST trazer `aplicadas` e `falhas` com `id`, `titulo` quando disponível e `motivo` claro.

#### Scenario: Mistura de válidas e inválidas
- **WHEN** o lote mistura uma tarefa válida e uma inexistente
- **THEN** a válida é alterada e a inexistente aparece em `falhas` com id e motivo

#### Scenario: Falha no meio não desfaz o anterior
- **WHEN** o segundo item falha depois do primeiro ter sido aplicado
- **THEN** o primeiro permanece alterado
