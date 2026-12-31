# objetivo-planejamento Specification

## Purpose

Cria várias metas de uma vez, com período, alvo e hábito opcionais, garantindo que ou todas são criadas ou nenhuma é.

## Requirements

### Requirement: Criar várias metas de uma vez
`POST /objetivos/lote` MUST criar de 1 a 20 metas, na ordem enviada, cada uma com `id` (UUID gerado pelo cliente), `titulo` obrigatório e `inicio`, `prazo` e `alvo` opcionais. As regras MUST ser as mesmas da criação simples. Lista vazia, com mais de 20 metas ou com `id` repetido MUST responder 400 com `title` "Lote inválido".

#### Scenario: Só com nomes
- **WHEN** o usuário envia três metas só com `id` e `titulo`
- **THEN** recebe 201 com as três metas ativas, na mesma ordem

#### Scenario: Metas completas
- **WHEN** o usuário envia uma meta com período de 01/01/2027 a 31/12/2027 e alvo de 12 livros
- **THEN** ela é criada com esse período e esse alvo

#### Scenario: Limites do lote
- **WHEN** o usuário envia 0 ou 21 metas
- **THEN** recebe 400 com `title` "Lote inválido" e nada é criado

#### Scenario: Id repetido na lista
- **WHEN** duas metas do lote têm o mesmo `id`
- **THEN** recebe 400 com `title` "Lote inválido" e nada é criado

### Requirement: Tudo ou nada
Qualquer erro em uma meta ou em um hábito do lote MUST desfazer a operação inteira: nenhuma meta, hábito ou vínculo MUST restar. A resposta MUST ter o `title` do erro original e identificar a meta que falhou, com posição a partir de 0: na propriedade `indice` ou, em erro de campo, no caminho da propriedade.

#### Scenario: Erro na terceira meta
- **GIVEN** um lote de três metas em que a terceira tem início depois do prazo
- **WHEN** o usuário envia
- **THEN** recebe 400 com `title` "Período inválido" e `indice` 2
- **AND** nenhuma das três metas existe

#### Scenario: Nome em branco
- **WHEN** a segunda meta do lote tem `titulo` só de espaços
- **THEN** recebe 400 com `title` "Dados inválidos" e erro na propriedade `metas[1].titulo`
- **AND** nada é criado

#### Scenario: Hábito com título já usado
- **GIVEN** o usuário já tem o hábito "Correr"
- **WHEN** envia um lote cuja segunda meta cria um hábito "Correr"
- **THEN** recebe 409 com `title` "Hábito já existe" e `indice` 1
- **AND** nenhuma meta nem hábito é criado

#### Scenario: Hábito de outro usuário
- **WHEN** a primeira meta aponta para um hábito de outra conta
- **THEN** recebe 404 com `title` "Hábito não encontrado" e `indice` 0
- **AND** nada é criado

### Requirement: Hábito da meta no lote
Cada meta do lote MUST aceitar no máximo um hábito: um existente, por id, ou um novo, com os mesmos campos e regras da criação de hábito. Os dois juntos MUST responder 400 com `title` "Lote inválido". Vincular um hábito existente MUST NOT remover os vínculos que ele já tem.

#### Scenario: Hábito existente
- **GIVEN** o hábito "Ler" vinculado à meta "A"
- **WHEN** o lote cria a meta "B" com esse hábito
- **THEN** "Ler" fica vinculado a "A" e a "B"

#### Scenario: Hábito novo
- **WHEN** o lote cria a meta "Correr 500 km" com um hábito novo "Correr", às segundas e quintas
- **THEN** o hábito é criado ativo e vinculado à meta

#### Scenario: Mesmo hábito em duas metas
- **WHEN** duas metas do lote usam o mesmo hábito existente
- **THEN** as duas são criadas vinculadas a ele

#### Scenario: Existente e novo juntos
- **WHEN** uma meta do lote traz um hábito existente e um novo
- **THEN** recebe 400 com `title` "Lote inválido" e nada é criado

### Requirement: Alvo somado do hábito do lote
O alvo de uma meta do lote MUST poder usar como fonte o hábito informado na mesma meta, existente ou novo. Pedir isso sem hábito MUST responder 400 com `title` "Alvo inválido", e com hábito de tempo MUST responder 409 com `title` "Hábito não é de métrica".

#### Scenario: Hábito novo como fonte
- **WHEN** o lote cria uma meta de valor 500 somada de um hábito novo de métrica em km
- **THEN** a meta nasce com `alvo.fonte` `HABITO` e `alvo.unidade` "km"

#### Scenario: Hábito de tempo como fonte
- **WHEN** o lote pede para somar de um hábito novo de tempo
- **THEN** recebe 409 com `title` "Hábito não é de métrica" e nada é criado

#### Scenario: Sem hábito
- **WHEN** o lote pede para somar do hábito numa meta sem hábito
- **THEN** recebe 400 com `title` "Alvo inválido" e nada é criado

### Requirement: Repetir o lote não duplica
Se todas as metas do lote já existem para o usuário, a repetição MUST responder 200 com elas, sem criar metas nem hábitos. Se só parte dos ids já existe, ou se algum pertence a outra conta, MUST responder 409 com `title` "Lote em conflito", sem criar nada nem expor dados.

#### Scenario: Repetir após perder a resposta
- **GIVEN** um lote com duas metas e um hábito novo já criado
- **WHEN** o cliente repete a mesma requisição
- **THEN** recebe 200 com as duas metas
- **AND** continuam existindo duas metas e um hábito

#### Scenario: Envios simultâneos
- **WHEN** o mesmo lote chega duas vezes ao mesmo tempo
- **THEN** as metas são criadas uma única vez e nenhuma resposta é erro de servidor

#### Scenario: Ids em parte já usados
- **GIVEN** uma meta existente com o id X
- **WHEN** o usuário envia um lote com X e um id novo
- **THEN** recebe 409 com `title` "Lote em conflito" e a meta nova não é criada
