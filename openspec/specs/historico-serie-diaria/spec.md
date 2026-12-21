# historico-serie-diaria Specification

## Purpose
Entregar numa só chamada os resumos dos 7 dias de uma semana, para o gráfico e a tabela do histórico sem 7 requisições extras.

## Requirements

### Requirement: Série diária da semana
`GET /historico/semana/dias?inicio=YYYY-MM-DD` MUST devolver 7 resumos (segunda a domingo, em BRT) com data, tarefas finalizadas, blocos concluídos, minutos trabalhados e XP ganho, calculados com a mesma regra de `/historico/dia`. Dias sem atividade MUST vir com zeros. Só dados do usuário autenticado MUST ser considerados.

#### Scenario: Semana com atividade parcial
- **WHEN** a semana tem atividade só na terça
- **THEN** a resposta tem 7 itens, a terça com valores e os demais com zeros

#### Scenario: Início não é segunda-feira
- **WHEN** `inicio` não é uma segunda-feira
- **THEN** responde 400 com `title` do erro de semana inválida

#### Scenario: Data malformada ou ausente
- **WHEN** `inicio` falta ou não é uma data
- **THEN** responde 400 e nada é calculado

#### Scenario: Virada de semana em BRT
- **WHEN** um bloco é concluído às 23:30 BRT de domingo
- **THEN** ele conta no domingo da semana corrente, não na segunda seguinte

#### Scenario: Dados de outro usuário
- **WHEN** outro usuário tem atividade na mesma semana
- **THEN** os valores devolvidos ignoram essa atividade

#### Scenario: Soma coerente com o resumo semanal
- **WHEN** os 7 itens são somados
- **THEN** o total é igual ao de `/historico/semana` para o mesmo `inicio`

#### Scenario: Sem autenticação
- **WHEN** a chamada não traz token válido
- **THEN** responde 401
