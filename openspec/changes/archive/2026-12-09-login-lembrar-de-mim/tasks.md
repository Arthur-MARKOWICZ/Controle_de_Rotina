# Tasks

## 1. Backend: duração da sessão por token

- [x] 1.1 Criar a migração `V37__refresh_token_lembrar.sql` (`lembrar BOOLEAN NOT NULL DEFAULT false`) e o campo `lembrar` na entidade `RefreshToken`. Verificar: `mvn test` sobe o Flyway sem erro e um token antigo lê `lembrar = false`.
- [x] 1.2 Adicionar `refreshTokenTtlLembrar` (30d) em `SecurityProperties.Jwt` com o helper de escolha por `lembrar`, atualizar `application.yml` principal e de teste e os construtores de `Jwt` nos testes existentes. Verificar: aplicação e testes compilam e sobem.
- [x] 1.3 `RefreshTokenService.emitir(usuarioId, lembrar)` e `rotacionar` herdando `lembrar` do token atual (`Rotacao` carrega `lembrar`). Verificar em `RefreshTokenServiceTest`, com `Clock` fixo: 5d sem lembrar, 30d com lembrar, 30d mantido após rotações, token reutilizado revoga a família (`CredenciaisInvalidasException`), token expirado rejeitado, limpeza preserva token de 30d ativo e remove o expirado há mais de 7d.
- [x] 1.4 `LoginRequest.lembrar` (`Boolean`, nulo = `false`), `AuthService.login`/`refresh` e `SessaoTokens` passando `lembrar`, e `RefreshCookieFactory.criar(token, lembrar)` com o `Max-Age` correspondente. Verificar em `RefreshCookieFactoryTest` (Max-Age 5d e 30d) e em `AuthServiceTest`.
- [x] 1.5 Cobrir o fluxo HTTP em teste de integração (`AuthControllerIT` ou equivalente): login sem campo = cookie 5d; `lembrar=true` = 30d; refresh preserva 30d; `lembrar="sim"` = `400` com `$.title` do ProblemDetail e sem cookie; senha errada com `lembrar=true` = `401` sem cookie e sem token persistido. Verificar: `mvn test -Dtest=AuthControllerIT`.

## 2. Contrato OpenAPI

- [x] 2.1 Regenerar `contract/openapi.json` (`cd backend && mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`), depois `npm run gerar:contrato` no front e `pnpm gerar:contrato` no `mcp`. Verificar: `LoginRequest.lembrar` aparece como opcional e o `git diff` mostra só esse campo; `ContratoOpenApiIT` passa sem a flag.
- [x] 2.2 Conferir que o modelo Kotlin de login do mobile continua válido contra o contrato (campo opcional novo, sem mudança de código). Verificar: `cd mobile && ./gradlew :shared:jvmTest`.

## 3. Frontend: checkbox no login

- [x] 3.1 Adicionar o estado `lembrar` e o checkbox "Lembrar de mim" (`<label>` + `<input type="checkbox">`, desmarcado por padrão) entre a senha e o botão em `LoginPage.tsx`, com estilo em `auth-home.css`. Verificar visualmente com `preview_start`: uma linha, alinhada ao campo, foco visível por teclado, em desktop e mobile.
- [x] 3.2 `login()` em `authApi.ts` envia `lembrar` no corpo (tipo vindo do `schema.d.ts` gerado). Verificar em `authApi.test.ts`: corpo com `lembrar: true` e `false`, mais a matriz padrão (2xx, 400, 401, 500, HTML do proxy/JSON inválido) sem regressão.
- [x] 3.3 Testes de `LoginPage.test.tsx`: desmarcado por padrão, envia `lembrar=true` quando marcado, `lembrar=false` quando não, clicar no rótulo alterna, `401` mantém o checkbox marcado e exibe o erro, validação local não faz requisição e mantém o estado. Verificar: `npm run test -- LoginPage` e `npm run build` (typecheck dos testes).

## 4. Fechamento

- [x] 4.1 Rodar `mvn test` (cobertura JaCoCo), `npm run test:coverage` e `npm run build` no front; elevar o limite de cobertura da stack só se o piso medido subiu. Verificar: todos verdes e acima dos limites de `AGENTS.md`.
