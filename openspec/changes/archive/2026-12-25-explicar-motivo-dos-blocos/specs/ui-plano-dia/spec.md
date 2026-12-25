# Spec Delta

## ADDED Requirements

### Requirement: Motivo visível em cada bloco
Todo bloco do plano, em rascunho ou aprovado, MUST mostrar em texto o motivo registrado. O prazo MUST ser descrito em relação à data do plano, não a hoje. Sem motivo registrado, o bloco MUST dizer "Motivo não registrado".

#### Scenario: Prazo relativo ao dia do plano
- **WHEN** o plano é de 10/03, a tarefa é de prioridade alta com prazo em 12/03 e restavam 2h
- **THEN** o bloco mostra "Prazo 2 dias depois deste dia · prioridade alta · restavam 2h a planejar"

#### Scenario: Atrasada
- **WHEN** o motivo registra a tarefa como atrasada
- **THEN** o texto diz que ela estava atrasada

#### Scenario: Reserva de projeto
- **WHEN** a origem é reserva de projeto
- **THEN** o texto começa por "Reserva do projeto" com o nome do projeto

#### Scenario: Hábito, manual e avulso
- **WHEN** a origem é hábito do dia, adicionado ou iniciado fora do plano
- **THEN** o texto é, respectivamente, "Hábito de <dia da semana>", "Adicionado por você" ou "Iniciado fora do plano"

#### Scenario: Plano aprovado
- **WHEN** o plano já foi aprovado
- **THEN** os motivos continuam visíveis

#### Scenario: Plano antigo
- **WHEN** o bloco não tem motivo registrado
- **THEN** aparece "Motivo não registrado", sem texto inventado a partir dos dados atuais

### Requirement: Ações por item que não coube
Cada item que não coube MUST dizer o que ficou de fora e MUST ter um link para abrir a tarefa ou o hábito.

#### Scenario: Com prazo
- **WHEN** o item informa 45 minutos fora e prazo 12/03
- **THEN** o aviso mostra "45 min fora até o prazo 12/03" e o link abre o detalhe da tarefa

#### Scenario: Sem dados de saldo
- **WHEN** o item não informa minutos fora
- **THEN** o aviso mantém a duração e "não coube na capacidade", com o link

#### Scenario: Plano aprovado
- **WHEN** o plano aprovado tem item que não coube
- **THEN** o link aparece e o botão "Adicionar" não
