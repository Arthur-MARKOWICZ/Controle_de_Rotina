# janelas-horario Specification

## Purpose
Permite ao usuário dizer em que horários de cada dia da semana está disponível, para o plano posicionar os blocos dentro deles.

## Requirements

### Requirement: Cadastrar janelas por dia da semana
`PUT /capacidades/janelas` MUST substituir todas as janelas do próprio usuário pelas enviadas (`diaSemana`, `inicio`, `fim` em HH:mm, hora BRT), e `GET` MUST devolvê-las ordenadas por dia e início. Cada dia aceita até 6 janelas, de pelo menos 30 minutos, sem sobreposição. Lista vazia MUST apagar todas.

#### Scenario: Gravar e ler
- **WHEN** o usuário envia segunda 07:00–08:00 e segunda 19:00–22:00
- **THEN** a resposta é 200 e o `GET` devolve as duas nessa ordem

#### Scenario: Janelas encostadas
- **WHEN** o usuário envia 18:00–19:00 e 19:00–20:00 no mesmo dia
- **THEN** a resposta é 200

#### Scenario: Entrada inválida
- **WHEN** há sobreposição, `fim` não é depois de `inicio`, duração menor que 30 minutos, mais de 6 no dia, campo ausente ou hora malformada
- **THEN** a resposta é 400 e as janelas anteriores continuam iguais

#### Scenario: Isolamento e sessão
- **WHEN** um usuário grava ou apaga janelas, ou alguém chama sem sessão (401)
- **THEN** as janelas de outros usuários não mudam

### Requirement: Janela limita a capacidade do dia
Em um dia cujo dia da semana tem janela e que tem capacidade declarada, a capacidade disponível MUST ser o menor valor entre a declarada e o total das janelas menos os compromissos do Google, nunca abaixo de zero. Janela MUST NOT criar capacidade onde nenhuma foi declarada. A redução causada pelo tamanho das janelas MUST ser informada em `minutosForaDasJanelas`.

#### Scenario: Janela menor que a capacidade
- **GIVEN** 4h declaradas e janela 19:00–22:00
- **THEN** os blocos gerados somam no máximo 180 minutos e `minutosForaDasJanelas` é 60

#### Scenario: Capacidade menor que a janela
- **GIVEN** 2h declaradas e janelas somando 5h
- **THEN** a capacidade disponível é 120 e `minutosForaDasJanelas` é 0

#### Scenario: Dia sem janela
- **GIVEN** janelas só na segunda
- **WHEN** o plano de terça é gerado
- **THEN** a capacidade é a mesma de hoje e nenhum bloco tem horário nem aviso

#### Scenario: Sem janelas configuradas
- **GIVEN** um usuário sem nenhuma janela
- **THEN** plano, calendário e feed se comportam como antes da mudança

### Requirement: Blocos gerados recebem horário
Em dia com janela, cada bloco, na ordem do plano, MUST ir para o primeiro espaço livre em que cabe inteiro, e MUST informar `horaInicio` (HH:mm). Bloco que não cabe em nenhum MUST continuar no plano sem `horaInicio` e com `foraDaJanela: true`. A geração MUST NOT dividir um bloco sozinha nem falhar por causa disso.

#### Scenario: Empilhamento
- **GIVEN** janela 19:00–22:00 e blocos de 90 e 60 minutos
- **THEN** começam às 19:00 e às 20:30

#### Scenario: Preenche a janela seguinte
- **GIVEN** janelas 07:00–08:00 e 19:00–22:00 e um bloco de 90 minutos
- **THEN** ele começa às 19:00

#### Scenario: Não cabe em nenhuma
- **GIVEN** janelas 07:00–08:00 e 19:00–20:00 e um bloco de 90 minutos
- **THEN** o bloco vem sem `horaInicio` e com `foraDaJanela: true`

### Requirement: Horários estáveis depois de gerados
Horário já atribuído MUST NOT mudar por mudança de janelas, leitura do Google, adição ou remoção de bloco. Adicionar um bloco MUST posicioná-lo no primeiro espaço livre; remover um bloco MUST tentar posicionar os que estavam fora da janela. Mudar janelas de um dia com plano aprovado MUST gerar nova proposta, como a mudança de capacidade. Bloco criado por execução avulsa MUST ficar sem horário e sem aviso.

#### Scenario: Remover libera espaço
- **GIVEN** um rascunho com um bloco fora da janela
- **WHEN** o usuário remove um bloco e abre espaço suficiente
- **THEN** o que estava fora recebe horário e os demais não mudam

#### Scenario: Mudar janelas depois de aprovar
- **GIVEN** um plano aprovado com horários
- **WHEN** o usuário muda a janela desse dia da semana
- **THEN** o plano aprovado não muda e surge uma nova proposta em rascunho

### Requirement: Dividir um bloco que não coube
`POST /planos/{planoId}/blocos/{blocoId}/dividir` MUST, em rascunho corrente, repartir um bloco de tarefa fora da janela nos espaços livres, em ordem, com cada parte de pelo menos 30 minutos e a soma igual à duração original. O bloco informa `podeDividir: true` só quando isso é possível. Os outros blocos MUST NOT mudar.

#### Scenario: Dividir em duas janelas
- **GIVEN** janelas 07:00–08:00 e 19:00–20:00 e um bloco de 90 minutos fora da janela
- **WHEN** o usuário manda dividir
- **THEN** o plano passa a ter 60 minutos às 07:00 e 30 às 19:00, da mesma tarefa

#### Scenario: Não há como dividir
- **GIVEN** um bloco de hábito, um bloco que já tem horário, ou espaço livre insuficiente em partes de 30 minutos
- **WHEN** o usuário manda dividir
- **THEN** a resposta é 409 com `$.title` "Bloco não pode ser dividido" e o plano não muda

#### Scenario: Chamada repetida
- **WHEN** a mesma divisão é pedida duas vezes, inclusive ao mesmo tempo
- **THEN** o bloco é dividido uma única vez e a outra chamada responde 409

#### Scenario: Plano aprovado, alheio ou bloco inexistente
- **WHEN** o plano não é rascunho corrente (409), ou plano ou bloco não são do usuário (404)
- **THEN** nada muda

### Requirement: Janelas no ciclo de vida da conta
O export de dados MUST incluir as janelas, e a exclusão da conta MUST apagá-las.

#### Scenario: Excluir conta
- **WHEN** o usuário exclui a conta
- **THEN** não resta janela dele
