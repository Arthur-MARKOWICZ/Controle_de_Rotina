# habito-metrica Specification

## Purpose

Permitir hábitos medidos por quantidade (páginas lidas, flexões) em vez de tempo, com meta diária, lançamentos rápidos ao longo do dia, XP proporcional ao progresso e sequência por dia com progresso.

## Requirements

### Requirement: Tipo do hábito
O hábito MUST ter `tipo` `TEMPO` ou `METRICA`, escolhido na criação e imutável depois. Criar sem `tipo` MUST resultar em `TEMPO` e manter o comportamento atual.

#### Scenario: Criar sem tipo
- **WHEN** o usuário cria um hábito com `duracaoMinutos` e sem `tipo`
- **THEN** a resposta é 201 com `tipo` = `TEMPO`

#### Scenario: Alterar o tipo
- **GIVEN** um hábito `TEMPO` existente
- **WHEN** o usuário tenta atualizá-lo enviando `tipo` = `METRICA`
- **THEN** a resposta é 400 com `title` "Tipo do hábito não pode mudar"
- **AND** o hábito permanece inalterado

### Requirement: Hábito de métrica sem duração
O hábito `METRICA` MUST exigir `unidade` (1 a 30 caracteres) e `metaDiaria` (inteiro de 1 a 100000) e MUST NOT aceitar `duracaoMinutos`. O hábito `TEMPO` MUST continuar exigindo `duracaoMinutos` e MUST NOT aceitar `unidade` nem `metaDiaria`.

#### Scenario: Criar hábito de métrica
- **WHEN** o usuário cria um hábito `METRICA` com `unidade` "páginas", `metaDiaria` 20 e `diasSemana`
- **THEN** a resposta é 201 com `tipo` = `METRICA`, `unidade` "páginas", `metaDiaria` 20 e `duracaoMinutos` nulo

#### Scenario: Meta inválida
- **WHEN** o usuário cria um hábito `METRICA` com `metaDiaria` 0, negativa ou 100001
- **THEN** a resposta é 400 com `title` "Meta diária inválida" e propriedade `metaMaxima` = 100000
- **AND** nenhum hábito é criado

#### Scenario: Campos misturados
- **WHEN** o usuário cria um hábito `METRICA` com `duracaoMinutos`, ou um hábito `TEMPO` com `metaDiaria`
- **THEN** a resposta é 400 com `title` "Campos incompatíveis com o tipo do hábito"
- **AND** nenhum hábito é criado

#### Scenario: Unidade vazia ou longa
- **WHEN** o usuário cria um hábito `METRICA` com `unidade` em branco ou com 31 caracteres
- **THEN** a resposta é 400 e nenhum hábito é criado

### Requirement: Hábito de métrica fora do plano e do timer
O hábito `METRICA` MUST NOT gerar bloco de plano nem execução, MUST NOT ser alocado pelo planner e MUST NOT contar em capacidade ou `minutosAlocados`. `iniciar` e `concluir-direto` sobre ele MUST ser recusados.

#### Scenario: Iniciar hábito de métrica
- **GIVEN** um hábito `METRICA` ativo agendado para hoje
- **WHEN** o usuário chama `POST /habitos/{id}/iniciar` ou `concluir-direto`
- **THEN** a resposta é 409 com `title` "Hábito de métrica não usa timer"
- **AND** nenhuma execução, bloco ou XP é criado

#### Scenario: Planner ignora hábito de métrica
- **GIVEN** um hábito `METRICA` ativo e um hábito `TEMPO` ativo, ambos agendados para a semana
- **WHEN** o planner gera o plano
- **THEN** só o hábito `TEMPO` aparece em blocos e a capacidade alocada não inclui o de métrica

### Requirement: Lançamento de valor do dia
`POST /habitos/{id}/metrica/lancamentos` MUST aceitar `delta` (inteiro diferente de 0, em módulo até a meta máxima) e somar ao valor do dia atual em BRT, devolvendo valor, meta, estado e XP do dia. O valor do dia MUST NOT ficar abaixo de 0 e PODE ultrapassar a meta.

#### Scenario: Lançar abaixo da meta
- **GIVEN** um hábito `METRICA` com meta 20 e valor do dia 0
- **WHEN** o usuário lança `delta` 12
- **THEN** a resposta é 200 com `valor` 12, `metaDia` 20 e `estado` `PARCIAL`

#### Scenario: Lançar acima da meta
- **GIVEN** um hábito com meta 20 e valor do dia 18
- **WHEN** o usuário lança `delta` 7
- **THEN** a resposta é 200 com `valor` 25 e `estado` `COMPLETO` com `superou` verdadeiro

#### Scenario: Desfazer além de zero
- **GIVEN** um hábito com valor do dia 3
- **WHEN** o usuário lança `delta` -10
- **THEN** a resposta é 200 com `valor` 0 e `estado` `VAZIO`

#### Scenario: Delta inválido
- **WHEN** o usuário lança `delta` 0, ou com módulo maior que 100000
- **THEN** a resposta é 400 com `title` "Delta inválido"
- **AND** o valor do dia não é alterado e nenhum XP muda

#### Scenario: Valor do dia acima do teto
- **GIVEN** um hábito com valor do dia 9999990
- **WHEN** o usuário lança `delta` 11 (ou define `valor` acima de 10000000)
- **THEN** a resposta é 400 com `title` "Valor inválido"
- **AND** o valor do dia e o XP não são alterados

#### Scenario: Desfazer num dia sem registro
- **GIVEN** um hábito sem lançamentos no dia
- **WHEN** o usuário lança `delta` negativo
- **THEN** a resposta é 200 com `valor` 0 e `estado` `VAZIO`
- **AND** nenhum registro do dia é criado

#### Scenario: Hábito do tipo tempo
- **WHEN** o usuário lança em um hábito `TEMPO`
- **THEN** a resposta é 409 com `title` "Hábito não é de métrica"

#### Scenario: Hábito de outro usuário, pausado ou removido
- **WHEN** o usuário lança em hábito de outro usuário ou soft-deleted
- **THEN** a resposta é 404 com `title` "Hábito não encontrado" e nada é alterado
- **AND** em hábito `PAUSADO` a resposta é 409 com `title` "Hábito não elegível"

### Requirement: Valor absoluto do dia
`PUT /habitos/{id}/metrica/dia` MUST aceitar `valor` (inteiro ≥ 0) e definir o valor do dia atual em BRT, recalculando estado, XP e sequência como um lançamento.

#### Scenario: Definir valor
- **GIVEN** um hábito com meta 20 e valor do dia 5
- **WHEN** o usuário define `valor` 20
- **THEN** a resposta é 200 com `valor` 20 e `estado` `COMPLETO`

#### Scenario: Valor negativo
- **WHEN** o usuário define `valor` -1
- **THEN** a resposta é 400 com `title` "Valor inválido" e o dia não é alterado

### Requirement: Estado do dia
O estado do dia MUST ser derivado do valor e da meta vigente no dia: `VAZIO` com valor 0, `PARCIAL` com 0 < valor < meta, `COMPLETO` com valor ≥ meta. A resposta MUST informar `superou` quando valor > meta.

#### Scenario: Limites do estado
- **GIVEN** meta 20
- **WHEN** o valor do dia é 0, 1, 19, 20 e 21
- **THEN** os estados são `VAZIO`, `PARCIAL`, `PARCIAL`, `COMPLETO` e `COMPLETO` com `superou`

### Requirement: XP proporcional e ao vivo
Para cada (hábito, dia) com valor > 0 MUST existir um único evento de XP de `quantidade` = `max(1, round(10 × min(valor, meta) / meta))`. O evento MUST ser criado, atualizado ou removido a cada lançamento, e `xp_total` e nível do usuário MUST acompanhar a diferença, inclusive para baixo.

#### Scenario: XP cresce com os toques
- **GIVEN** meta 20 e sem XP no dia
- **WHEN** o usuário lança 10 e depois mais 10
- **THEN** o XP do dia é 5 e depois 10, e `xp_total` do usuário subiu 10 no total

#### Scenario: Teto na meta
- **GIVEN** meta 20 e valor 20 com XP 10
- **WHEN** o usuário lança mais 5 (valor 25)
- **THEN** o XP do dia continua 10 e `xp_total` não muda

#### Scenario: Mínimo de 1 XP
- **GIVEN** meta 100 e sem XP no dia
- **WHEN** o usuário lança 1
- **THEN** o XP do dia é 1

#### Scenario: Desfazer reduz o XP
- **GIVEN** meta 20, valor 20 e XP do dia 10
- **WHEN** o usuário lança -15 (valor 5)
- **THEN** o XP do dia é 3 e `xp_total` do usuário cai 7
- **AND** ao voltar a 0 o evento do dia é removido

#### Scenario: Toques simultâneos
- **WHEN** duas requisições de lançamento chegam ao mesmo tempo para o mesmo hábito e dia
- **THEN** o valor final é a soma dos dois deltas e o `xp_total` reflete uma única diferença consistente, sem crédito duplicado

#### Scenario: Nível acompanha o XP
- **GIVEN** um usuário que subiu de nível por causa do XP do dia
- **WHEN** o usuário desfaz o lançamento e o XP total cai abaixo do limite do nível
- **THEN** o nível volta ao valor correspondente ao novo `xp_total`

### Requirement: Sequência por dia com progresso
O dia MUST contar como cumprido na sequência do hábito `METRICA` quando o valor for maior que 0, independentemente da meta. Voltar o valor a 0 MUST remover o cumprimento e a sequência MUST ser recalculada.

#### Scenario: Progresso parcial mantém a sequência
- **GIVEN** um hábito com sequência 3 e meta 20
- **WHEN** o usuário lança 1 no próximo dia agendado
- **THEN** `streakAtual` passa a 4

#### Scenario: Desfazer até zero
- **GIVEN** sequência 4 apoiada em um dia com valor 1
- **WHEN** o usuário desfaz esse valor até 0
- **THEN** `streakAtual` volta a 3

#### Scenario: Dia sem agendamento
- **GIVEN** um dia da semana fora de `diasSemana`
- **WHEN** o usuário lança nesse dia
- **THEN** a resposta é 409 com `title` "Hábito não elegível" e nada é alterado

### Requirement: Meta do dia preservada
O registro do dia MUST guardar a meta vigente no primeiro lançamento do dia. Editar `metaDiaria` do hábito MUST NOT alterar estado, XP ou histórico de dias já registrados.

#### Scenario: Meta editada depois
- **GIVEN** um dia com valor 15 e meta 20 (`PARCIAL`)
- **WHEN** o usuário altera a meta do hábito para 10
- **THEN** o histórico daquele dia continua mostrando meta 20 e estado `PARCIAL`

### Requirement: Hábito de métrica no dia
`GET /habitos/do-dia` MUST incluir o hábito `METRICA` elegível com `tipo`, `unidade`, `metaDiaria`, `valor`, `estado` e `xpDoDia`, sem `duracaoMinutos`.

#### Scenario: Listar o dia
- **GIVEN** um hábito `METRICA` agendado para hoje com valor 12 e meta 20
- **WHEN** o usuário consulta `do-dia`
- **THEN** o item traz `valor` 12, `metaDiaria` 20, `estado` `PARCIAL` e `cumprido` verdadeiro

#### Scenario: Dia sem lançamento
- **GIVEN** um hábito `METRICA` agendado para hoje sem lançamentos
- **WHEN** o usuário consulta `do-dia`
- **THEN** o item traz `valor` 0, `estado` `VAZIO` e `cumprido` falso

### Requirement: Histórico do hábito de métrica
`GET /habitos/{id}/metrica/historico` com `dataDe` e `dataAte` opcionais (padrão: últimos 84 dias em BRT, máximo 366) MUST retornar um item por data com valor > 0, em ordem decrescente, com `valor`, `metaDia`, `estado`, `superou` e `xp`.

#### Scenario: Histórico com dias parciais e completos
- **GIVEN** um hábito com 12/20 na segunda e 25/20 na quarta
- **WHEN** o usuário consulta o histórico do período
- **THEN** a resposta traz quarta (`COMPLETO`, `superou`) antes de segunda (`PARCIAL`)

#### Scenario: Sem registros
- **WHEN** o usuário consulta o histórico de um hábito sem lançamentos
- **THEN** a resposta é 200 com lista vazia

#### Scenario: Intervalo inválido
- **WHEN** o usuário envia só `dataDe`, intervalo invertido ou maior que 366 dias
- **THEN** a resposta é 400 com `title` "Intervalo inválido"

#### Scenario: Hábito de outro usuário
- **WHEN** o usuário consulta o histórico de hábito de outro usuário
- **THEN** a resposta é 404 com `title` "Hábito não encontrado"

### Requirement: Export e exclusão de conta
O export LGPD MUST incluir `tipo`, `unidade`, `metaDiaria` dos hábitos e os registros diários de métrica; a exclusão de conta MUST remover os registros e os eventos de XP de métrica.

#### Scenario: Export com métrica
- **GIVEN** um usuário com um hábito `METRICA` e dois dias registrados
- **WHEN** o usuário exporta seus dados
- **THEN** o JSON traz o hábito com `tipo` `METRICA` e os dois registros diários

#### Scenario: Excluir conta
- **WHEN** o usuário exclui a conta
- **THEN** nenhum registro de métrica nem evento de XP de métrica dele permanece
