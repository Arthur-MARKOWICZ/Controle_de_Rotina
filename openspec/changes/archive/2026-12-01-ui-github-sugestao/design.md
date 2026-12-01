# Design

## Context

Motivação e escopo: ver `proposal.md`. Requisitos: `specs/ui-github-sugestao`, delta em `specs/github-sugestao`.

Estado atual:
- API de sugestões pronta (`GithubSugestaoController` + service); `GithubSugestaoResponse` / export **sem** `projetoNome`.
- Web: `integracaoGithubApi` cobre status/repos/conectar; rota `/perfil/integracoes`; Menu Mais lista destinos secundários (sem badge hoje); `IssueGithubLink` / `issueGithubLink` já validam `https://github.com/`.
- Analogia de inbox: `/decidir` (lista, empty, skeleton, promover/descartar com confirm).
- Android: `Destino` empilhado (`Perfil`, `Lembretes`, …); Perfil já é a porta para Lembretes; `RotinaApi` ainda sem métodos de sugestão; criar/link de issue já existe no detalhe da tarefa.
- Prefixo `/integracoes` já no proxy; `/sugestoes` é só SPA.

## Goals / Non-Goals

**Goals:**
- Enrichment barato de `projetoNome` sem N+1.
- UI web enxuta reusando feedback (toast, confirm, skeleton) e o padrão de link seguro do GitHub.
- Badge no Mais sem endpoint novo e sem polling contínuo.
- Paridade funcional Android na pilha, sem App install.

**Non-Goals:**
- Real-time / SSE; cache de contagem; tools MCP; conexão GitHub no mobile.

## Decisions

### D1. `projetoNome` na listagem e no export
- Estender `GithubSugestaoResponse` e `GithubSugestaoExport` com `projetoNome: String` obrigatório.
- Em `GithubSugestaoService.listar` (e no caminho do export): coletar `projetoId`s distintos, carregar nomes em batch (`ProjetoRepository` / query por ids do usuário), mapear; id ausente → `"(projeto removido)"` (constante única).
- Alternativa rejeitada: join no client via `listarProjetos` — evita inconsistência e um round-trip extra no mobile.

### D2. Rota e entradas web
- Rota `/sugestoes` sob o `AppShell` (protegida).
- Item no `MenuMais` + link no `GithubIntegracaoCard` / `IntegracoesPage`.
- Sem item em `NAV_BOTTOM` / sidebar primária (nav já cheia; Decidir já ocupa o papel de “fila”).
- `documentTitle`: “Sugestões” / “Caixa de entrada”.

### D3. Badge sem count endpoint
- Hook/contexto leve: ao autenticar e ao abrir o Mais (e ao focar `/sugestoes` após mutação), `GET /integracoes/github/sugestoes` e usar `length`.
- Alternativa rejeitada: `HEAD`/`count` — overkill para volume esperado e quebra o “sem prefixo novo de contrato além do campo”.

### D4. Aceitar e descartar na UI
- Aceitar: `<dialog>` (web) / sheet (Android) com campos duração + prioridade; body omitido ou preenchido; defaults MEDIA / 30 alinhados à API.
- Sucesso: toast + remover da lista local + invalidar contagem do badge; **não** navegar para `/tarefas/:id` (triagem em lote).
- Descartar: `useConfirmDialog` (web) / diálogo Material (Android); 409/404 → mensagem via `lerErroApi` / equivalente mobile e refresh da lista.
- Link da issue: reutilizar a mesma regra de host (`https://github.com/`) do vínculo de tarefa.

### D5. Filtro por projeto
- Query `?projetoId=` na URL web (espelha a API); seletor de projeto reutilizando o padrão de Decidir/Tarefas quando couber.
- Android: filtro opcional na própria tela (sem deep link obrigatório nesta fatia).

### D6. Android: `Destino.SugestoesGithub`
- Novo `Destino` object; entrada em `PerfilTela` (botão como Lembretes); `Shell` despacha para tela nova.
- ViewModel + `RotinaApi.listarSugestoesGithub` / `aceitar` / `descartar`; modelos espelhando o contrato (incl. `projetoNome`, `githubIssueId`).
- Sem tela de instalação do App.

### D7. Contrato
- Após mudar DTOs: `ContratoOpenApiIT` com `contrato.atualizar=true`; `npm run gerar:contrato` (web) e `pnpm gerar:contrato` (MCP). Mobile atualiza serializers manualmente no padrão atual de `Modelos.kt`.

## Risks / Trade-offs

- [Badge chama listagem completa] → Mitigação: lista só `PENDENTE` e volume baixo; se crescer, fatia futura de `count`.
- [Projeto soft-deleted / nome stale] → Mitigação: batch no read; rótulo estável se sumir.
- [Dupla abertura Aceitar em race] → Mitigação: UI desabilita botão; 409 tratado com refresh.
- [Android sem App conectado] → Mitigação: empty/erro claro apontando a conectar no web; fora de escopo instalar no app.

## Migration Plan

1. Backend: campo + testes IT da listagem/export; regenerar OpenAPI.
2. Web: client + página + Mais/Integrações + testes.
3. Android: API + Destino + tela + testes jvm.
4. Rollback: reverter o campo é **BREAKING** para clientes novos; deploy backend antes ou junto dos clientes que passam a exigir `projetoNome`.
