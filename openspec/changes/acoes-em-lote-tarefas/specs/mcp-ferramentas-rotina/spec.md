# Spec Delta

## MODIFIED Requirements

### Requirement: Ferramentas não destrutivas e com erro identificável
Nenhuma ferramenta unitária nova SHALL excluir ou restaurar registros. A ferramenta de ações em lote de tarefas MUST NOT excluir nem restaurar em lote. Entrada inválida MUST ser recusada antes de chamar a API; erro da API MUST chegar ao agente com status e corpo, sem tokens.

#### Scenario: Sem exclusão
- **WHEN** o agente lista as ferramentas
- **THEN** não há ferramenta de exclusão ou restauração unitária (`delete_tarefa`, `restore_tarefa`)

#### Scenario: Lote sem exclusão nem restauração
- **WHEN** o agente chama a ferramenta de lote com `EXCLUIR` ou `RESTAURAR`
- **THEN** a ação é recusada e nenhuma tarefa é excluída ou restaurada

#### Scenario: Id inválido
- **WHEN** o agente passa um id que não é UUID
- **THEN** a chamada é recusada sem requisição à API

#### Scenario: Registro de outro usuário
- **WHEN** o agente usa o id de um registro de outra conta
- **THEN** recebe `404` e nada é alterado

#### Scenario: Sessão expirada
- **WHEN** não há sessão válida nem refresh
- **THEN** recebe `AUTH_REQUIRED` com a instrução de login
