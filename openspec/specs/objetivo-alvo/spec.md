# objetivo-alvo Specification

## Purpose

Permite medir uma meta por quantidade (livros, quilômetros), com avanço lançado à mão ou somado de um hábito de métrica, e comparar o avanço com o ritmo esperado no período.

## Requirements

### Requirement: Alvo opcional da meta
Uma meta MUST aceitar um `alvo` opcional, na criação e na edição, com `valor` (inteiro de 1 a 10000000) e exatamente uma fonte: `unidade` (1 a 30 caracteres após trim), para lançamento manual, ou `habitoId`, para somar de um hábito. Alvo fora dessas regras MUST responder 400 com `title` "Alvo inválido", sem salvar nada.

#### Scenario: Criar meta com alvo manual
- **WHEN** o usuário cria a meta "Ler mais" com `alvo` de `valor` 12 e `unidade` "livros"
- **THEN** recebe 201 com `alvo.valor` 12, `alvo.unidade` "livros", `alvo.fonte` `MANUAL` e `alvo.avanco` 0

#### Scenario: Valor zero, negativo ou acima do limite
- **WHEN** o usuário envia `alvo.valor` 0, -1 ou 10000001
- **THEN** recebe 400 com `title` "Alvo inválido"
- **AND** nenhuma meta é criada

#### Scenario: Sem unidade e sem hábito
- **WHEN** o usuário envia `alvo` só com `valor`, ou com `unidade` em branco
- **THEN** recebe 400 com `title` "Alvo inválido"

#### Scenario: Unidade e hábito juntos
- **WHEN** o usuário envia `alvo` com `unidade` e `habitoId`
- **THEN** recebe 400 com `title` "Alvo inválido"

#### Scenario: Meta sem alvo continua igual
- **GIVEN** uma meta criada antes desta mudança
- **WHEN** o dono a consulta
- **THEN** `alvo` é nulo e os demais campos não mudaram

### Requirement: Editar e remover o alvo
No PATCH da meta, `alvo` ausente MUST manter o atual, `alvo` presente MUST substituí-lo por inteiro e `alvo: null` MUST removê-lo. Trocar ou remover o alvo MUST NOT apagar lançamentos. Lançamentos existentes MUST voltar a contar quando a meta tiver de novo um alvo manual.

#### Scenario: Editar só o título
- **GIVEN** uma meta com alvo de 12 livros
- **WHEN** o usuário envia PATCH só com `titulo`
- **THEN** o alvo permanece igual

#### Scenario: Remover e recolocar o alvo
- **GIVEN** uma meta com alvo manual e lançamentos que somam 5
- **WHEN** o usuário remove o alvo e depois define `valor` 20 e `unidade` "livros"
- **THEN** `alvo.avanco` é 5

#### Scenario: Alvo inválido na edição
- **GIVEN** uma meta com alvo de 12 livros
- **WHEN** o usuário envia `alvo.valor` 0 junto com um título novo
- **THEN** recebe 400 com `title` "Alvo inválido"
- **AND** título e alvo continuam os anteriores

### Requirement: Lançar avanço manual
O sistema MUST permitir lançar um avanço numa meta ativa com alvo manual, informando `id` (UUID gerado pelo cliente), `data` e `valor` (inteiro de 1 a 10000000). Valor fora do limite MUST responder 400 com `title` "Valor inválido". Meta sem alvo MUST responder 409 com `title` "Meta sem alvo".

#### Scenario: Lançar um livro
- **GIVEN** uma meta com alvo de 12 livros e avanço 4
- **WHEN** o usuário lança `valor` 1 com a data de hoje
- **THEN** recebe 201 com o lançamento
- **AND** a meta passa a ter `alvo.avanco` 5

#### Scenario: Valor inválido
- **WHEN** o usuário lança `valor` 0 ou -2
- **THEN** recebe 400 com `title` "Valor inválido" e o avanço não muda

#### Scenario: Meta sem alvo
- **GIVEN** uma meta sem alvo
- **WHEN** o usuário tenta lançar
- **THEN** recebe 409 com `title` "Meta sem alvo" e nada é salvo

#### Scenario: Meta de outro usuário
- **WHEN** o usuário A lança numa meta do usuário B
- **THEN** recebe 404 com `title` "Meta não encontrada" e o avanço de B não muda

### Requirement: Data do lançamento dentro do período
A `data` do lançamento MUST NOT ser posterior a hoje em `America/Sao_Paulo`, anterior ao `inicio` nem posterior ao `prazo` da meta, quando existirem. Fora disso MUST responder 400 com `title` "Data inválida". A mesma regra MUST valer ao corrigir a data de um lançamento.

#### Scenario: Data futura
- **GIVEN** hoje é 10/03/2027 em BRT
- **WHEN** o usuário lança com data 11/03/2027
- **THEN** recebe 400 com `title` "Data inválida" e nada é salvo

#### Scenario: Perto da meia-noite em BRT
- **GIVEN** o instante atual é 2027-03-11T02:30Z (10/03 23:30 em BRT)
- **WHEN** o usuário lança com data 11/03/2027
- **THEN** recebe 400 com `title` "Data inválida"

#### Scenario: Antes do início
- **GIVEN** uma meta com início em 01/02/2027
- **WHEN** o usuário lança com data 31/01/2027
- **THEN** recebe 400 com `title` "Data inválida"

#### Scenario: Atrasado, mas dentro do prazo
- **GIVEN** uma meta ativa com prazo 31/12/2027, e hoje é 02/01/2028
- **WHEN** o usuário lança com data 30/12/2027
- **THEN** recebe 201 e o avanço sobe

### Requirement: Lançamento sem duplicar
Repetir a criação com um `id` já existente na mesma meta MUST responder 200 com o lançamento como está gravado, sem criar outro nem alterá-lo, inclusive em requisições simultâneas e mesmo que a meta já esteja concluída ou arquivada. `id` já usado em outra meta MUST responder 409 com `title` "Lançamento já existe", sem expor dados dele.

#### Scenario: Repetir após falha de rede
- **GIVEN** um lançamento de 1 livro já gravado com o id X
- **WHEN** o cliente repete a mesma requisição
- **THEN** recebe 200 com o mesmo lançamento
- **AND** o avanço não muda

#### Scenario: Repetir com a meta encerrada
- **GIVEN** um lançamento X já gravado numa meta que depois foi concluída ou arquivada
- **WHEN** a criação original é repetida
- **THEN** recebe 200 com o lançamento gravado e nada muda

#### Scenario: Duas requisições ao mesmo tempo
- **WHEN** duas requisições com o mesmo `id` chegam juntas
- **THEN** existe um único lançamento e nenhuma responde erro de servidor

#### Scenario: Repetir depois de corrigir
- **GIVEN** um lançamento X criado com valor 1 e corrigido para 3
- **WHEN** a criação original é repetida
- **THEN** recebe 200 com valor 3 e o avanço não muda

#### Scenario: Id usado em outra meta
- **WHEN** o usuário cria um lançamento com o `id` de um lançamento de outra meta
- **THEN** recebe 409 com `title` "Lançamento já existe" e nenhum dos dois muda

### Requirement: Corrigir, remover e listar lançamentos
O sistema MUST permitir corrigir `data` e `valor` de um lançamento, removê-lo e listar os da meta em páginas, do mais recente ao mais antigo. O avanço MUST refletir a mudança na leitura seguinte. Lançamento inexistente ou de outra meta MUST responder 404 com `title` "Lançamento não encontrado". Cada item MUST indicar se está fora do período atual da meta.

#### Scenario: Corrigir valor
- **GIVEN** uma meta com avanço 5 e um lançamento de valor 2
- **WHEN** o usuário corrige o valor para 1
- **THEN** recebe 200 e o avanço da meta é 4

#### Scenario: Remover
- **GIVEN** uma meta com avanço 5 e um lançamento de valor 2
- **WHEN** o usuário remove o lançamento
- **THEN** recebe 204 e o avanço da meta é 3

#### Scenario: Remover duas vezes
- **WHEN** o usuário remove um lançamento já removido
- **THEN** recebe 404 com `title` "Lançamento não encontrado" e o avanço não muda

#### Scenario: Lista vazia
- **GIVEN** uma meta com alvo e sem lançamentos
- **WHEN** o dono lista os lançamentos
- **THEN** recebe 200 com `content` vazio

#### Scenario: Período encurtado depois
- **GIVEN** um lançamento de valor 2 em 10/01 e uma meta com avanço 5
- **WHEN** o usuário muda o início da meta para 01/02
- **THEN** o avanço passa a 3
- **AND** o lançamento continua na lista, indicado como fora do período

### Requirement: Meta encerrada não aceita lançamento
Criar (com `id` ainda não gravado), corrigir ou remover lançamento em meta concluída ou arquivada MUST responder 409 com `title` "Meta não está ativa", sem alterar nada. Listar MUST continuar permitido. Depois de reabrir a meta, os lançamentos MUST voltar a ser aceitos.

#### Scenario: Lançar em meta concluída
- **GIVEN** uma meta concluída com alvo manual
- **WHEN** o usuário lança, corrige ou remove um avanço
- **THEN** recebe 409 com `title` "Meta não está ativa" e o avanço não muda

#### Scenario: Reaberta volta a aceitar
- **GIVEN** uma meta concluída e depois reaberta
- **WHEN** o usuário lança `valor` 1
- **THEN** recebe 201

### Requirement: Atingir o alvo não conclui a meta
Alcançar ou passar do valor do alvo MUST NOT mudar o status da meta. O avanço PODE passar do alvo e MUST ser informado sem corte. O percentual do alvo MUST ser o piso de `100 × avanço / valor`, no máximo 100.

#### Scenario: Alvo atingido
- **GIVEN** uma meta ativa com avanço 11 de 12
- **WHEN** o usuário lança `valor` 2
- **THEN** `alvo.avanco` é 13, `alvo.percentual` é 100 e o `status` continua `ATIVO`

#### Scenario: Quase lá não arredonda
- **GIVEN** uma meta com avanço 199 de 200
- **WHEN** o dono a consulta
- **THEN** `alvo.percentual` é 99

### Requirement: Hábito como fonte do alvo
Com `alvo.habitoId`, a fonte MUST ser `HABITO`, e o alvo MUST usar a unidade do hábito. O hábito MUST ser de métrica: hábito de tempo MUST responder 409 com `title` "Hábito não é de métrica", e hábito inexistente, excluído ou de outro usuário MUST responder 404 com `title` "Hábito não encontrado". Se o hábito ainda não estiver vinculado à meta, o vínculo MUST ser criado na mesma operação.

#### Scenario: Definir hábito já vinculado
- **GIVEN** a meta "Correr 500 km" vinculada ao hábito de métrica "Correr", em km
- **WHEN** o usuário define `alvo` com `valor` 500 e o id do hábito
- **THEN** recebe 200 com `alvo.fonte` `HABITO`, `alvo.unidade` "km" e o título do hábito

#### Scenario: Hábito ainda não vinculado
- **GIVEN** um hábito de métrica do usuário sem vínculo com a meta ativa
- **WHEN** o usuário o define como fonte
- **THEN** o hábito passa a constar nos itens da meta
- **AND** os outros vínculos do hábito não mudam

#### Scenario: Hábito de tempo
- **WHEN** o usuário define como fonte um hábito de tempo
- **THEN** recebe 409 com `title` "Hábito não é de métrica" e o alvo não muda

#### Scenario: Hábito de outro usuário
- **WHEN** o usuário define como fonte um hábito de outra conta
- **THEN** recebe 404 com `title` "Hábito não encontrado"
- **AND** nenhum vínculo é criado

### Requirement: Soma do hábito no período
Com fonte em hábito, o avanço MUST ser a soma dos valores diários do hábito no período. O período MUST começar no `inicio` da meta, mesmo que anterior ao vínculo, ou no dia do vínculo quando não houver `inicio`, e MUST terminar no mais cedo entre hoje, o `prazo` e o dia do encerramento, em `America/Sao_Paulo`. Corrigir um valor no hábito MUST refletir na leitura seguinte da meta.

#### Scenario: Valores anteriores ao vínculo contam
- **GIVEN** uma meta com início em 01/01 e um hábito vinculado em 10/01, com 8 km em 05/01 e 6 km em 12/01
- **WHEN** o dono consulta a meta
- **THEN** `alvo.avanco` é 14

#### Scenario: Sem início conta desde o vínculo
- **GIVEN** uma meta sem início e um hábito vinculado em 10/01, com 8 km em 05/01 e 6 km em 12/01
- **WHEN** o dono consulta a meta
- **THEN** `alvo.avanco` é 6

#### Scenario: Corrigir o valor do dia
- **GIVEN** uma meta com avanço 14, com 6 km lançados hoje no hábito
- **WHEN** o usuário corrige o valor de hoje do hábito para 4
- **THEN** `alvo.avanco` é 12

#### Scenario: Depois do encerramento não soma
- **GIVEN** uma meta concluída ontem
- **WHEN** o usuário lança 5 km hoje no hábito
- **THEN** o avanço da meta não muda

#### Scenario: Depois do prazo não soma
- **GIVEN** uma meta ativa com prazo ontem
- **WHEN** o usuário lança 5 km hoje no hábito
- **THEN** o avanço da meta não muda

### Requirement: Hábito pausado ou excluído mantém a soma
Pausar ou excluir o hábito que é fonte do alvo MUST manter na meta o que já foi somado, a unidade e o título do hábito.

#### Scenario: Pausar
- **GIVEN** uma meta com avanço 14 vindo de um hábito
- **WHEN** o usuário pausa o hábito
- **THEN** `alvo.avanco` continua 14

#### Scenario: Excluir
- **GIVEN** uma meta com avanço 14 vindo de um hábito em km
- **WHEN** o usuário exclui o hábito
- **THEN** `alvo.avanco` continua 14 e `alvo.unidade` continua "km"

### Requirement: Fonte em hábito recusa lançamento manual
Criar, corrigir ou remover lançamento numa meta cujo alvo vem de um hábito MUST responder 409 com `title` "Alvo somado por hábito". Lançamentos feitos antes da troca de fonte MUST ser mantidos, sem contar enquanto a fonte for o hábito.

#### Scenario: Lançar à mão
- **GIVEN** uma meta com fonte em hábito
- **WHEN** o usuário tenta lançar `valor` 5
- **THEN** recebe 409 com `title` "Alvo somado por hábito" e o avanço não muda

#### Scenario: Trocar de manual para hábito
- **GIVEN** uma meta com lançamentos que somam 5 e um hábito com 14 no período
- **WHEN** o usuário muda a fonte para o hábito
- **THEN** `alvo.avanco` é 14, não 19

### Requirement: Ritmo esperado
Com alvo, `inicio` e `prazo`, a meta já iniciada MUST informar `alvo.ritmo` com `esperado` e `situacao`. `esperado` MUST ser o piso de `valor × dias decorridos / dias do período`, contando o primeiro e o último dia, até o mais cedo entre hoje, o prazo e o encerramento. `situacao` MUST ser `NO_RITMO` quando o avanço for maior ou igual ao esperado e `ATRASADA` quando for menor. Sem início ou sem prazo, ou antes do início, `ritmo` MUST ser nulo.

#### Scenario: No ritmo
- **GIVEN** uma meta de 12 livros de 01/01/2027 a 31/12/2027, avanço 5, e hoje é 30/06/2027
- **WHEN** o dono a consulta
- **THEN** `ritmo.esperado` é 5 e `situacao` é `NO_RITMO`

#### Scenario: Atrasada
- **GIVEN** a mesma meta com avanço 5, e hoje é 02/07/2027
- **WHEN** o dono a consulta
- **THEN** `ritmo.esperado` é 6 e `situacao` é `ATRASADA`

#### Scenario: Primeiro dia do ano
- **GIVEN** a mesma meta sem avanço, e hoje é 01/01/2027
- **WHEN** o dono a consulta
- **THEN** `ritmo.esperado` é 0 e `situacao` é `NO_RITMO`

#### Scenario: Prazo vencido
- **GIVEN** a mesma meta ativa, e hoje é 05/01/2028
- **WHEN** o dono a consulta
- **THEN** `ritmo.esperado` é 12

#### Scenario: Só com prazo
- **GIVEN** uma meta com alvo e prazo, sem início
- **WHEN** o dono a consulta
- **THEN** `ritmo` é nulo e o avanço é informado

### Requirement: Evolução na unidade do alvo
`GET /objetivos/{id}/evolucao` MUST incluir `alvo`, nulo sem alvo. Com alvo, MUST trazer valor, unidade e pontos em ordem crescente de data, cada um com o valor do dia e o acumulado. O último acumulado MUST ser igual a `alvo.avanco`. Os campos em minutos MUST continuar como antes.

#### Scenario: Dois lançamentos em dias diferentes
- **GIVEN** uma meta de 12 livros com lançamentos de 1 em 10/01 e 2 em 20/01
- **WHEN** o dono pede a evolução
- **THEN** `alvo.pontos` tem 10/01 (1, acumulado 1) e 20/01 (2, acumulado 3)

#### Scenario: Dois lançamentos no mesmo dia
- **GIVEN** lançamentos de 1 e 2 em 10/01
- **WHEN** o dono pede a evolução
- **THEN** há um único ponto em 10/01, com valor do dia 3

#### Scenario: Alvo sem avanço
- **GIVEN** uma meta com alvo e nenhum avanço
- **WHEN** o dono pede a evolução
- **THEN** recebe 200 com `alvo.pontos` vazio

#### Scenario: Meta sem alvo
- **WHEN** o dono pede a evolução de uma meta sem alvo
- **THEN** `alvo` é nulo e os pontos em minutos vêm como antes

### Requirement: Alvo e lançamentos na exportação e na exclusão da conta
A exportação dos dados do titular MUST incluir o início e o alvo de cada meta e todos os lançamentos, inclusive os de metas encerradas e os que não estão contando. Excluir a conta MUST apagar os lançamentos.

#### Scenario: Exportar
- **GIVEN** um usuário com uma meta arquivada com alvo e dois lançamentos
- **WHEN** exporta seus dados
- **THEN** o arquivo traz o alvo da meta e os dois lançamentos

#### Scenario: Só os próprios dados
- **GIVEN** outro usuário com lançamentos
- **WHEN** o usuário exporta seus dados
- **THEN** nenhum lançamento do outro aparece

#### Scenario: Excluir a conta
- **GIVEN** um usuário com meta de fonte em hábito e lançamentos antigos
- **WHEN** exclui a conta
- **THEN** a exclusão termina sem erro e não resta nenhum lançamento dele
