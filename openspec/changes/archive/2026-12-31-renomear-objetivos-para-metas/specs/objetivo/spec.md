# Spec Delta

## MODIFIED Requirements

### Requirement: Objetivo pertence ao usuário
Toda operação sobre um objetivo específico MUST considerar apenas objetivos do usuário autenticado. Objetivo inexistente ou de outro usuário MUST responder 404 com `title` "Meta não encontrada", sem alterar nenhum dado.

#### Scenario: Acessar objetivo de outro usuário
- **GIVEN** um objetivo do usuário B
- **WHEN** o usuário A tenta detalhar, editar, concluir, arquivar ou reabrir esse objetivo
- **THEN** recebe 404 com `title` "Meta não encontrada"
- **AND** o objetivo de B permanece inalterado

#### Scenario: Listagem não mostra objetivos de outros usuários
- **GIVEN** objetivos ativos dos usuários A e B
- **WHEN** o usuário A lista objetivos
- **THEN** recebe apenas os objetivos de A

### Requirement: Concluir objetivo
O sistema MUST concluir um objetivo somente por ação explícita do usuário e somente a partir de `ATIVO`, mudando para `CONCLUIDO` e preenchendo `concluidoEm` com o instante atual. O objetivo MUST NÃO ser concluído automaticamente.

#### Scenario: Concluir objetivo ativo
- **GIVEN** um objetivo `ATIVO`
- **WHEN** o usuário conclui o objetivo
- **THEN** recebe 200 com `status` `CONCLUIDO` e `concluidoEm` igual ao instante atual

#### Scenario: Concluir objetivo já concluído
- **GIVEN** um objetivo `CONCLUIDO`
- **WHEN** o usuário conclui novamente
- **THEN** recebe 409 com `title` "Meta já concluída"
- **AND** `concluidoEm` permanece o original

#### Scenario: Concluir objetivo arquivado
- **GIVEN** um objetivo `ARQUIVADO`
- **WHEN** o usuário tenta concluir
- **THEN** recebe 409 com `title` "Meta arquivada"
- **AND** o objetivo permanece `ARQUIVADO`, com as datas inalteradas

### Requirement: Arquivar objetivo
O sistema MUST arquivar um objetivo `ATIVO` ou `CONCLUIDO`, mudando para `ARQUIVADO` e preenchendo `arquivadoEm` com o instante atual. Ao arquivar um objetivo `CONCLUIDO`, `concluidoEm` MUST ser mantido.

#### Scenario: Arquivar objetivo ativo
- **GIVEN** um objetivo `ATIVO`
- **WHEN** o usuário arquiva
- **THEN** recebe 200 com `status` `ARQUIVADO`, `arquivadoEm` preenchido e `concluidoEm` nulo

#### Scenario: Arquivar objetivo concluído mantém data de conclusão
- **GIVEN** um objetivo `CONCLUIDO` com `concluidoEm` definido
- **WHEN** o usuário arquiva
- **THEN** recebe 200 com `status` `ARQUIVADO`, `arquivadoEm` preenchido e o mesmo `concluidoEm`

#### Scenario: Arquivar objetivo já arquivado
- **GIVEN** um objetivo `ARQUIVADO`
- **WHEN** o usuário arquiva novamente
- **THEN** recebe 409 com `title` "Meta já arquivada"
- **AND** `arquivadoEm` permanece o original

### Requirement: Reabrir objetivo
O sistema MUST reabrir um objetivo `CONCLUIDO` ou `ARQUIVADO`, mudando sempre para `ATIVO` e limpando `concluidoEm` e `arquivadoEm`. Reabrir um objetivo `ATIVO` MUST responder 409 com `title` "Meta já ativa".

#### Scenario: Reabrir objetivo concluído
- **GIVEN** um objetivo `CONCLUIDO`
- **WHEN** o usuário reabre
- **THEN** recebe 200 com `status` `ATIVO` e `concluidoEm` nulo

#### Scenario: Reabrir objetivo concluído e depois arquivado
- **GIVEN** um objetivo `ARQUIVADO` com `concluidoEm` e `arquivadoEm` definidos
- **WHEN** o usuário reabre
- **THEN** recebe 200 com `status` `ATIVO`, `concluidoEm` e `arquivadoEm` nulos

#### Scenario: Reabrir objetivo ativo
- **GIVEN** um objetivo `ATIVO`
- **WHEN** o usuário reabre
- **THEN** recebe 409 com `title` "Meta já ativa"

### Requirement: Vínculo novo só em objetivo ativo
Incluir no conjunto um objetivo que ainda não estava ligado ao item MUST ser aceito somente se o objetivo estiver `ATIVO`. Objetivo `CONCLUIDO` ou `ARQUIVADO` ainda não ligado MUST responder 409 com `title` "Meta não está ativa", sem alterar vínculos. Objetivo já ligado MUST ser aceito de novo no conjunto mesmo depois de concluído ou arquivado. Remover um vínculo MUST ser permitido em qualquer status do objetivo.

#### Scenario: Ligar a objetivo ativo
- **GIVEN** um objetivo `ATIVO` do usuário
- **WHEN** cria uma tarefa raiz com esse id em `objetivoIds`
- **THEN** recebe 201 com o objetivo em `objetivos`

#### Scenario: Ligar a objetivo concluído rejeitado
- **GIVEN** um objetivo `CONCLUIDO` e uma tarefa sem vínculos
- **WHEN** envia PATCH da tarefa com esse id em `objetivoIds`
- **THEN** recebe 409 com `title` "Meta não está ativa"
- **AND** a tarefa permanece sem vínculos

#### Scenario: Reenviar objetivo já ligado depois de concluído
- **GIVEN** uma tarefa ligada a um objetivo que foi concluído depois do vínculo
- **WHEN** envia PATCH com o mesmo `objetivoIds` e um `titulo` novo
- **THEN** recebe 200, o título muda e o vínculo permanece

#### Scenario: Desvincular de objetivo arquivado
- **GIVEN** um projeto ligado a um objetivo `ARQUIVADO`
- **WHEN** envia PATCH com `objetivoIds: []`
- **THEN** recebe 200 e `objetivos` vazio

### Requirement: Objetivo de outro usuário no vínculo
Id de objetivo inexistente ou de outro usuário em `objetivoIds` MUST responder 404 com `title` "Meta não encontrada", sem criar nem alterar vínculos.

#### Scenario: Objetivo de outro usuário
- **GIVEN** um objetivo do usuário B
- **WHEN** o usuário A cria uma tarefa com esse id em `objetivoIds`
- **THEN** recebe 404 com `title` "Meta não encontrada"
- **AND** nenhuma tarefa nem vínculo é persistido

### Requirement: Subtarefa não recebe vínculo direto
Create ou PATCH de subtarefa com `objetivoIds` contendo algum id MUST ser rejeitado com 400 e `title` "Subtarefa não pode ser vinculada a uma meta", sem criar vínculo. Ausência do campo ou lista vazia MUST ser aceita. Herança via projeto MUST NÃO incluir subtarefas.

#### Scenario: Criar subtarefa com objetivoIds
- **GIVEN** uma tarefa raiz e um objetivo ativo
- **WHEN** cria uma subtarefa com esse objetivo em `objetivoIds`
- **THEN** recebe 400 com `title` "Subtarefa não pode ser vinculada a uma meta"
- **AND** nenhum vínculo é persistido

#### Scenario: Subtarefa sem o campo
- **WHEN** cria uma subtarefa sem `objetivoIds`
- **THEN** a subtarefa é criada
- **AND** `objetivos` é lista vazia

### Requirement: Listagem de itens do objetivo
`GET /objetivos/{id}/itens` MUST devolver `{ tarefas, habitos, projetos }` com os itens diretos e as tarefas raiz herdadas, cada um com origem `DIRETO` ou `VIA_PROJETO`. A resposta MUST NÃO ser paginada. Grupo sem itens MUST ser lista vazia. Objetivo inexistente ou de outro usuário MUST responder 404 com `title` "Meta não encontrada". Item com soft delete MUST NÃO aparecer; o vínculo MUST permanecer no banco.

#### Scenario: Objetivo com os três tipos
- **GIVEN** um objetivo ligado a uma tarefa raiz, um hábito e um projeto
- **WHEN** o dono lista os itens
- **THEN** recebe 200 com a tarefa em `tarefas` (DIRETO), o hábito em `habitos` (DIRETO) e o projeto em `projetos` (DIRETO)

#### Scenario: Objetivo sem itens
- **GIVEN** um objetivo do usuário sem vínculos
- **WHEN** lista os itens
- **THEN** recebe 200 com `tarefas`, `habitos` e `projetos` vazios

#### Scenario: Soft delete some da lista
- **GIVEN** uma tarefa raiz ligada a um objetivo e depois soft-deletada
- **WHEN** lista os itens do objetivo
- **THEN** a tarefa não aparece
- **AND** restaurar a tarefa a faz reaparecer como DIRETO

#### Scenario: Objetivo de outro usuário
- **GIVEN** um objetivo do usuário B
- **WHEN** o usuário A lista os itens
- **THEN** recebe 404 com `title` "Meta não encontrada"
