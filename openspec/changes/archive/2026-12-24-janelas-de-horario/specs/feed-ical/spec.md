## MODIFIED Requirements

### Requirement: Blocos do plano aprovado
O feed MUST incluir os blocos (tarefa e hábito) do plano aprovado vigente de cada dia, de hoje em BRT em diante. Bloco com horário atribuído MUST sair nesse horário BRT, ignorando `inicioDia`; bloco que não coube na janela MUST ficar fora do feed. Para os demais, sem `inicioDia`, cada bloco MUST ser um evento de dia inteiro com a duração no título. Com `inicioDia`, os blocos MUST ser empilhados na ordem do plano a partir desse horário BRT, cada um com a sua duração.

#### Scenario: Dia inteiro
- **GIVEN** um bloco "Estudar" de 45 min e nenhum horário configurado
- **WHEN** o feed é pedido
- **THEN** há um evento de data (sem hora) no dia do plano com título "Estudar (45 min)"

#### Scenario: Horários empilhados em BRT
- **GIVEN** `inicioDia` 09:00 e blocos de 45 e 30 min
- **WHEN** o feed é pedido
- **THEN** os eventos vão de 09:00 a 09:45 e de 09:45 a 10:15 em BRT (12:00Z a 13:15Z)

#### Scenario: Só o plano aprovado vigente
- **GIVEN** um dia com rascunho e versões aprovadas antigas
- **WHEN** o feed é pedido
- **THEN** só os blocos da maior versão aprovada aparecem

#### Scenario: Virada do dia
- **GIVEN** um plano de ontem e um de hoje, às 23:30 BRT
- **WHEN** o feed é pedido
- **THEN** o de hoje aparece e o de ontem não

#### Scenario: Bloco com horário
- **GIVEN** um bloco de 60 min às 19:00 e `inicioDia` 09:00
- **THEN** o evento vai de 19:00 a 20:00 em BRT

#### Scenario: Bloco fora da janela
- **GIVEN** um bloco que não coube na janela
- **THEN** ele não aparece no feed

