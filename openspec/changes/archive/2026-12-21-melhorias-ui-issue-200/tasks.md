## 1. Backend: URL de gerenciamento e série diária

- [x] 1.1 `GithubAppClient`: ler `html_url` e `account.type` em `buscarInstalacao` (`InstalacaoGithub` ganha `htmlUrl` e `tipoConta`). Verificar: teste unitário com resposta com e sem `html_url`.
- [x] 1.2 `IntegracaoGithubService.urlGerenciar` + `GET /integracoes/github/gerenciar` + `UrlGerenciarGithubResponse`. Verificar: IT com ≥1 feliz (pessoal), organização, e erros 409 (não conectado e 404 do GitHub), 503, 502 e 401, conferindo `status` e `$.title`.
- [x] 1.3 `HistoricoService.semanaPorDia` + `GET /historico/semana/dias?inicio=`. Verificar: IT com semana parcial, início não segunda (400), data malformada (400), virada 23:30 BRT com `Clock` fixo, isolamento entre usuários, soma igual a `/historico/semana`, 401.
- [x] 1.4 Regenerar o contrato: `mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, depois `npm run gerar:contrato` (front) e `pnpm gerar:contrato` (mcp). Verificar: `git diff` só traz os dois endpoints novos e CI de contrato verde.

## 2. Front: componentes compartilhados

- [x] 2.1 Estender `PageHeader` (`voltar`, `badges`, `destaque`, `menu`) e criar o menu ⋯ acessível. Verificar: testes de render com e sem props e navegação por teclado no menu (≥7 cenários).
- [x] 2.2 Componente `Combobox` com busca, itens desabilitados com rótulo e rodapé de ajuda. Verificar: testes de filtro, teclado (setas/Enter/Esc), item desabilitado e lista vazia.
- [x] 2.3 Hook de alterações não salvas (`useBlocker` + `beforeunload`). Verificar: teste de sair com e sem alteração, cancelar e salvar limpa o aviso.

## 3. Front: GitHub (Integrações e projeto)

- [x] 3.1 `integracaoGithubApi.pedirUrlGerenciarGithub` com a matriz padrão de cliente (2xx, 400, 401→refresh, 404, 409, 500, HTML do proxy). Verificar: testes do `*Api.test.ts`.
- [x] 3.2 `GithubIntegracaoCard` como tabela: Skeleton, `conectadoEm`, "Conectar GitHub", "Liberar mais no GitHub", "Atualizar", "Criar projeto", aviso de sucesso fechável, estados vazio e erro. Verificar: testes dos cenários de `ui-github-repositorios` (Integrações).
- [x] 3.3 `RepositorioGithubSecao`: linha do repo + menu ⋯, estado vazio explicativo, largura total, `aria-describedby`, dica do switch de issue, toast ao alternar, combobox, erro do status visível (oculta só se indisponível). Verificar: testes dos cenários de `ui-github-repositorios` (projeto) e dos existentes de sync.
- [x] 3.4 Fluxo "Criar projeto" com `?repo=<id>` pré-selecionado no formulário de novo projeto. Verificar: teste de navegação e de pré-seleção.
- [x] 3.5 Proxy: confirmar que `/integracoes/github` e `/historico` já estão em `vite.config.ts`, `nginx.conf` e `API_PROXY.md`. Verificar: `apiProxy.integracoes.test.ts` verde.

## 4. Front: edição de projeto e páginas de detalhe

- [x] 4.1 `ProjetoFormPage`: `PageHeader` com voltar, ordem dados→GitHub→esperas, ciclo de vida no menu ⋯, sem subtítulo instrucional, skeleton do hub, estado de erro com "Tentar de novo" sem form, 404 dedicado, alterações não salvas. Verificar: testes dos cenários de `ui-projeto-detalhe`.
- [x] 4.2 Cartão de destaque e `PageHeader` em `ObjetivoDetalhePage` e `HabitoPaginaPage` (métricas: % concluído; sequência/melhor), mesmo lugar do badge. Verificar: testes de render, entidade arquivada/excluída, métrica ausente e erro de carga (`ui-pagina-detalhe`); os testes de `ui-habito-pagina` continuam verdes.

## 5. Front: histórico

- [x] 5.1 `historicoApi.consultarSemanaPorDia` (matriz padrão de cliente) e trocar as 7 chamadas por dia na semana. Verificar: teste confirma 3 requisições na visão semana.
- [x] 5.2 Seletor Resumo/Tabela persistido, Resumo com referência única e chip de variação, Tabela semanal e lista de blocos no dia. Verificar: testes de `ui-historico` (resumo, tabela, persistência, visão Dia).
- [x] 5.3 Calibração com título próprio, erro com "Tentar de novo" mantendo conteúdo, período vazio com zeros e variação. Verificar: testes dos cenários de erro/vazio e de navegação entre semanas.

## 6. Front: plano

- [x] 6.1 `HomePage`: linha de resumo (capacidade + chips), barra fixa de ação com "N blocos · tempo", abas sublinhadas e dias em chips. Verificar: testes de rascunho, aprovado, aprovação ocupada e erro de aprovação (`ui-plano-dia`).
- [x] 6.2 Estado vazio com "Ajustar capacidade"/"Adicionar tarefa" no lugar de "Nada para aprovar"; chip de conflito com as 3 opções; chips de removidos dispensáveis; largura fixa do rótulo Hábitos; skeleton e erro de Hábitos exclusivos. Verificar: testes dos cenários correspondentes.

## 7. Fechamento

- [x] 7.1 `cd backend && mvn test`; `cd frontend/frontend-web && npm run test:coverage && npm run build`; `cd mcp && pnpm test:coverage`. Verificar: todos verdes, sem uso de `.mock` no export tipado nos testes novos.
- [x] 7.2 Medir o piso de cobertura após a change e subir os limites (`pom.xml`, `vite.config.ts`, MCP) só se houver folga, arredondando para baixo. Resultado: os pisos atuais (backend 94/81, front 91/86, MCP) já estão no piso medido, sem folga; nenhum limite subiu e nenhum desceu. Verificar: gate verde e limites não diminuíram.
- [x] 7.3 Teste manual no app das telas alteradas, com backend local, Postgres descartável e GitHub simulado. Verificar: checklist anotado no PR. Coberto: desktop em tema escuro (Integrações, projeto, Histórico, Plano, Objetivo, Hábito), Integrações no mobile, link "Liberar mais no GitHub" (conta pessoal) e `/privacidade` deslogado. Não coberto: tema claro, barra fixa do plano no mobile, link de organização e GitHub real.

## Workflow follow-up

- Fechar a issue #200 no PR, marcando os itens descartados (se houver) com justificativa.
