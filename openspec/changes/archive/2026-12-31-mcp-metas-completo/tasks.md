# Tasks

## 1. Permissões do agente (#320)

- [x] 1.1 Liberar em `ROTAS_AGENTE` itens, evolução, `GET`/`POST` de lançamentos e `PATCH` de lançamento, com ids só UUID; verificar em `JwtAuthenticationFilterTest` e `DispositivoIT` que essas rotas passam, que `DELETE` de lançamento e `POST /objetivos/lote` respondem 403 "Agente sem permissão" e que o lançamento continua no banco
- [x] 1.2 Atualizar as listas "pode" e "não pode" em `McpAutorizarPage.tsx`; verificar em `McpAutorizarPage.test.tsx`

## 2. Tarefas vinculadas a metas (#320)

- [x] 2.1 Aceitar `objetivoIds` em `create_tarefa` e `update_tarefa` (design, decisão 1), com as regras na descrição; verificar em `server.test.ts` o corpo enviado com o campo ausente, lista, lista vazia, `null` e id inválido, e o repasse de 409 e 400 da API

## 3. Leitura, período e alvo (#320)

- [x] 3.1 Adicionar `list_itens_objetivo` e `evolucao_objetivo` ao cliente e às ferramentas; verificar com a matriz padrão (2xx, 400, 401 com refresh, 404, 409, 500/timeout, JSON inválido) em `api-client.rotina.test.ts`
- [x] 3.2 Aceitar `inicio` e `alvo` em `create_objetivo` e `update_objetivo`, e `ano` e `semPeriodo` em `list_objetivos`; verificar em `server.rotina.test.ts` ausente contra `null`, unidade e hábito juntos, valor 0 recusado sem requisição e a query gerada

## 4. Lançamentos (#320)

- [x] 4.1 Adicionar `list_lancamentos_objetivo`, `lancar_avanco_objetivo` e `corrigir_lancamento_objetivo` (design, decisão 3); verificar id gerado e informado, id presente no erro de tempo esgotado, data padrão às 23:30 em São Paulo, fonte em hábito (409) e ausência de ferramenta de remoção
- [x] 4.2 Atualizar `MCP_TOOL_NAMES` e a tabela do `mcp/README.md`, retirando itens e evolução da lista do que não é coberto; verificar pelo teste que compara os nomes registrados

## 5. Roteiro de sugestões (#321)

- [x] 5.1 Escrever `roteiro-meta.ts` com os passos de `mcp-sugestao-meta`; verificar em teste que cita as ferramentas de leitura antes da proposta e a espera antes da criação, e que cobre meta encerrada, falha na capacidade, item parecido, aprovação parcial e falha no meio
- [x] 5.2 Registrar o prompt `planejar_meta` e a ferramenta `roteiro_planejar_meta`; verificar com um cliente MCP em memória que os dois devolvem o mesmo texto, com e sem id, que id inválido é recusado e que nenhuma requisição sai para a API
- [ ] 5.3 Documentar no `mcp/README.md` como acionar o roteiro, com um exemplo; verificar o comando em um cliente com suporte a prompts

## 6. Integração

- [x] 6.1 Rodar `pnpm test:coverage` e `pnpm build` no MCP, `mvn test` e a cobertura do front; verificar tudo verde e elevar os limites para o novo piso
- [ ] 6.2 Com a stack local e um agente conectado, planejar uma meta de ponta a ponta: aprovar só parte das sugestões, conferir os vínculos no app e registrar um avanço
- [ ] 6.3 Repetir com a semana quase cheia e com um hábito parecido já existente; verificar que o agente avisa que não cabe e propõe vincular em vez de duplicar

## Workflow follow-up

- Implementar e arquivar `metas-periodo-alvo-planejamento` antes desta.
