# objetivo Specification

## Purpose

Permite ao usuário registrar o que quer alcançar (objetivos com título, descrição e prazo opcionais) e controlar explicitamente seu ciclo de vida: ativo, concluído, arquivado e reaberto.

## Requirements

### Requirement: Cadastro de objetivo
O sistema MUST permitir ao usuário autenticado criar um objetivo com `titulo` (obrigatório, 1 a 80 caracteres após trim), `descricao` opcional (até 500), `inicio` e `prazo` opcionais (datas sem horário). Todo objetivo criado MUST nascer com `status` `ATIVO` e com `concluidoEm` e `arquivadoEm` nulos.

#### Scenario: Criar objetivo só com título
- **GIVEN** o usuário autenticado
- **WHEN** cria um objetivo com `titulo` "Perder 5 kg"
- **THEN** recebe 201 com o objetivo, `status` `ATIVO`, `inicio`, `prazo`, `descricao`, `concluidoEm` e `arquivadoEm` nulos

#### Scenario: Título ausente ou em branco
- **WHEN** cria um objetivo sem `titulo` ou com `titulo` só de espaços
- **THEN** recebe 400 com `title` "Dados inválidos" e erro na propriedade `titulo`
- **AND** nenhum objetivo é persistido

#### Scenario: Título ou descrição acima do limite
- **WHEN** cria um objetivo com `titulo` de 81 caracteres ou `descricao` de 501 caracteres
- **THEN** recebe 400 com `title` "Dados inválidos" e erro na propriedade excedida
- **AND** nenhum objetivo é persistido

#### Scenario: Prazo em formato inválido
- **WHEN** cria um objetivo com `prazo` "31/12/2026"
- **THEN** recebe 400 com `title` "Requisição inválida"
- **AND** nenhum objetivo é persistido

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

### Requirement: Prazo não pode estar no passado
Um `prazo` anterior à data de hoje no fuso `America/Sao_Paulo` MUST ser rejeitado com 400 e `title` "Prazo inválido" na criação. Na edição, a rejeição MUST ocorrer apenas quando o `prazo` enviado é diferente do prazo atual. Prazo igual a hoje MUST ser aceito.

#### Scenario: Prazo de hoje aceito
- **GIVEN** hoje é 17/11/2026 em BRT
- **WHEN** cria um objetivo com `prazo` 2026-11-17
- **THEN** recebe 201 com `prazo` 2026-11-17

#### Scenario: Prazo de ontem rejeitado na criação
- **GIVEN** hoje é 17/11/2026 em BRT
- **WHEN** cria um objetivo com `prazo` 2026-11-16
- **THEN** recebe 400 com `title` "Prazo inválido"
- **AND** nenhum objetivo é persistido

#### Scenario: Virada do dia em BRT
- **GIVEN** o instante atual é 2026-11-18T02:30Z (ainda 17/11 23:30 em BRT)
- **WHEN** cria um objetivo com `prazo` 2026-11-17
- **THEN** recebe 201

#### Scenario: Reenviar prazo vencido sem alterá-lo
- **GIVEN** um objetivo com `prazo` 2026-11-30 e hoje é 05/12/2026 em BRT
- **WHEN** edita o objetivo enviando `titulo` novo e `prazo` 2026-11-30
- **THEN** recebe 200 com o novo título e o mesmo prazo

#### Scenario: Trocar para outro prazo no passado
- **GIVEN** um objetivo com `prazo` 2026-11-30 e hoje é 05/12/2026 em BRT
- **WHEN** edita o objetivo enviando `prazo` 2026-12-01
- **THEN** recebe 400 com `title` "Prazo inválido"
- **AND** o objetivo mantém `prazo` 2026-11-30

### Requirement: Edição parcial em qualquer status
O sistema MUST permitir editar `titulo`, `descricao`, `inicio` e `prazo` de objetivo do usuário em qualquer `status`, sem alterar `status`, `concluidoEm` ou `arquivadoEm`. Campo ausente no corpo MUST manter o valor atual. `inicio` ou `prazo` com `null` explícito MUST remover a data. `descricao` em branco MUST remover a descrição.

#### Scenario: Editar só o título
- **GIVEN** um objetivo com `descricao` e `prazo` definidos
- **WHEN** edita enviando apenas `titulo`
- **THEN** recebe 200 com o novo título e `descricao` e `prazo` inalterados

#### Scenario: Remover prazo com null explícito
- **GIVEN** um objetivo com `prazo` definido
- **WHEN** edita enviando `prazo: null`
- **THEN** recebe 200 com `prazo` nulo

#### Scenario: Editar objetivo concluído
- **GIVEN** um objetivo `CONCLUIDO` com `concluidoEm` definido
- **WHEN** edita o `titulo`
- **THEN** recebe 200 com o novo título
- **AND** `status` e `concluidoEm` permanecem iguais

#### Scenario: Título em branco na edição
- **WHEN** edita enviando `titulo` só de espaços
- **THEN** recebe 400 com `title` "Dados inválidos" e erro na propriedade `titulo`
- **AND** o objetivo permanece inalterado

#### Scenario: Remover início com null explícito
- **GIVEN** um objetivo com `inicio` e `prazo` definidos
- **WHEN** edita enviando `inicio: null`
- **THEN** recebe 200 com `inicio` nulo e o mesmo `prazo`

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

### Requirement: Listagem paginada por status
O sistema MUST listar objetivos do usuário em formato paginado (`content` + `page`), filtrando por um ou mais `status` informados (parâmetro repetido) e usando `ATIVO` quando ausente. Sem ordenação informada pelo cliente, a ordem MUST ser: `ATIVO` por `prazo` crescente com objetivos sem prazo no fim e, em empate, criação mais antiga primeiro; status encerrados (`CONCLUIDO`, `ARQUIVADO` ou os dois) pela data de encerramento decrescente e, em empate, criação mais recente primeiro. A data de encerramento MUST ser `concluidoEm` quando existir e `arquivadoEm` caso contrário.

#### Scenario: Padrão lista só ativos
- **GIVEN** objetivos do usuário em `ATIVO`, `CONCLUIDO` e `ARQUIVADO`
- **WHEN** lista sem informar `status`
- **THEN** recebe apenas os objetivos `ATIVO`

#### Scenario: Ativos ordenados por prazo com sem prazo no fim
- **GIVEN** objetivos ativos com prazos 31/12, 20/11 e um sem prazo
- **WHEN** lista sem ordenação
- **THEN** recebe na ordem: 20/11, 31/12, sem prazo

#### Scenario: Concluídos mais recentes primeiro
- **GIVEN** dois objetivos concluídos em dias diferentes
- **WHEN** lista com `status` `CONCLUIDO`
- **THEN** o concluído mais recentemente vem primeiro

#### Scenario: Encerrados juntos pela data de encerramento
- **GIVEN** um objetivo concluído em 10/11, um arquivado direto de ativo em 15/11 e um concluído em 05/11 e arquivado em 20/11
- **WHEN** lista com `status` `CONCLUIDO` e `status` `ARQUIVADO`
- **THEN** recebe na ordem: arquivado em 15/11, concluído em 10/11, concluído em 05/11
- **AND** nenhum objetivo `ATIVO` aparece

#### Scenario: Arquivado que já foi concluído ordena pela conclusão
- **GIVEN** um objetivo concluído em 05/11 e arquivado em 20/11, e outro arquivado direto de ativo em 12/11
- **WHEN** lista com `status` `ARQUIVADO`
- **THEN** o arquivado direto em 12/11 vem primeiro

#### Scenario: Status repetido igual
- **WHEN** lista com `status` `CONCLUIDO` duas vezes
- **THEN** recebe o mesmo resultado de um único `status` `CONCLUIDO`

#### Scenario: Ativo junto com encerrado
- **WHEN** lista com `status` `ATIVO` e `status` `CONCLUIDO`
- **THEN** recebe 400 com `title` "Combinação de status inválida"

#### Scenario: Lista vazia
- **GIVEN** o usuário não tem objetivos arquivados
- **WHEN** lista com `status` `ARQUIVADO`
- **THEN** recebe 200 com `content` vazio e `page.totalElements` 0

#### Scenario: Status inválido
- **WHEN** lista com `status` `PAUSADO`
- **THEN** recebe 400 com `title` "Parâmetro inválido"

#### Scenario: Encerrados de outro usuário não aparecem
- **GIVEN** outro usuário com objetivos concluídos e arquivados
- **WHEN** o usuário lista com `status` `CONCLUIDO` e `status` `ARQUIVADO`
- **THEN** recebe apenas os próprios objetivos

### Requirement: Vínculo N:N a partir do item
O sistema MUST permitir associar zero ou mais objetivos a cada tarefa raiz, hábito e projeto do usuário pelo campo `objetivoIds` no create e no PATCH. Presença do campo MUST substituir o conjunto; lista vazia MUST limpar; ausência MUST manter. Ids repetidos no array MUST contar uma vez.

#### Scenario: Criar tarefa com dois objetivos
- **GIVEN** dois objetivos ativos do usuário
- **WHEN** cria uma tarefa raiz com os dois ids em `objetivoIds`
- **THEN** recebe 201 e `objetivos` contém exatamente esses dois (id, titulo, status)

#### Scenario: PATCH substitui o conjunto
- **GIVEN** uma tarefa ligada aos objetivos A e B
- **WHEN** envia PATCH com `objetivoIds: [B]`
- **THEN** a tarefa fica ligada só a B
- **AND** A deixa de listar essa tarefa como direta

#### Scenario: PATCH sem o campo mantém vínculos
- **GIVEN** uma tarefa ligada a um objetivo
- **WHEN** envia PATCH só com `titulo`
- **THEN** o vínculo permanece

#### Scenario: Lista vazia limpa
- **GIVEN** um hábito ligado a um objetivo
- **WHEN** envia PATCH com `objetivoIds: []`
- **THEN** `objetivos` volta vazio

#### Scenario: Ids repetidos são idempotentes
- **GIVEN** um objetivo ativo
- **WHEN** cria um projeto com `objetivoIds` contendo o mesmo id duas vezes
- **THEN** persiste um único vínculo
- **AND** enviar de novo o mesmo conjunto não cria outra linha

### Requirement: Respostas trazem só vínculos diretos
Create, detalhe, listagem e update de tarefa, hábito e projeto MUST incluir `objetivos` com `id`, `titulo` e `status` de cada vínculo **direto**, lista vazia quando não houver. Objetivos herdados via projeto MUST NÃO aparecer nesse campo.

#### Scenario: Listagem de tarefas traz objetivos diretos
- **GIVEN** uma tarefa ligada direto ao objetivo A e cujo projeto está ligado ao objetivo B
- **WHEN** o usuário lista tarefas
- **THEN** essa tarefa traz só A em `objetivos`

#### Scenario: Item sem vínculo
- **GIVEN** um hábito sem objetivos
- **WHEN** o usuário busca o hábito
- **THEN** `objetivos` é uma lista vazia

### Requirement: Vínculo novo só em objetivo ativo
Incluir no conjunto um objetivo que ainda não estava ligado ao item MUST ser aceito somente se o objetivo estiver `ATIVO`. Objetivo `CONCLUIDO` ou `ARQUIVADO` ainda não ligado MUST responder 409 com `title` "Meta não está ativa", sem alterar vínculos. Objetivo já ligado MUST ser aceito de novo no conjunto mesmo depois de concluído ou arquivado. Remover um vínculo MUST ser permitido em qualquer status do objetivo, exceto o do hábito que é a fonte do alvo.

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

### Requirement: Herança via projeto na leitura
Uma tarefa raiz MUST contar para os objetivos ligados ao seu projeto, além dos ligados direto a ela. Se a mesma tarefa chegar ao mesmo objetivo pelos dois caminhos, MUST aparecer uma vez com origem `DIRETO`. Hábitos MUST NÃO herdar objetivos de projeto.

#### Scenario: Tarefa do projeto entra como VIA_PROJETO
- **GIVEN** o projeto P ligado ao objetivo O e uma tarefa raiz em P sem vínculo direto
- **WHEN** lista os itens de O
- **THEN** a tarefa aparece em `tarefas` com origem `VIA_PROJETO`

#### Scenario: Direto ganha da herança
- **GIVEN** a mesma tarefa raiz ligada direto a O e pertencente a um projeto também ligado a O
- **WHEN** lista os itens de O
- **THEN** a tarefa aparece uma vez com origem `DIRETO`

#### Scenario: Hábito não herda do projeto
- **GIVEN** um projeto ligado a O e um hábito sem vínculo direto
- **WHEN** lista os itens de O
- **THEN** o hábito não aparece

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

### Requirement: Encerrar objetivo não remove vínculos
Concluir ou arquivar um objetivo MUST NÃO apagar as linhas de vínculo. Reabrir MUST NÃO alterar o conjunto. Listar itens de objetivo concluído ou arquivado MUST continuar devolvendo os itens.

#### Scenario: Arquivar mantém os itens
- **GIVEN** um objetivo ativo ligado a uma tarefa raiz
- **WHEN** o usuário arquiva o objetivo e lista os itens
- **THEN** a tarefa continua em `tarefas` com origem `DIRETO`

### Requirement: Progresso na leitura de objetivos
`GET /objetivos` e `GET /objetivos/{id}` MUST incluir `progresso`. Com `minutosTotais` maior que zero, o valor MUST ser um objeto com `percentual` (inteiro 0 a 100), `minutosConcluidos` e `minutosTotais`. O percentual MUST ser o piso de `100 * minutosConcluidos / minutosTotais`, no máximo 100. O cálculo MUST ocorrer na leitura, sem persistir o resultado.

#### Scenario: Tarefa finalizada e tarefa pendente
- **GIVEN** um objetivo ligado a uma tarefa raiz `FINALIZADA` de 120 min e a uma pendente de 30 min sem execuções
- **WHEN** o dono busca o objetivo
- **THEN** recebe `progresso` com `minutosConcluidos` 120, `minutosTotais` 150 e `percentual` 80

#### Scenario: Listagem traz progresso de cada item
- **GIVEN** dois objetivos ativos, um com total 0 e outro com 60 de 60
- **WHEN** o dono lista objetivos
- **THEN** o primeiro vem com `progresso` nulo e o segundo com `percentual` 100

#### Scenario: Percentual arredondado para baixo
- **GIVEN** um objetivo com 10 min concluídos de 30
- **WHEN** o dono busca o objetivo
- **THEN** `percentual` é 33, não 34
- **AND** não é 100

#### Scenario: Piso de 100 só no total completo
- **GIVEN** um objetivo com 149 min concluídos de 150
- **WHEN** o dono busca o objetivo
- **THEN** `percentual` é 99

### Requirement: Progresso nulo quando o total é zero
Quando nenhum item soma tempo (`minutosTotais` zero), `progresso` MUST ser `null`. Isso inclui objetivo sem vínculos visíveis, só tarefas `CANCELADA`, só hábitos `PAUSADO` ou com soft delete, e projeto ligado sem tarefas raiz. MUST NÃO devolver 0%.

#### Scenario: Objetivo sem itens
- **GIVEN** um objetivo do usuário sem vínculos
- **WHEN** o dono busca o objetivo
- **THEN** `progresso` é `null`

#### Scenario: Só tarefa cancelada
- **GIVEN** um objetivo ligado só a uma tarefa raiz `CANCELADA` de 60 min
- **WHEN** o dono busca o objetivo
- **THEN** `progresso` é `null`

#### Scenario: Projeto sem tarefas
- **GIVEN** um objetivo ligado só a um projeto sem tarefas raiz
- **WHEN** o dono busca o objetivo
- **THEN** `progresso` é `null`

### Requirement: Contribuição da tarefa no progresso
Cada tarefa raiz do conjunto que não esteja `CANCELADA` nem com soft delete MUST somar `duracaoMinutos` ao total. Se `FINALIZADA`, MUST somar a duração ao concluído; senão MUST somar os minutos canônicos das execuções `CONCLUIDO` da raiz e dos filhos não deletados, limitados à duração da raiz.

#### Scenario: Tarefa parcial não finalizada
- **GIVEN** uma tarefa raiz de 120 min, não `FINALIZADA`, com 60 min de execuções `CONCLUIDO`
- **WHEN** o dono busca o objetivo ligado a ela
- **THEN** essa tarefa contribui 60 no concluído e 120 no total

#### Scenario: Execuções acima da duração
- **GIVEN** uma tarefa raiz de 30 min, não `FINALIZADA`, com 45 min de execuções `CONCLUIDO`
- **WHEN** o dono busca o objetivo
- **THEN** essa tarefa contribui 30 no concluído e 30 no total

#### Scenario: Soft delete some do total
- **GIVEN** duas tarefas raiz ligadas, uma de 60 min ativa e uma de 40 min com soft delete
- **WHEN** o dono busca o objetivo
- **THEN** o total é 60
- **AND** restaurar a segunda a faz voltar a somar

#### Scenario: Deduplicação por herança
- **GIVEN** uma tarefa raiz de 90 min ligada direto e cujo projeto também está ligado ao mesmo objetivo
- **WHEN** o dono busca o objetivo
- **THEN** a tarefa soma 90 uma vez, não duas

#### Scenario: Filhos alimentam a raiz
- **GIVEN** uma tarefa raiz de 60 min (soma de dois filhos de 30) não `FINALIZADA`, com 30 min `CONCLUIDO` num filho
- **WHEN** o dono busca o objetivo
- **THEN** a raiz contribui 30 no concluído e 60 no total

### Requirement: Contribuição do hábito no progresso
Cada hábito `ATIVO` sem soft delete MUST somar `duracaoMinutos` vezes os dias da semana dele na janela. O concluído MUST ser a soma dos minutos dedicados das execuções `CONCLUIDO` na janela — timer (fim − início, sem crédito de 80%) ou minutos informados — limitada ao total daquele hábito.

#### Scenario: Só hábito, um dia esperado cumprido
- **GIVEN** hoje é segunda em BRT, um hábito de 30 min só às segundas, vinculado hoje, com 30 min dedicados hoje
- **WHEN** o dono busca o objetivo
- **THEN** `minutosTotais` é 30, `minutosConcluidos` é 30 e `percentual` é 100

#### Scenario: Extra num dia cobre buraco
- **GIVEN** um hábito de 30 min com 3 dias esperados na janela e 90 min dedicados num único dia
- **WHEN** o dono busca o objetivo
- **THEN** `minutosConcluidos` é 90, `minutosTotais` é 90 e `percentual` é 100

#### Scenario: Misto tarefa e hábito
- **GIVEN** uma tarefa `FINALIZADA` de 120 min e um hábito com total 30 e 0 dedicados
- **WHEN** o dono busca o objetivo
- **THEN** `minutosConcluidos` é 120, `minutosTotais` é 150 e `percentual` é 80

#### Scenario: Soft delete do hábito
- **GIVEN** um hábito ativo ligado, com minutos na janela, depois soft-deletado
- **WHEN** o dono busca o objetivo
- **THEN** o hábito não soma
- **AND** restaurá-lo o faz voltar a somar na mesma janela

### Requirement: Janela do hábito no progresso
A janela MUST começar no mais tarde entre a data civil `America/Sao_Paulo` do `created_at` do vínculo e o `inicio` do objetivo, quando existir, e terminar no mais cedo entre hoje nessa zona, o `prazo` do objetivo se já passou, e a data civil de `concluidoEm` ou `arquivadoEm` (a mais cedo das que existirem). Hoje MUST entrar no total quando for dia do hábito e cair na janela.

#### Scenario: Hoje entra no total à meia-noite
- **GIVEN** um hábito diário de 30 min vinculado há 3 dias, com 90 min dedicados, e o relógio vira o quarto dia esperado em BRT sem cumprimento novo
- **WHEN** o dono busca o objetivo
- **THEN** `minutosTotais` é 120 e `minutosConcluidos` é 90

#### Scenario: Virada de semana em BRT
- **GIVEN** o instante 2026-11-16T02:30Z (ainda domingo 15/11 23:30 em BRT) e um hábito só de segunda, vinculado na segunda anterior, sem cumprimento
- **WHEN** o dono busca o objetivo
- **THEN** a segunda de hoje ainda não entrou no total
- **AND** em 2026-11-16T03:30Z (segunda 00:30 BRT) o total inclui essa segunda

#### Scenario: Congela no encerramento
- **GIVEN** um objetivo concluído ontem, com hábito diário vinculado antes, e hoje é dia do hábito
- **WHEN** o dono busca o objetivo
- **THEN** o dia de hoje não entra no total
- **AND** o dia da conclusão entra se for dia do hábito

#### Scenario: Prazo vencido corta a janela
- **GIVEN** um objetivo `ATIVO` com prazo ontem e hábito diário vinculado antes
- **WHEN** o dono busca o objetivo hoje
- **THEN** a janela termina no prazo, não em hoje

#### Scenario: Execução antes do vínculo fica de fora
- **GIVEN** um hábito com 30 min dedicados ontem, vinculado hoje
- **WHEN** o dono busca o objetivo
- **THEN** esses 30 min não entram no concluído

#### Scenario: Início depois do vínculo
- **GIVEN** um hábito diário vinculado em 28/12 a um objetivo com `inicio` 01/01, e hoje é 03/01
- **WHEN** o dono busca o objetivo
- **THEN** só os dias 01, 02 e 03 de janeiro entram no total

#### Scenario: Início antes do vínculo não muda o progresso em minutos
- **GIVEN** um objetivo com `inicio` 01/01 e um hábito de tempo vinculado em 10/01
- **WHEN** o dono busca o objetivo
- **THEN** a janela do hábito começa em 10/01

### Requirement: Hábito pausado fora do progresso
Hábito `PAUSADO` MUST NÃO somar total nem concluído. O vínculo MUST permanecer. Reativar MUST voltar a contar desde o `created_at` do vínculo, inclusive os dias em que esteve pausado.

#### Scenario: Pausado some do progresso
- **GIVEN** um hábito `ATIVO` que somava 30 de 30, depois pausado
- **WHEN** o dono busca o objetivo
- **THEN** esse hábito não entra no total nem no concluído
- **AND** o vínculo continua no banco

#### Scenario: Reativar recoloca a janela inteira
- **GIVEN** um hábito pausado por dois dias de semana dele e depois reativado
- **WHEN** o dono busca o objetivo
- **THEN** esses dois dias voltam ao total

### Requirement: Reenvio do vínculo de hábito preserva a data
PATCH de hábito que mantém um objetivo já ligado MUST NÃO alterar o instante em que aquele par foi criado. Par novo MUST receber o instante atual. Par ausente no array MUST ser removido.

#### Scenario: Reenviar os mesmos ids
- **GIVEN** um hábito ligado ao objetivo A desde ontem
- **WHEN** envia PATCH com `objetivoIds: [A]` e um título novo
- **THEN** a janela do hábito no progresso de A continua começando ontem

#### Scenario: Trocar o conjunto
- **GIVEN** um hábito ligado a A desde ontem
- **WHEN** envia PATCH com `objetivoIds: [B]` (B ativo)
- **THEN** A deixa de contar esse hábito
- **AND** a janela em B começa hoje

### Requirement: Início e prazo coerentes
O `inicio` MUST ser aceito em qualquer data, inclusive no passado. Quando a meta tiver `inicio` e `prazo`, o início MUST NOT ser posterior ao prazo; iguais MUST ser aceitos. Violação, na criação ou no estado resultante da edição, MUST responder 400 com `title` "Período inválido", sem salvar nada.

#### Scenario: Início no passado
- **GIVEN** hoje é 10/03/2027 em BRT
- **WHEN** cria uma meta com `inicio` 2027-01-01 e `prazo` 2027-12-31
- **THEN** recebe 201 com as duas datas

#### Scenario: Início depois do prazo
- **WHEN** cria uma meta com `inicio` 2027-06-02 e `prazo` 2027-06-01
- **THEN** recebe 400 com `title` "Período inválido"
- **AND** nenhuma meta é criada

#### Scenario: Mesmo dia
- **WHEN** cria uma meta com `inicio` e `prazo` iguais a hoje
- **THEN** recebe 201

#### Scenario: Edição que inverte o período
- **GIVEN** uma meta com `prazo` 2027-06-30
- **WHEN** edita enviando só `inicio` 2027-07-01
- **THEN** recebe 400 com `title` "Período inválido"
- **AND** a meta permanece inalterada

#### Scenario: Metas antigas
- **GIVEN** uma meta criada antes desta mudança
- **WHEN** o dono a consulta
- **THEN** `inicio` é nulo, e prazo, status e progresso são os mesmos de antes

### Requirement: Meta não iniciada não conta progresso
Enquanto `inicio` for posterior a hoje em `America/Sao_Paulo`, `progresso` MUST ser nulo e a evolução MUST vir vazia, mesmo com itens concluídos. A partir da meia-noite do dia do início, MUST valer a contagem normal.

#### Scenario: Começa no mês que vem
- **GIVEN** uma meta com `inicio` futuro e uma tarefa finalizada vinculada
- **WHEN** o dono busca a meta e a evolução
- **THEN** `progresso` é nulo, `antesDoHistorico` é 0 e `pontos` é vazio

#### Scenario: Véspera à noite em BRT
- **GIVEN** uma meta com `inicio` 2027-01-01 e o instante 2027-01-01T02:30Z (31/12 23:30 em BRT)
- **WHEN** o dono busca a meta
- **THEN** `progresso` é nulo

#### Scenario: Dia do início
- **GIVEN** a mesma meta e o instante 2027-01-01T03:00Z (00:00 em BRT), com uma tarefa finalizada vinculada
- **WHEN** o dono busca a meta
- **THEN** `progresso` conta a tarefa

### Requirement: Filtro por ano
A listagem MUST aceitar `ano` (2000 a 2100) e devolver, dentro dos status pedidos, só as metas cujo período toca aquele ano. Sem `inicio`, o período MUST começar no mais cedo entre a data de criação e o `prazo`. Sem `prazo`, MUST terminar no encerramento, ou seguir aberto se a meta estiver ativa. Metas sem início e sem prazo MUST NOT aparecer. A ordem MUST ser a da listagem sem filtro.

#### Scenario: Período que cruza o ano
- **GIVEN** uma meta de 01/12/2026 a 31/01/2027
- **WHEN** lista com `ano` 2026 e depois com `ano` 2027
- **THEN** ela aparece nos dois anos, e não em 2028

#### Scenario: Limites do ano
- **GIVEN** uma meta com `prazo` 31/12/2026 e outra com `inicio` 01/01/2028
- **WHEN** lista com `ano` 2027
- **THEN** nenhuma das duas aparece

#### Scenario: Só com prazo
- **GIVEN** uma meta criada em 10/11/2026 com `prazo` 30/06/2027
- **WHEN** lista com `ano` 2025, 2026 e 2027
- **THEN** ela aparece em 2026 e 2027, e não em 2025

#### Scenario: Só com início
- **GIVEN** uma meta ativa com `inicio` 01/05/2027 e sem prazo
- **WHEN** lista com `ano` 2028
- **THEN** ela aparece

#### Scenario: Ano inválido
- **WHEN** lista com `ano` 1999 ou 2101
- **THEN** recebe 400 com `title` "Filtro de período inválido"

#### Scenario: Metas de outro usuário
- **GIVEN** outro usuário com metas em 2027
- **WHEN** o usuário lista com `ano` 2027
- **THEN** recebe só as próprias

### Requirement: Filtro de metas sem data
A listagem MUST aceitar `semPeriodo=true` e devolver só as metas sem início e sem prazo, dentro dos status pedidos. Usar `ano` e `semPeriodo=true` juntos MUST responder 400 com `title` "Filtro de período inválido". Sem nenhum dos dois, MUST devolver todas, como antes.

#### Scenario: Só as sem data
- **GIVEN** uma meta sem datas, uma só com início e uma só com prazo
- **WHEN** lista com `semPeriodo=true`
- **THEN** recebe apenas a primeira

#### Scenario: Filtros juntos
- **WHEN** lista com `ano` 2027 e `semPeriodo=true`
- **THEN** recebe 400 com `title` "Filtro de período inválido"

#### Scenario: Sem filtro
- **WHEN** lista sem `ano` e sem `semPeriodo`
- **THEN** recebe as metas com e sem data

### Requirement: Hábito fonte do alvo não é desvinculado
Remover o vínculo de um hábito com a meta em que ele é a fonte do alvo MUST responder 409 com `title` "Hábito é a fonte do alvo", sem alterar o hábito nem os outros vínculos do mesmo pedido. Depois que a meta mudar de fonte ou perder o alvo, o desvínculo MUST ser aceito.

#### Scenario: Desvincular a fonte
- **GIVEN** a meta "Correr 500 km" somada do hábito "Correr"
- **WHEN** o usuário salva o hábito sem essa meta e com um título novo
- **THEN** recebe 409 com `title` "Hábito é a fonte do alvo"
- **AND** título e vínculos do hábito não mudam

#### Scenario: Outro vínculo do mesmo hábito
- **GIVEN** o hábito "Correr" é fonte do alvo da meta "A" e também está vinculado à meta "B"
- **WHEN** o usuário remove o vínculo com "B" e mantém "A"
- **THEN** recebe 200

#### Scenario: Depois de trocar a fonte
- **GIVEN** a meta passou a ter alvo à mão
- **WHEN** o usuário remove o vínculo do hábito
- **THEN** recebe 200 e o hábito sai dos itens da meta
