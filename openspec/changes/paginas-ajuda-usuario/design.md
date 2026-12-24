# Design

## Context

Motivação em `proposal.md`; comportamento em `specs/ui-ajuda` e `specs/mobile-ajuda`.

Estado atual:

- Páginas públicas `/privacidade` e `/termos` usam `PaginaLegal`, fora do `ProtectedRoute`. O catch-all `*` manda o resto para `/tarefas`.
- Telas logadas usam `PageHeader`. Drawers de criação/edição não são páginas próprias.
- `Popover` já fecha com Escape, clique fora e devolve o foco; o painel ainda não tem `role="dialog"`.
- `?` abre `AtalhosAjudaDialog`.
- Android monta URLs web em `UrlWeb.kt` (`urlEsqueciSenha`). Abas compartilham a `TopAppBar` de `Shell`; detalhes usam `TelaDetalhe`.
- `Icons.Filled.Info` já vem de `material-icons-core`.

## Goals / Non-Goals

**Goals:**
- Uma fonte de textos para a página `/ajuda` e para a ajuda contextual web.
- Cobrir 100% das telas logadas com cabeçalho, sem duplicar ajuda nos drawers.
- Reusar o layout público e o sheet já existentes.

**Non-Goals:**
- Vídeos, busca no servidor, CMS, analytics de ajuda.
- Paridade de todas as telas web no Android (o app só cobre as telas que já existem).
- Alterar `PaginaLegal` além do rodapé com o link Ajuda.

## Decisions

### D1. Página `/ajuda` com layout próprio na família legal
`AjudaPage` fica fora do `ProtectedRoute`, carrega sob demanda e usa cabeçalho/rodapé públicos. Não reutiliza `PaginaLegal` porque a ajuda precisa de índice, filtro e âncoras. `PaginaLegal` só ganha o link Ajuda no rodapé.

- *Alternativa:* colocar `/ajuda` dentro do `AppShell` → quebraria o acesso deslogado.

### D2. Módulo `src/ajuda/conteudoAjuda.ts`
Cada seção tem id, título, palavras-chave, texto completo (o que é, dicas, atenção) e o recorte contextual (resumo + 2–3 bullets). A página e o painel leem o mesmo módulo.

- *Alternativa:* textos duplicados em cada tela → divergem na primeira edição.

### D3. `PageHeader.ajudaSecao` e `PerfilSubpagina`
O gatilho fica ao lado do `<h1>`, não em `.page-header__acoes`. `AjudaContextual` escolhe popover (≥ 640px) ou `<dialog class="sheet">` (< 640px) via `matchMedia`. `Popover` ganha `role="dialog"` e `aria-label` no painel.

Telas cobertas: Plano, Tarefas, Decidir, Projetos, hub do projeto, Objetivos, detalhe do objetivo, Hábitos, histórico e página do hábito, Capacidade, Calendário, Histórico, Revisão, Tags, Sugestões, Perfil e as 5 subpáginas, Integrações (hub e serviços, inclusive iCal no hub), MCP, autorização MCP e retornos OAuth.

- *Alternativa:* um botão global no shell → perde o contexto da tela.

### D4. Breakpoints
Ajuda pública: 900px (índice lateral vs `<details>`). Ajuda contextual: 640px, o mesmo corte do shell mobile.

### D5. Android: `urlAjuda` e sheet Material 3
`urlAjuda` reusa a origem de `urlEsqueciSenha`. `AjudaContextualConteudo.kt` espelha o recorte contextual. `AjudaContextualBotao` abre `ModalBottomSheet`. Nas abas o botão entra na `TopAppBar` de `Shell`; nas empilhadas, no `acoes` de `TelaDetalhe` (composto com ações já existentes, como Salvar).

- *Alternativa:* WebView nativa → fora do pedido; o guia completo abre no navegador.

## Risks / Trade-offs

- [Textos de ajuda desatualizados] → conteúdo escrito a partir de `PRODUCT.md`, planos e specs atuais; testes fixam âncoras e regras-chave.
- [`matchMedia` ausente no jsdom] → tratar ausência como desktop e mockar nos testes de sheet.
- [PageHeader de detalhe já tem badges] → o gatilho entra na linha do título, depois dos badges.
- [Telas Android sem testes de UI Compose no jvmTest] → cobrir `urlAjuda` e o conteúdo tipado com 1+3+3; a UI Compose segue o padrão atual do módulo (sem emulador no CI de unidade).

## Migration Plan

Só clientes. Sem migration, contrato ou proxy. Rollback = reverter o deploy do front e o APK.
