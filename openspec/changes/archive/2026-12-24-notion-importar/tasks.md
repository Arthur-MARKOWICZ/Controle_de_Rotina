# Tarefas

## 1. Conexão (backend)

- [x] 1.1 Criar a migração (`notion_conexao`, `tarefa.notion_page_id` e unicidade por usuário) com o próximo número livre sobre a main atualizada; verificar com um IT que sobe o Flyway.
- [x] 1.2 Criar `NotionClient` (busca, esquema, consulta paginada com `filter_properties`, 429, erros) com testes 1+3+3 contra servidor simulado.
- [x] 1.3 Criar propriedades, cifrador, entidade, serviço e `GET/PUT/DELETE /integracoes/notion`, exceções e `APP_NOTION_TOKEN_ENCRYPTION_KEY` em `application.yml`, `.env.example` e README; verificar IT com status e `$.title` de cada erro, isolamento entre usuários e token ausente das respostas.
- [x] 1.4 Incluir a conexão (sem token) e o id da página no export da conta; verificar no teste de export e que excluir a conta apaga a conexão.

## 2. Prévia e importação (backend)

- [x] 2.1 Implementar a função de planejamento (avisos, prazo, estimativa, conclusão, já importada, limites); verificar testes unitários com `Clock` fixo cobrindo cada cenário da spec, inclusive meia-noite em BRT.
- [x] 2.2 Implementar `GET /bases`, `GET /bases/{id}/colunas`, `POST /previa` e `POST /importacoes`; verificar IT de reimportação, tarefa apagada, concorrência (409 sem resíduo), falha no meio da paginação e 500 linhas (tempo registrado).
- [x] 2.3 Regenerar o contrato (`ContratoOpenApiIT -Dcontrato.atualizar=true`, `gerar:contrato` no front e no MCP); verificar `mvn test`, `npm run build` e `pnpm test` do MCP.

## 3. Card (front)

- [x] 3.1 Criar `integracaoNotionApi.ts` com a matriz padrão de testes (2xx, 400, 401 com refresh, 404, 409, 500, HTML do proxy).
- [x] 3.2 Criar `NotionIntegracaoCard` conforme a opção 1, a rota `/perfil/integracoes/notion`, o item no menu e os estilos com os tokens existentes; verificar testes 1+3+3 com `vi.mocked`, `npm run build` e `npm run test:coverage`.
- [x] 3.3 Atualizar a página de privacidade (token guardado cifrado, o que é lido do Notion); verificar no teste da página.

## 4. Verificação ponta a ponta

- [ ] 4.1 Com o app local e uma base real (token colado pelo próprio usuário), conferir prévia, importação, reimportação, grupo de concluídos e largura de 375 px.
- [ ] 4.2 Subir os limites de cobertura para o novo piso e rodar `infra/benchmark/benchmark.sh`, sem atualizar o baseline.
