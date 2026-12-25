# consultas-em-listagens Specification

## Purpose

Garante que as listagens principais continuem rápidas com volume real, sem consultas ao banco por item listado.

## Requirements

### Requirement: Número de consultas independe do número de itens
O sistema SHALL executar, para cada listagem principal (tarefas, hábitos, hábitos do dia, panorama de hábitos, projetos, objetivos, itens a decidir, execuções do dia, plano e calendário), o mesmo número de consultas ao banco com 2 ou com 10 itens com vínculos.

#### Scenario: Listagem com mais itens
- **GIVEN** um usuário com 2 itens, cada um com seus próprios vínculos, e a contagem de consultas da listagem
- **WHEN** ele passa a ter 10 itens e pede a mesma listagem
- **THEN** a resposta traz os 10 itens com os vínculos corretos
- **AND** o número de consultas é igual ao anterior

#### Scenario: Dados de outro usuário
- **GIVEN** outro usuário com muitos itens
- **WHEN** o usuário pede a própria listagem
- **THEN** recebe apenas os próprios itens, com o mesmo número de consultas de antes

#### Scenario: Itens excluídos
- **GIVEN** um usuário com itens soft-deleted
- **WHEN** ele pede a listagem padrão
- **THEN** os excluídos não aparecem e não aumentam o número de consultas

#### Scenario: Lista vazia
- **GIVEN** um usuário sem itens
- **WHEN** ele pede a listagem
- **THEN** recebe 200 com lista vazia, sem consultar vínculos por item

### Requirement: Conteúdo das listagens preservado
A redução de consultas MUST NOT alterar o conteúdo, a ordem, a paginação nem os erros das listagens.

#### Scenario: Hábitos com dias e lembretes
- **WHEN** hábitos com dias da semana e lembretes diferentes são listados
- **THEN** cada um traz exatamente os seus dias e lembretes

#### Scenario: Sem autenticação
- **WHEN** uma listagem é pedida sem token válido
- **THEN** responde 401
