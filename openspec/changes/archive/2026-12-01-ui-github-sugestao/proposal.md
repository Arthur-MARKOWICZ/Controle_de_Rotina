# Proposal

## Why

A #107 já transforma `issues.opened` em sugestões `PENDENTE` e expõe aceitar/descartar na API. Sem UI, a caixa de entrada não existe para o usuário. A issue [#108](https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina/issues/108) fecha a série GitHub (#58) com a tela no **web** e no **Android**.

## What Changes

- **Rota web `/sugestoes`**: lista sugestões `PENDENTE` (filtro opcional por `projetoId`), empty/carregando/erro, link externo para a issue, aceitar e descartar.
- **Entrada na nav**: item no **Menu Mais** (com badge = quantidade pendente) e link no card de Integrações GitHub. Sem item novo no bottom nav nem na sidebar principal.
- **Aceitar**: dialog/sheet com duração e prioridade (defaults média + 30 min); sucesso → toast e item some da lista (sem abrir a tarefa).
- **Descartar**: confirm dialog; sucesso → item some.
- **Badge**: `GET /integracoes/github/sugestoes` no cliente e `length`; sem endpoint `count` e sem polling contínuo (atualiza ao montar/focar a tela e ao abrir o Mais).
- **Contrato**: `GithubSugestaoResponse` (e o export LGPD correspondente) passa a incluir **`projetoNome`** obrigatório, resolvido na listagem.
- **Android**: tela de inbox na pilha de destinos (entrada pelo Perfil / equivalente ao Mais), mesmos fluxos; conexão do GitHub App permanece só no web.
- **Clientes**: funções novas em `integracaoGithubApi` (web) e `RotinaApi` (mobile); regenerar OpenAPI + `schema.d.ts` (web e MCP).

Fora de escopo:
- UI de conectar/desconectar o GitHub App no Android.
- Endpoint dedicado de contagem / SSE / polling em background.
- Ferramentas MCP para sugestões.
- Sync de título/status entre issue e tarefa após aceitar.
- Outros eventos de webhook além dos da #107.

## Capabilities

### New Capabilities

- `ui-github-sugestao`: caixa de entrada de issues do GitHub no web (`/sugestoes`, Mais + Integrações, badge, aceitar/descartar) e no Android (destino empilhado).

### Modified Capabilities

- `github-sugestao`: respostas de sugestão (listagem e export) MUST incluir `projetoNome` do projeto ligado.

## Impact

- **Backend**: enriquecer `GithubSugestaoResponse` / `GithubSugestaoExport` com `projetoNome`; listagem e export resolvem o nome do projeto (batch, sem N+1); regenerar `contract/openapi.json` e tipos.
- **Web**: rota, página, API client, Menu Mais + badge, link em Integrações, dialog de aceite, confirm de descarte, título de documento; testes 1+3+3 nas unidades com lógica.
- **Android**: modelos + `RotinaApi`, `Destino` de inbox, tela Compose, entrada a partir do Perfil; testes jvm nas unidades com lógica.
- **MCP**: só regeneração de tipos (sem tools novas).
- **Proxy**: nenhum prefixo novo (`/integracoes` e rotas SPA já cobertos; `/sugestoes` é só front).
- **Pré-requisito**: #107 (API de sugestões).
- **DoD**: regra 1+3+3; catracas de cobertura das stacks tocadas.
