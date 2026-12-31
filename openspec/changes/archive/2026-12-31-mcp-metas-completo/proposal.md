# Proposal

## Why

Pelo MCP, o agente cria metas, mas não vincula tarefas a elas, não lê itens nem evolução e não registra avanço (issue #320). E quem sabe a meta muitas vezes não sabe o que fazer toda semana: falta um roteiro para o agente propor hábitos e tarefas que caibam na rotina (issue #321).

## What Changes

**Acesso completo às metas (#320)**
- `create_tarefa` e `update_tarefa` aceitam `objetivoIds`. Editar sem enviar o campo mantém os vínculos.
- Ferramentas novas: `list_itens_objetivo`, `evolucao_objetivo`, `list_lancamentos_objetivo`, `lancar_avanco_objetivo` e `corrigir_lancamento_objetivo`.
- `create_objetivo` e `update_objetivo` aceitam início e alvo. `list_objetivos` aceita `ano` e `semPeriodo`.
- O backend libera ao agente as rotas dessas ferramentas. **Remover lançamento e criar metas em lote continuam negados.**
- A tela de autorização passa a dizer que o agente registra avanço.

**Roteiro de sugestões (#321)**
- Prompt MCP `planejar_meta`, que a pessoa aciona, e ferramenta `roteiro_planejar_meta`, que devolve o mesmo texto para o agente encontrá-lo na conversa.
- O roteiro manda ler a meta, os hábitos atuais e a capacidade; propor itens com motivo, duração e dias ou prazo; esperar a aprovação, que pode ser parcial; e só então criar os itens aprovados, já vinculados.

**Fora do escopo:** IA no backend, sugestões pendentes no app, ferramenta que remova lançamentos e metas em lote pelo agente.

**Dependência:** `metas-periodo-alvo-planejamento` implementada e arquivada antes. `objetivoIds`, itens e evolução já existem na API.

## Capabilities

### New Capabilities

- `mcp-sugestao-meta`: roteiro para o agente propor hábitos e tarefas de uma meta e criar só o que for aprovado.

### Modified Capabilities

- `mcp-ferramentas-rotina`: vínculo de tarefas a metas, leitura de itens e evolução, início, alvo, filtros e lançamentos.
- `mcp-autorizacao-dispositivo`: rotas de itens, evolução e lançamentos na lista do que o agente acessa.
- `ui-mcp-autorizacao`: a lista de permissões cita registrar avanço em metas.

## Impact

- **MCP:** `server.ts`, `ferramentas-rotina.ts`, `api-client.ts`, um arquivo novo com o roteiro, testes e `README.md`.
- **Backend:** `ROTAS_AGENTE` em `JwtAuthenticationFilter` e `DispositivoIT`.
- **Frontend web:** `mcp/McpAutorizarPage.tsx`.
- **Contrato:** nenhum formato novo; usa os tipos gerados pela change anterior.
- **Segurança:** agentes já autorizados ganham as rotas novas sem novo consentimento. São do mesmo tipo das atuais: ler e escrever metas do próprio usuário, sem excluir.
