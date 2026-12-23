# Proposal

## Why

O agente MCP gerencia tarefas, plano, execução e histórico, mas não hábitos, projetos, objetivos, decidir nem tags (issue #223). Há um furo atual: `add_bloco_plano` aceita `habitoId` e `create_tarefa` aceita `projetoId`, e o agente não tem como descobrir nenhum dos dois.

## What Changes

- 32 ferramentas novas no MCP:
  - Hábitos (11): `list_habitos`, `get_habito`, `list_habitos_do_dia`, `create_habito`, `update_habito`, `pausar_habito`, `reativar_habito`, `concluir_habito`, `lancar_metrica_habito`, `definir_valor_metrica_habito`, `historico_habito`
  - Decidir (5): `list_decidir`, `get_decidir`, `create_decidir`, `update_decidir`, `promover_decidir`
  - Projetos (6): `list_projetos`, `get_projeto`, `create_projeto`, `update_projeto`, `arquivar_projeto`, `reativar_projeto`
  - Objetivos (7): `list_objetivos`, `get_objetivo`, `create_objetivo`, `update_objetivo`, `concluir_objetivo`, `arquivar_objetivo`, `reabrir_objetivo`
  - Tags (3): `list_tags`, `create_tag`, `update_tag`
- A allowlist do agente no backend passa a liberar as 32 rotas correspondentes. Agentes já conectados ganham o acesso sem nova autorização.
- Para sessão de agente, o backend recusa concluir um hábito já concluído no dia (evita XP repetido em retentativa) e recusa alterar campos do GitHub no projeto.
- A tela `/mcp/autorizar` e o README do MCP passam a descrever as novas permissões.

Fora do escopo: excluir e restaurar qualquer coisa, reordenar, reservas e esperas de projeto, panorama de hábitos, histórico de métrica, iniciar execução de hábito, itens e evolução de objetivo, integrações e tiers de conta (#271).

## Capabilities

### New Capabilities

- `mcp-ferramentas-rotina`: o que as ferramentas MCP de hábitos, decidir, projetos, objetivos e tags fazem e como respondem a erros.

### Modified Capabilities

- `mcp-autorizacao-dispositivo`: o escopo do agente passa a incluir as rotas novas, com as duas restrições.
- `ui-mcp-autorizacao`: a tela de autorização lista as permissões novas.

## Impact

- `mcp/src/server.ts`, `mcp/src/api-client.ts`, testes e `mcp/README.md`.
- Backend: `JwtAuthenticationFilter`, controllers de hábito e projeto, serviço de conclusão avulsa de hábito e testes.
- Frontend: `McpAutorizarPage.tsx` e teste.
- Sem endpoint, DTO, migração ou dependência nova; o contrato OpenAPI não muda.
