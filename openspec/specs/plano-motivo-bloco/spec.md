# plano-motivo-bloco Specification

## Purpose

Guarda, em cada bloco do plano, por que ele está ali, com os dados que o motor usou na hora da decisão.

## Requirements

### Requirement: Todo bloco novo tem motivo
O sistema SHALL registrar em cada bloco criado a sua origem: reserva de projeto, prioridade geral, hábito do dia, adicionado pelo usuário ou iniciado fora do plano.

#### Scenario: Tarefa na fila geral
- **WHEN** o motor aloca uma tarefa fora de qualquer reserva
- **THEN** o bloco vem com origem prioridade geral, a prioridade, o prazo, se estava atrasada e o saldo a planejar naquele momento

#### Scenario: Tarefa em fatia reservada
- **WHEN** o motor aloca uma tarefa dentro da reserva do projeto dela
- **THEN** o bloco vem com origem reserva de projeto

#### Scenario: Hábito
- **WHEN** um hábito entra no plano pela geração
- **THEN** o bloco vem com origem hábito do dia

#### Scenario: Inclusão manual
- **WHEN** o usuário adiciona uma tarefa ou um hábito ao rascunho
- **THEN** o bloco vem com origem adicionado pelo usuário

#### Scenario: Execução fora do plano
- **WHEN** o usuário inicia uma tarefa ou um hábito que não está no plano
- **THEN** o bloco criado vem com origem iniciado fora do plano

### Requirement: Motivo é o retrato da decisão
O motivo de um bloco MUST NOT mudar quando a tarefa é editada depois. Cópias do bloco (divisão e nova proposta que preserva concluídos) MUST manter o motivo do original.

#### Scenario: Tarefa editada
- **WHEN** o prazo ou a prioridade muda depois de o plano ser gerado
- **THEN** o bloco continua com os valores usados na geração

#### Scenario: Bloco dividido ou preservado
- **WHEN** um bloco é dividido ou copiado para uma proposta por já estar concluído
- **THEN** cada parte ou cópia tem o mesmo motivo do original

#### Scenario: Plano anterior à mudança
- **WHEN** a API devolve um bloco criado antes desta mudança
- **THEN** o motivo vem nulo e o restante do bloco não muda

### Requirement: Item não alocado diz o quanto ficou de fora
O sistema SHALL informar, em cada tarefa não alocada pela geração, os minutos que ficaram de fora e o prazo, quando houver.

#### Scenario: Prazo estourado
- **WHEN** faltam 45 minutos de uma tarefa até o prazo
- **THEN** o item informa 45 minutos fora e a data do prazo

#### Scenario: Item sem esses dados
- **WHEN** o item é um hábito, veio de um ajuste manual ou é de um plano antigo
- **THEN** minutos fora e prazo vêm nulos

### Requirement: Motivo só para o dono
O motivo MUST seguir o mesmo controle de acesso do plano e MUST constar no export de dados do usuário.

#### Scenario: Plano de outro usuário
- **WHEN** um usuário pede o plano de outro
- **THEN** a resposta é 404 e nenhum motivo é exposto

#### Scenario: Export
- **WHEN** o usuário exporta os próprios dados
- **THEN** cada bloco exportado traz o motivo registrado
