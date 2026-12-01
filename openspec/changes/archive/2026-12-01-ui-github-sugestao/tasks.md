# Tasks

Regras que valem para todas as tarefas:
- Cada unidade com lógica segue o 1 + 3 + 3.
- Mocks do Vitest usam `vi.mocked(...)`.
- Prefixo `/integracoes` já está no proxy; `/sugestoes` é só SPA — conferir `API_PROXY.md` só se algo novo de API aparecer (não deve).

## 1. Contrato: `projetoNome` na sugestão

- [x] 1.1 Estender `GithubSugestaoResponse` e `GithubSugestaoExport` com `projetoNome` obrigatório; enriquecer listagem e export em batch (design D1; rótulo `"(projeto removido)"` se o projeto sumir). Verificar em IT (`GithubSugestaoIT` / `ExportIT`):
  - **Feliz:** listagem e export trazem o nome atual do projeto.
  - **Anomalias:** filtro `projetoId`; várias sugestões no mesmo projeto (um batch); projeto soft-deleted/ausente → rótulo estável.
  - **Erros:** 401 sem token; sugestão de outro usuário não aparece; aceitar/descartar continuam 409/404 como antes.
- [x] 1.2 Regenerar `contract/openapi.json` (`ContratoOpenApiIT` com `contrato.atualizar=true`) e `schema.d.ts` (web + MCP). Verificar que o CI de contrato passaria (tipos gerados batem com o OpenAPI) e que `projetoNome` aparece em `GithubSugestaoResponse` / export.

## 2. Cliente e página web

- [x] 2.1 Estender `integracaoGithubApi` com `listarSugestoesGithub`, `aceitarSugestaoGithub`, `descartarSugestaoGithub` (tipos do schema). Verificar em `integracaoGithubApi.test.ts` a matriz padrão de cliente (2xx, 400, 401→refresh se aplicável, 404, 409, 500/HTML inválido).
- [x] 2.2 Criar página `/sugestoes` (lista, filtro `?projetoId=`, empty/skeleton/erro, link seguro `https://github.com/…`, dialog de aceitar com duração/prioridade, confirm de descartar; toast + item some; sem navegar para a tarefa). Registrar rota em `App.tsx` e título em `documentTitle`. Verificar testes de página (≥ 1+3+3 no comportamento):
  - **Feliz:** lista com `projetoNome`; aceitar defaults; descarte confirmado.
  - **Anomalias:** empty; filtro por projeto; URL não-GitHub sem link; cancelar descarte.
  - **Erros:** 409 aceitar; 404 descartar; falha de carga exibida sem mutar estado.
- [x] 2.3 Entrada no `MenuMais` + link no card/página de Integrações; badge = `length` da listagem (design D3; atualiza ao abrir Mais / focar a página / após mutação). Verificar testes de shell/Mais/Integrações: badge com N, sem pendentes sem destaque, navegação para `/sugestoes`.

## 3. Android: API + inbox

- [x] 3.1 Modelos + métodos em `RotinaApi` (`listar` / `aceitar` / `descartar`) alinhados ao contrato com `projetoNome`. Verificar testes de cliente/decodificação (2xx, 404, 409, JSON inválido / HTML, campo novo presente, resposta antiga sem campo se ainda couber no padrão do projeto).
- [x] 3.2 `Destino.SugestoesGithub` + botão no `PerfilTela` + tela Compose (lista, empty/carregando/erro, sheet aceitar, confirm descartar, link seguro). Verificar testes jvm do ViewModel/domínio (≥ 1+3+3):
  - **Feliz:** carrega lista; aceita; descarta.
  - **Anomalias:** lista vazia; cancelar descarte; link rejeitado se host inválido.
  - **Erros:** 409/404/rede → estado de erro sem sumir item indevido (ou refresh coerente).

## 4. Integração

- [x] 4.1 Rodar suítes tocadas (backend sugestão/export/contrato; frontend página + Mais + api; mobile jvm) e corrigir regressões desta change. Verificar builds/testes verdes nas stacks alteradas.

## Workflow follow-up

- Archive a change após review (`/openspec-archive-change`).
- Fechar a issue #108 quando o comportamento estiver em main (fecha a série #58 se as demais já estiverem).
