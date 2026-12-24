# Design

## Context

- `lazy/paginaSobDemanda.tsx` já envolve cada tela e drawer sob demanda num class component (`FalhaAoCarregar`), então o "um boundary por rota" da issue já existe estruturalmente.
- Fora dele ficam `LoginPage`, `ProtectedRoute`, `AppShell` e os providers.
- O app usa data router (`createBrowserRouter`): sem boundary próprio, um erro dentro das rotas cai na página padrão "Unexpected Application Error!" do React Router.

## Goals / Non-Goals

**Goals:** um único componente de limite, sem dependência nova.

**Non-Goals:** telemetria remota (seria um endpoint ou serviço novo; premissa: "registro" da issue = console); `errorElement` por rota; `window.onerror`.

## Decisions

1. **Mover `FalhaAoCarregar` para `feedback/LimiteDeErro.tsx`** e reutilizá-lo, em vez de adicionar boundaries em `App.tsx` rota a rota (duplicaria o que `paginaSobDemanda` já faz) ou `react-error-boundary` (dependência para ~30 linhas).
2. **Limpar o erro por comparação de `pathname`** (prop vinda de `useLocation`, comparada em `componentDidUpdate`, só quando em erro). `key={pathname}` foi descartado: remontaria a lista ao abrir um drawer, o que `ui-carregamento-paginas` proíbe.
3. **Dois pontos na raiz, ambos em `App.tsx`:** um dentro do elemento do router, envolvendo `<Rotas />` (senão o React Router captura antes), e um envolvendo os providers.
4. **Mensagem única**, a atual "Não foi possível carregar esta tela.", para download e renderização. Distinguir os dois exigiria inspecionar o erro sem mudar o que o usuário faz (recarregar).
5. **Registro em `componentDidCatch`** com `console.error`. O React 19 já loga erros capturados, mas sem o caminho.

## Risks / Trade-offs

- [O limite de fora dos providers não está dentro do Router] → não usa `useLocation`; lê `window.location.pathname` no registro e não precisa limpar o erro, só recarregar.
- [Fallback fora do `ThemeProvider`] → usa só classes CSS globais já existentes.
- [Erro de drawer aparece abaixo da lista, podendo ficar fora da vista] → aceito; `role="alert"` anuncia.
- [Falha de download volta a aparecer ao retornar, pois `lazy` guarda o erro] → comportamento já especificado; "Recarregar" resolve.
