# Spec Delta

## MODIFIED Requirements

### Requirement: Hábito de métrica sem duração
O hábito `METRICA` MUST exigir `unidade` (1 a 30 caracteres) e `metaDiaria` (inteiro de 1 a 100000) e MUST NOT aceitar `duracaoMinutos`. O hábito `TEMPO` MUST continuar exigindo `duracaoMinutos` e MUST NOT aceitar `unidade` nem `metaDiaria`.

#### Scenario: Criar hábito de métrica
- **WHEN** o usuário cria um hábito `METRICA` com `unidade` "páginas", `metaDiaria` 20 e `diasSemana`
- **THEN** a resposta é 201 com `tipo` = `METRICA`, `unidade` "páginas", `metaDiaria` 20 e `duracaoMinutos` nulo

#### Scenario: Meta inválida
- **WHEN** o usuário cria um hábito `METRICA` com `metaDiaria` 0, negativa ou 100001
- **THEN** a resposta é 400 com `title` "Alvo diário inválido" e propriedade `metaMaxima` = 100000
- **AND** nenhum hábito é criado

#### Scenario: Campos misturados
- **WHEN** o usuário cria um hábito `METRICA` com `duracaoMinutos`, ou um hábito `TEMPO` com `metaDiaria`
- **THEN** a resposta é 400 com `title` "Campos incompatíveis com o tipo do hábito"
- **AND** nenhum hábito é criado

#### Scenario: Unidade vazia ou longa
- **WHEN** o usuário cria um hábito `METRICA` com `unidade` em branco ou com 31 caracteres
- **THEN** a resposta é 400 e nenhum hábito é criado
