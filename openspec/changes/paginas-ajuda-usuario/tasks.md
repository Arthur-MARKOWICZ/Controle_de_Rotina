# Tasks

Cada unidade com lógica segue o 1+3+3. Mocks do Vitest com `vi.mocked(...)`. Sem dependências novas.

## 1. Conteúdo e página pública web

- [x] 1.1 Criar `src/ajuda/conteudoAjuda.ts` com as seções obrigatórias, palavras-chave e recorte contextual. Verificar em `conteudoAjuda.test.ts`: ids únicos, âncoras, filtro por título/palavra, filtro vazio, seção inexistente, texto de capacidade vs plano e XP só com tempo de foco.
- [x] 1.2 Criar `AjudaPage` em `/ajuda` (lazy), título `Ajuda — Rotina`, layout público, índice 900px, filtro, âncoras e foco no `h2`. Verificar em `AjudaPage.test.tsx` e `documentTitle.test.ts`: deslogado, logado, hash, filtro, limpar, seção oculta, rota desconhecida.
- [x] 1.3 Registrar a rota em `App.tsx` fora do `ProtectedRoute` e conferir que `/ajuda` não cai no catch-all (`legal.test.tsx` / teste de App).

## 2. Pontos de entrada web

- [x] 2.1 Incluir Ajuda na sidebar (Consulta), `MenuConta`, `MenuMais`, rodapé de `AuthLayout`/`PaginaLegal` e link do onboarding. Verificar nos testes desses componentes.
- [x] 2.2 Acrescentar "Abrir Central de Ajuda" em `AtalhosAjudaDialog` e garantir que `?` continua exclusivo dos atalhos.

## 3. Ajuda contextual web

- [x] 3.1 Evoluir `Popover` com `role="dialog"` e `aria-label`; criar `AjudaContextual` (popover ≥ 640px, sheet < 640px). Verificar em testes: abrir, Escape com foco, clique fora, Fechar no sheet, link do guia, seção inválida.
- [x] 3.2 Adicionar `ajudaSecao` em `PageHeader` e `PerfilSubpagina` e ligar em todas as telas logadas com cabeçalho. Verificar `PageHeader.test.tsx` e uma amostra de páginas; drawers sem gatilho extra.

## 4. Android

- [x] 4.1 Generalizar `UrlWeb.kt` com `urlAjuda` mantendo `urlEsqueciSenha`. Verificar em `UrlWebTest`: sem seção, com seção, origem da API, WEB_BASE_URL, barra/query, seção vazia.
- [x] 4.2 Criar `AjudaContextualConteudo.kt`, `AjudaContextualBotao` e `AjudaBottomSheet`; ligar login, perfil, abas e telas empilhadas com `Icons.Filled.Info`. Verificar testes JVM do conteúdo/URL e compilação `:shared:compileDebugKotlinAndroid` / `:androidApp:assembleDebug`.

## 5. Integração

- [x] 5.1 Rodar `npm run lint`, `npm run test:coverage`, `npm run build` no front; no mobile `./gradlew :shared:jvmTest :shared:koverVerifyJvm detekt :androidApp:lint :androidApp:assembleDebug`; e `npx @fission-ai/openspec validate paginas-ajuda-usuario --strict`. Conferir que `backend/`, `contract/`, `mcp/` e `nginx.conf` não mudaram.

## Workflow follow-up

- Não abrir PR neste ciclo; o PR entra depois de Code Review → Security Review → UI/UX Review → QA.
- Arquivar a change só depois do merge.
