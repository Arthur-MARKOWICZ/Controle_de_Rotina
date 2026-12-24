# Proposal

## Why

O Rotina concentra muitas superfícies (tarefas, plano, capacidade, hábitos, integrações) e hoje não há uma central de ajuda nem explicação contextual nas telas. A issue #273 pede páginas de ajuda para o usuário entender o sistema e usá-lo melhor; vídeos ficam na issue #289.

## What Changes

- Página pública `/ajuda` no web, fora do login, com índice, âncoras, filtro local e o mesmo layout das páginas legais.
- Textos de ajuda centralizados e reutilizados pela página e pela ajuda contextual.
- Ajuda contextual em todas as telas logadas do web (ícone ao lado do título), em popover no desktop e bottom sheet no mobile.
- Pontos de entrada: sidebar, menu da conta, menu Mais, rodapés públicos, onboarding e diálogo de atalhos.
- No Android: links para `/ajuda` no login e no perfil, e ajuda contextual nativa nas abas e nas telas empilhadas.

Fora de escopo: vídeos (#289), CSP/`nginx.conf`, backend, banco, contrato OpenAPI e MCP.

## Capabilities

### New Capabilities

- `ui-ajuda`: central de ajuda pública no web, ajuda contextual nas telas logadas e pontos de entrada na navegação.
- `mobile-ajuda`: abertura da central de ajuda web a partir do app Android e ajuda contextual nativa nas telas.

### Modified Capabilities

<!-- Nenhuma spec existente descreve páginas de ajuda. -->

## Impact

- **Web:** `App.tsx`, `documentTitle.ts`, `PaginaLegal`, `AuthLayout`/`LoginPage`, `AppShell`, `MenuConta`, `MenuMais`, `PageHeader`, `PerfilSubpagina`, `Popover`, `AtalhosAjudaDialog`, `OnboardingChecklist`, páginas logadas, novo módulo `src/ajuda/`.
- **Android:** `UrlWeb.kt`, `LoginTela`, `PerfilTela`, `Shell`, `TelaDetalhe` e telas empilhadas; `Icons.Filled.Info` já em `material-icons-core`.
- **Sem** mudança de API, proxy, contrato ou dependências novas.
