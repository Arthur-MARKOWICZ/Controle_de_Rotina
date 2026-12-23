# Design

## Context

`src/App.tsx` importa estaticamente todas as páginas e os drawers de rota (`TarefaDrawer`, `DecidirDrawer`, `ProjetoDrawer`, `ObjetivoDrawer`, `HabitoDrawer`). Outros módulos importam desses drawers só tipos. `ConteudoRota` (`AppShell.tsx`) foca o `h1` num efeito que depende do `pathname`. O nginx serve `/assets/` com hash e cache imutável, e a imagem nova não guarda os arquivos antigos.

## Goals / Non-Goals

**Goals:** reduzir o JavaScript inicial sem piorar a navegação (ver proposal.md e a spec).

**Non-Goals:** prefetch de rotas, ajuste manual de chunks de vendor, service worker, lazy de `AppShell` ou de componentes que não são rota, divisão do CSS.

## Decisions

1. **Um helper único** (ex.: `paginaSobDemanda(importar, fallback)`) que devolve um componente com `React.lazy`, `Suspense` próprio e error boundary próprio. `App.tsx` troca cada import por uma chamada no nível do módulo.
   - Fronteira por tela, e não uma só em volta do `Outlet`: com uma só, o drawer lazy suspenderia a lista pai e a desmontaria. Fronteiras de tipos diferentes também fazem o Skeleton aparecer, apesar das navegações do React Router rodarem em `startTransition`.
   - Alternativa descartada: `route.lazy` do data router; exigiria migrar `<Routes>`.
2. **Fallback:** páginas usam `<Skeleton variant="tarefas-lista" />` (sem variante nova); drawers usam `null`, porque a lista continua na tela. Exceção: `TarefaDrawer` não é um drawer, é uma ficha que substitui a lista (`TarefasPage`), então é tratado como página (Skeleton e sinal de foco). Alternativa (drawer provisório com Skeleton) descartada: montaria dois diálogos e complicaria o foco.
3. **`LoginPage` fica estática:** é a porta de entrada fria; separá-la só acrescentaria uma requisição. As demais telas, inclusive as públicas, são lazy.
4. **Erro:** o boundary do helper mostra `InlineAlert` e botão "Recarregar" (`window.location.reload()`). `lazy` guarda a promise rejeitada, então tentar de novo sem recarregar não funciona; após deploy, só o `index.html` novo conhece os arquivos novos. O boundary é remontado ao mudar de tela, para o erro não grudar. Sem reload automático (risco de laço e de perder formulário).
5. **Foco:** `ConteudoRota` passa a ser avisado quando a tela termina de montar (um sinalizador irmão da página dentro do `Suspense`, via contexto) e só então procura o `h1`. A regra atual de `mesmaPaginaComDrawer` é mantida. Alternativa (`MutationObserver`) descartada por ser mais frágil.

## Risks / Trade-offs

- [Primeira visita a cada tela ganha uma requisição] → arquivos pequenos, com cache imutável.
- [Primeiro drawer em rede lenta demora sem indicação] → aceito; a lista continua visível.
- [Testes que renderizam `<App />` e usam `getBy` passam a falhar] → trocar por `findBy` (`legal.test.tsx`).
