# Tasks

Cada ferramenta precisa de 1 cenário feliz, 3 de anomalia e 3 de erro (AGENTS.md), somando testes de cliente, de servidor e do backend; usar `it.each` para a matriz comum.

## 1. Backend: escopo e restrições do agente

- [x] 1.1 Liberar as 32 rotas em `ROTAS_AGENTE` e verificar em `JwtAuthenticationFilterTest` que cada uma passa e que `DELETE` de hábito, decidir e tag, reservas, restore, ordem e integrações dão 403
- [x] 1.2 Atualizar `DispositivoIT` (hoje espera 403 em `GET /projetos`) e verificar `403` "Agente sem permissão" nas exclusões, com o registro intacto
- [x] 1.3 Marcar a requisição de agente no filtro e recusar conclusão repetida com 409 "Hábito já concluído"; verificar em IT: repetição sem XP novo, outra data aceita, web aceita a segunda, hábito de outro usuário 404
- [x] 1.4 Recusar campos do GitHub no `PATCH /projetos/{id}` de agente; verificar em IT os quatro campos, `githubRepoId: null`, projeto intacto e web sem mudança
- [x] 1.5 Rodar `cd backend && mvn test`, confirmar que passa e que `contract/openapi.json` não mudou

## 2. MCP: ferramentas

- [x] 2.1 Hábitos: 11 métodos no cliente e ferramentas, com os cenários; verificar com `pnpm test`
- [x] 2.2 Decidir: 5 ferramentas com os cenários; verificar com `pnpm test`
- [x] 2.3 Projetos: 6 ferramentas sem campos do GitHub, com os cenários; verificar com `pnpm test`
- [x] 2.4 Objetivos: 7 ferramentas com os cenários; verificar com `pnpm test`
- [x] 2.5 Tags: 3 ferramentas com os cenários; verificar com `pnpm test`
- [x] 2.6 Atualizar `MCP_TOOL_NAMES`, o teste da superfície (sem exclusão) e o README (tabela, fora de escopo, permissões do agente); verificar `pnpm typecheck` e `pnpm test:coverage`, elevando o limite em `vitest.config.ts` para o novo piso

## 3. Tela de autorização

- [x] 3.1 Atualizar as listas "pode" e "não pode" de `McpAutorizarPage.tsx` e o teste; verificar com `npm run test:coverage` e `npm run build`

## 4. Integração

- [x] 4.1 Com a stack local, autorizar um agente por código e exercitar uma ferramenta de cada área, a repetição de `concluir_habito` e um `DELETE` negado; registrar o resultado
- [ ] 4.2 Benchmark antes do PR: não executado, dispensado pelo usuário
