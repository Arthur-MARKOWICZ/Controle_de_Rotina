# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
