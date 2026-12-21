# Tasks

Regra de testes do projeto: cada unidade com lógica fecha com ≥ 7 cenários (1 feliz + 3 anomalias + 3 erros). Os testes de cada grupo entram no próprio grupo.

## 1. Banco e entidades

- [x] 1.1 Migração Flyway: tabela `autorizacao_dispositivo` e colunas `origem` (padrão `WEB`), `rotulo`, `agente_id`, `ultimo_uso_em` em `refresh_token`; verificar com `mvn test` subindo o schema do zero e com uma base que já tem linhas em `refresh_token`
- [x] 1.2 Entidade e repositório de autorização, com transições por `UPDATE ... WHERE status = 'PENDENTE'`; verificar com teste de repositório (pendente→aprovado, segunda tentativa retorna 0 linhas, expirado não decide)
- [x] 1.3 Geração e normalização de `deviceCode` e `userCode` (alfabeto sem ambíguos, hash SHA-256); verificar com testes unitários (formato `XXXX-XXXX`, `wdjbmjht` equivale a `WDJB-MJHT`, hash estável, sem caracteres proibidos)

## 2. Backend: fluxo de dispositivo

- [x] 2.1 `POST /auth/dispositivo/codigo` e `POST /auth/dispositivo/token` (202/200/403/404/409/410/429), emitindo sessão pelo caminho do login com `lembrar = true`; verificar com IT cobrindo os cenários de "Troca do código por sessão" e "Emissão do código" da spec, usando `Clock` fixo para o limite de 600 s e o intervalo de 5 s
- [x] 2.2 `GET` da autorização e `POST aprovar` / `negar` autenticados, com `404` genérico e `409` em decisão repetida; verificar com IT, incluindo aprovação concorrente (um `204`, um `409`) e código de outro usuário sem vazar existência
- [x] 2.3 `SecurityConfig`: rotas públicas apenas `codigo` e `token`; as demais exigem JWT; verificar com IT de `401` sem token em consulta, aprovar, negar, listar e revogar
- [x] 2.4 Rotação do refresh preserva `origem`, `rotulo`, `agente_id` e atualiza `ultimo_uso_em`; verificar com teste de `RefreshTokenService` (rotação mantém rótulo, token revogado não rotaciona, sessão web não ganha rótulo)
- [x] 2.5 `GET /auth/dispositivo/agentes` e `DELETE /auth/dispositivo/agentes/{id}`; verificar com IT (lista vazia, só do próprio usuário, só `MCP`, revogar derruba o `refresh` com `401`, outro usuário e repetição dão `404` "Agente não encontrado")
- [x] 2.6 Limpeza de autorizações vencidas ou entregues no `RefreshTokenLimpezaJob`; verificar com teste do job com `Clock` fixo (remove vencidas há mais de 1 dia, mantém pendentes no prazo)
- [x] 2.7 Limite por IP em `/codigo` e `/token` no `AuthRateLimitFilter`; verificar com IT (21ª requisição de `/codigo` dá `429` "Muitas tentativas", `/token` em ritmo normal não)

## 3. Contrato e proxy

- [x] 3.1 Regerar `contract/openapi.json` com `mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`, anotar `@Nullable` nas respostas que podem vir nulas (`usuarioId` não é exposto; `ultimoUsoEm`), e regerar os `schema.d.ts` do front e do MCP; verificar com o `ContratoOpenApiIT` sem a flag e `git diff --stat` mostrando só os três arquivos esperados
- [x] 3.2 Nginx: location exata para `/auth/dispositivo/codigo` (zona do login) e `/auth/dispositivo/token` (zona própria 20 r/m, rajada 10); confirmar que `vite.config.ts` e `API_PROXY.md` não precisam de prefixo novo (`/auth` já está) e registrar isso em `API_PROXY.md`; verificar com `nginx -t` no container do front e `curl` ao `/token` em ritmo de 5 s sem `429`

## 4. MCP (CLI)

- [x] 4.1 `api-client`: métodos de código, token (com cookie), tratando 202/403/404/409/410/429 e HTML do proxy; verificar com a matriz `*Api.test.ts` (2xx, 202, 403, 404, 409, 410, 429, 500/timeout, HTML/JSON inválido)
- [x] 4.2 `login-flow` por código com polling, `intervaloSegundos`, backoff em `429` e teto de 10 min; verificar com testes de `login-flow` e `login-cli` (aprovado, aguardando, negado, expirado, 429, API fora do ar, sem gravar sessão nos erros)
- [x] 4.3 Flag `--senha` mantendo o fluxo atual, rótulo com sistema operacional e host; verificar com teste de `login-cli` (senha não aparece na saída, `401` mostra "Falha no login (HTTP 401)")
- [x] 4.4 Atualizar `mcp/README.md` (código como padrão, `--senha`, URL de autorização) e o ADR-0001; verificar rodando os comandos do README contra o ambiente local

## 5. Front

- [x] 5.1 Cliente de API de dispositivo (`consultar`, `aprovar`, `negar`, `listarAgentes`, `revogarAgente`) com erros tipados; verificar com `*Api.test.ts` na matriz padrão (2xx, 400, 401→refresh, 404, 409, 500/timeout, HTML/JSON inválido)
- [x] 5.2 Página `/mcp/autorizar` com campo de código, aprovar/negar, mensagens de erro e redirecionamento ao login preservando `?codigo=`; verificar com teste de componente (feliz, negar, código expirado, já decidido, HTML do proxy, deslogado, digitar `wdjbmjht`)
- [x] 5.3 Lista de agentes conectados com confirmação de revogação e estado vazio; verificar com teste de componente (revogar, cancelar, vazio, `404`, `500`)
- [x] 5.4 Receitas por agente: funções puras host + URL + caminho → texto, e a página `/perfil/integracoes/mcp` com abas, campo de caminho (em `localStorage`), copiar e contagem de agentes; verificar com testes unitários dos trechos (um por host) e de componente (troca de aba mantém o caminho, copiar, clipboard indisponível)
- [x] 5.5 Entrada "Assistentes de IA (MCP)" em `IntegracoesPage` e rotas em `App.tsx`; verificar com o teste da página de integrações e `npm run build` (typecheck dos testes com `vi.mocked`)
- [x] 5.6 Subir a cobertura mínima das stacks tocadas conforme a catraca de `AGENTS.md`; verificar com `mvn test`, `npm run test:coverage` e `pnpm test:coverage` acima do limite atual

## 6. Correções da revisão

- [x] 6.1 Escopo do agente: claim `origem=MCP` no access token (troca do código e rotação), allowlist no `JwtAuthenticationFilter` com `403` "Agente sem permissão"; verificar com teste de filtro/IT (token MCP em cada rota permitida e em ≥ 3 negadas, token web livre, claim só no caminho do agente); atualizar o texto da tela `/mcp/autorizar`
- [x] 6.2 Rotação: token MCP revogado ou reusado revoga só o `agente_id` (web mantém a família); verificar com IT (revogar agente → renovar → `401`, sessão web e outros agentes ativos)
- [x] 6.3 Corrida revogar × rotacionar: `UPDATE ... WHERE revoked_at IS NULL` na rotação e revogação repetida por `agente_id`; verificar com IT determinístico (duas transações, revogação espera o lock da rotação)
- [x] 6.4 Rate limit: balde próprio de `/token` (30/min) e balde de consulta/aprovar/negar por `{userCode}` (30/min); `negar` grava `usuario_id`; Nginx de `/token` em 30 r/m; verificar com testes do filtro (31ª → `429`, baldes separados do login)
- [x] 6.5 Rótulo imprimível (rejeita controle/bidi) e `criadoEm` na consulta com "pedido às HH:mm" na tela; regerar `openapi.json` e os `schema.d.ts`; verificar com IT e teste de componente
- [x] 6.6 Front: `?codigo=` inválido mantém o campo; `ProtectedRoute` não preserva `from` após logout explícito; aprovar duplo pelo mesmo usuário é `204` idempotente (backend); verificar com testes de componente e IT
- [x] 6.7 MCP: piso de 1 s no intervalo de polling; atualizar `mcp/README.md` e o ADR-0001; verificar com teste de `login-flow`
- [x] 6.8 Suíte completa como o CI (`mvn -B test`, `npm run test:coverage`, `npm run build`, `pnpm typecheck`, `pnpm test:coverage`)
- [x] 6.9 Allowlist do agente por método e caminho (só o que `api-client.ts` chama); `github-issue`, prévia e `DELETE /tarefas/{id}` ficam `403`; texto da tela `/mcp/autorizar`, spec e D10 alinhados; verificar com `JwtAuthenticationFilterTest` parametrizado, `DispositivoIT` (MCP em `POST /tarefas/{id}/github-issue` → `403`, web segue) e teste da página
- [x] 6.10 Janela de tolerância de 10 s para renovações simultâneas (`app.security.refresh-reuse-window`, D13); verificar com `RefreshTokenServiceTest` (dentro, no limite, fora, após logout, MCP, corrida perdida) e IT de corrida

## 7. Integração

- [x] 7.1 Ponta a ponta local: subir backend e front, rodar `controle-rotina-login`, aprovar em `/mcp/autorizar`, chamar uma tool, revogar o agente e confirmar `AUTH_REQUIRED` na renovação seguinte; verificar acompanhando o fluxo no navegador e no terminal (feito em 2026-12-21: as chamadas da tool foram feitas direto na API com o token do agente, não pelo servidor MCP em stdio; a renovação do agente revogado respondeu 401; o Nginx real não foi exercitado)

## Workflow follow-up

- Revisar a change e arquivá-la depois do merge.
