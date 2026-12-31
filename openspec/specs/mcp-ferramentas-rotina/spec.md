# mcp-ferramentas-rotina Specification

## Purpose
Permitir que um agente MCP consulte e mantenha hábitos, itens para decidir, projetos, objetivos e tags da conta autorizada, sem apagar nada.

## Requirements

### Requirement: Ferramentas de hábitos
O MCP SHALL expor ferramentas para listar, consultar, criar, editar, pausar, reativar e concluir hábitos, listar os hábitos de um dia, lançar ou definir o valor de métrica e consultar o histórico de um hábito.

#### Scenario: Marcar hábito
- **WHEN** o agente chama `concluir_habito` com o id de um hábito ainda não concluído no dia
- **THEN** o hábito é concluído e a resposta traz a execução e o XP

#### Scenario: Descobrir o id
- **WHEN** o agente chama `list_habitos_do_dia` sem data
- **THEN** recebe os hábitos de hoje (fuso de São Paulo) com id e situação

#### Scenario: Repetição de lançamento
- **WHEN** o agente lê a descrição de `lancar_metrica_habito`
- **THEN** ela avisa que repetir a chamada soma de novo e indica `definir_valor_metrica_habito` para retentar

### Requirement: Ferramentas de decidir
O MCP SHALL expor ferramentas para listar, consultar, criar, editar e promover a tarefa itens de decidir.

#### Scenario: Adicionar item
- **WHEN** o agente chama `create_decidir` só com `titulo`
- **THEN** o item é criado e devolvido com id

#### Scenario: Promover
- **WHEN** o agente chama `promover_decidir` para um item não promovido
- **THEN** uma tarefa é criada a partir dele

#### Scenario: Promover duas vezes
- **WHEN** o item já foi promovido
- **THEN** a ferramenta devolve erro com o status e o `title` da API, sem criar outra tarefa

### Requirement: Ferramentas de projetos, objetivos e tags
O MCP SHALL expor ferramentas para listar, consultar, criar, editar, arquivar e reativar projetos; listar, consultar, criar, editar, concluir, arquivar e reabrir objetivos; e listar, criar e editar tags. `update_projeto` MUST NOT aceitar campos da integração GitHub.

#### Scenario: Vincular tarefa a projeto
- **WHEN** o agente chama `list_projetos` e usa o id em `create_tarefa`
- **THEN** a tarefa é criada no projeto

#### Scenario: Concluir objetivo concluído
- **WHEN** o agente chama `concluir_objetivo` para um objetivo `CONCLUIDO`
- **THEN** recebe o erro `409` da API e o objetivo não muda

#### Scenario: Lista vazia
- **WHEN** a conta não tem tags e o agente chama `list_tags`
- **THEN** recebe uma lista vazia, sem erro

### Requirement: Ferramentas não destrutivas e com erro identificável
Nenhuma ferramenta nova SHALL excluir ou restaurar registros. Entrada inválida MUST ser recusada antes de chamar a API; erro da API MUST chegar ao agente com status e corpo, sem tokens.

#### Scenario: Sem exclusão
- **WHEN** o agente lista as ferramentas
- **THEN** não há ferramenta de exclusão ou restauração

#### Scenario: Id inválido
- **WHEN** o agente passa um id que não é UUID
- **THEN** a chamada é recusada sem requisição à API

#### Scenario: Registro de outro usuário
- **WHEN** o agente usa o id de um registro de outra conta
- **THEN** recebe `404` e nada é alterado

#### Scenario: Sessão expirada
- **WHEN** não há sessão válida nem refresh
- **THEN** recebe `AUTH_REQUIRED` com a instrução de login

### Requirement: Metas nas descrições, nomes estáveis
Os títulos e as descrições das ferramentas do MCP MUST chamar o módulo de "meta". Os nomes das ferramentas (`list_objetivos`, `create_objetivo` e as demais) e dos campos (`objetivoIds`) MUST NOT mudar, para não quebrar agentes já configurados.

#### Scenario: Descrição usa meta
- **WHEN** o agente lista as ferramentas
- **THEN** `create_objetivo` tem a descrição "Cria uma meta."

#### Scenario: Nome antigo continua funcionando
- **GIVEN** um agente configurado antes da mudança
- **WHEN** chama `list_objetivos`
- **THEN** recebe as metas da conta, no mesmo formato de antes
