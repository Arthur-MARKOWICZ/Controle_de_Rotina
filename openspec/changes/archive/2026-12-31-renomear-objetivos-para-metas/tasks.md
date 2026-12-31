# Tasks

## 1. Erros da API

- [x] 1.1 Trocar `title` e `detail` em `shared/exception/ObjetivoNaoEncontradoException`, `ObjetivoJaConcluidoException`, `ObjetivoJaArquivadoException`, `ObjetivoJaAtivoException`, `ObjetivoArquivadoException`, `ObjetivoNaoAtivoException` e `SubtarefaObjetivoException` pelos textos da spec `objetivo`; atualizar os testes que conferem `$.title` e verificar com `mvn test -Dtest='Objetivo*,Tarefa*,Projeto*,Habito*,HabitoIT'`
- [x] 1.2 Trocar `MetaDiariaInvalidaException` para "Alvo diário inválido" e "Informe um alvo entre 1 e 100000.", mantendo a propriedade `metaMaxima`; verificar em `HabitoIT` o 400 com o novo `$.title`, `$.metaMaxima` = 100000 e nenhum hábito criado

## 2. Rotas da web

- [x] 2.1 Mover as rotas da tela para `/metas`, `/metas/nova`, `/metas/:id` e `/metas/:id/editar` em `App.tsx` e atualizar todos os `Link`/`navigate` de `objetivo/`, `historico/`, `marco/` e formulários; verificar que as chamadas em `objetivoApi.ts` continuam em `/objetivos` e que os testes das páginas passam
- [x] 2.2 Criar o redirecionamento de `/objetivos/*` (design, decisão 2) com teste de ≥ 7 cenários: lista, `nova`, detalhe, `editar`, `?visao=encerrados&page=1`, `?status=CONCLUIDO` antigo, `state` preservado e Voltar sem laço
- [x] 2.3 Atualizar `AppShell.tsx`, `MenuMais.tsx`, `PaletaComandos.tsx`, `atalhos.ts` e `documentTitle.ts` para `/metas` e os novos títulos; verificar pelos testes de cada arquivo, incluindo "detalhe e drawer são a mesma página"
- [x] 2.4 Registrar em `API_PROXY.md` que `/metas` é só tela e `/objetivos` segue no proxy; verificar com `npm run dev` que recarregar `/metas/:id` abre a tela e que a API responde JSON

## 3. Textos da web

- [x] 3.1 Trocar os textos de `objetivo/` (títulos, toasts, confirmações, vazios, erros, seletor) e os rótulos de status e datas no feminino; verificar pelos testes de `ObjetivosPage`, `ObjetivoDetalhePage`, `ObjetivoDrawer`, `ObjetivoCard`, `ObjetivoPicker` e `objetivoApi`
- [x] 3.2 Trocar os textos em `ajuda/conteudoAjuda.ts` (mantendo o id `objetivos` e incluindo "objetivo" nas palavras-chave da busca), `legal/PrivacidadePage.tsx`, `mcp/McpAutorizarPage.tsx` e `marco/VisaoMarcos.tsx`; verificar pelos testes dessas telas e que buscar "objetivo" na ajuda ainda acha a seção
- [x] 3.3 Trocar "meta" por "alvo" em `habito/` (`HabitoCampos`, `habitoForm`, `metrica`, `HabitoCard`, `MinutosHabitoDialog`, `HabitoHistoricoSecao`, `resultadoConclusaoHabito`); verificar pelos testes de hábito e de conclusão

## 4. Android

- [x] 4.1 Trocar os textos em `HabitoFormTela`, `HabitoFormViewModel`, `ValidacaoHabito`, `Regras` e `ConclusaoAnimacao`; verificar com `./gradlew :shared:jvmTest` que selo, validação e mensagem são iguais aos da web

## 5. MCP

- [x] 5.1 Trocar `title` e `description` das ferramentas de objetivos e citar "meta" onde `objetivoIds` aparece, sem mudar nomes nem esquemas; atualizar `mcp/README.md`; verificar em `server.rotina.test.ts` que `MCP_TOOL_NAMES` é idêntico ao anterior e que nenhuma descrição contém "objetivo" fora dos nomes de campo e ferramenta

## 6. Integração

- [x] 6.1 Buscar `objetivo` e `meta` nos textos de `frontend/`, `mobile/`, `mcp/` e `backend/src/main`; verificar que sobraram só nomes internos e as exceções da proposta
- [x] 6.2 Rodar as quatro suítes com cobertura e `npm run build` do front; verificar tudo verde e os limites respeitados
- [x] 6.3 Conferir no navegador, em 1280×720 e 375 px: menu, lista, detalhe, drawer, `G` `O` e um link `/objetivos/:id` antigo

## Workflow follow-up

- Antes de arquivar, arquivar as cinco changes listadas em "Dependência" na proposta, na ordem.
- Desbloqueia `metas-periodo-alvo-planejamento`.
