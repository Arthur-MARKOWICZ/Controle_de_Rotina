# Spec Delta

## Purpose

Expõe no MCP uma ferramenta de ações em lote em tarefas, reusando o endpoint de lote da API, com ids ou filtro e retorno de aplicadas e falhas.

## ADDED Requirements

### Requirement: Ferramenta de ações em lote
O MCP SHALL expor uma ferramenta que chama `POST /tarefas/lote` com uma ação, seleção por `ids` ou `filtro`, e os campos da ação. A ferramenta MUST aceitar só `ALTERAR_PRAZO`, `ALTERAR_PROJETO`, `ADICIONAR_TAGS`, `REMOVER_TAGS` e `CONCLUIR`. O agente MCP MUST NOT executar `EXCLUIR` nem `RESTAURAR` em lote. A entrada MUST ser validada antes da API. A resposta MUST devolver aplicadas e falhas. UUID inválido MUST ser recusado sem chamar a API.

#### Scenario: Lote por ids
- **WHEN** o agente chama a ferramenta com ids válidos e a ação de alterar prazo
- **THEN** a ferramenta devolve as tarefas aplicadas

#### Scenario: Lote por filtro
- **WHEN** o agente chama a ferramenta só com filtro
- **THEN** a API recebe o filtro e a ferramenta devolve o resultado do lote

#### Scenario: Filtro com datas e excluídas
- **WHEN** o agente envia `criadoDe`, `criadoAte`, `atualizadoDe`, `atualizadoAte` ou `incluirDeletadas`
- **THEN** a ferramenta encaminha esses campos no filtro da API

#### Scenario: Falha parcial
- **WHEN** a API aplica parte do lote
- **THEN** a ferramenta devolve aplicadas e falhas com id, título e motivo

#### Scenario: UUID inválido
- **WHEN** o agente passa um id que não é UUID
- **THEN** a chamada é recusada sem requisição à API

#### Scenario: Sem ids nem filtro
- **WHEN** o agente omite ids e filtro
- **THEN** a chamada é recusada sem requisição à API

#### Scenario: Erro da API
- **WHEN** a API responde 400 de lote inválido
- **THEN** a ferramenta devolve o status e o corpo do erro

#### Scenario: Sessão expirada
- **WHEN** não há sessão válida
- **THEN** a ferramenta devolve AUTH_REQUIRED

#### Scenario: Excluir ou restaurar recusado
- **WHEN** o agente pede `EXCLUIR` ou `RESTAURAR` em lote
- **THEN** a ferramenta recusa a ação sem alterar tarefas
