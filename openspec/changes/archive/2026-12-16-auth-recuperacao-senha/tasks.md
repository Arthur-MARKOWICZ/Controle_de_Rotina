# Tasks

Cada grupo entrega os próprios testes (regra "1 + 3 + 3" do `AGENTS.md`) e usa `Clock` fixo nos limites de expiração.

## 1. Banco, config e envio de e-mail

- [x] 1.1 Criar `V38__senha_redefinicao_token.sql` (`id`, `usuario_id` com FK em cascata, `token_hash` único, `expires_at`, `used_at`, `created_at`) e a entidade/repositório; verificar com um IT que sobe o Flyway e grava/lê um token.
- [x] 1.2 Extrair `gerarTokenOpaco` e `hash` de `RefreshTokenService` para um helper compartilhado e apontar os dois services para ele; verificar que os testes existentes de refresh continuam passando.
- [x] 1.3 Criar a interface `EnviadorEmail` com a implementação Resend (`RestClient`, timeouts curtos, falha capturada e logada sem token) e a implementação de log usada sem `RESEND_API_KEY`; testes: envio feliz com servidor HTTP falso, 4xx/5xx do provedor, timeout, e garantia de que o log de falha não contém o token.
- [x] 1.4 Adicionar `RESEND_API_KEY`, `MAIL_FROM` e `APP_BASE_URL` a `application*.yml`, `.env.example` e `docker-compose` (vazios por padrão), com a nota sobre domínio verificado (SPF/DKIM); verificar que o backend sobe no perfil `local` sem a chave.

## 2. Backend: pedir e redefinir

- [x] 2.1 Implementar `esqueci` no service: normaliza e-mail, ignora conta inexistente, aplica o intervalo de 60 s pelo `created_at` do último token, invalida pendentes, grava o token e dispara o envio assíncrono após o commit; testes unitários e IT: 202 com e sem conta, e-mail com maiúsculas/espaços, segundo pedido em 10 s sem novo e-mail, pedido após 61 s, 400 com e-mail inválido (status e `$.title`).
- [x] 2.2 Implementar `redefinir`: `UPDATE` condicional (`used_at IS NULL` e não expirado), troca `senhaHash`, `revogarTodos`, 204; testes: token válido, expirado em 30 min no limite (Clock fixo), reutilizado, inexistente, invalidado por novo pedido, duas requisições concorrentes com o mesmo token (só uma vence), senha fraca com 400 em `$.novaSenha` e token ainda válido.
- [x] 2.3 Adicionar `revogarTodos(usuarioId)` público em `RefreshTokenService` e chamá-lo em `UsuarioService.atualizar` quando a senha muda; testes: troca de senha derruba refresh (401), troca de nome não derruba, senha atual errada não derruba.
- [x] 2.4 Criar o controller `POST /auth/senha/esqueci` (202) e `POST /auth/senha/redefinir` (204), DTOs com validação e `permitAll` no `SecurityConfig`; teste de IT do fluxo completo: pedir, ler o link do sender de teste, redefinir, login com a senha nova (200), login com a antiga (401) e refresh antigo (401).
- [x] 2.5 Estender `RefreshTokenLimpezaJob` para apagar tokens de redefinição vencidos ou usados há mais de 7 dias; teste do job com Clock fixo.

## 3. Rate limit e proxy

- [x] 3.1 Incluir `/auth/senha/esqueci` e `/auth/senha/redefinir` no `AuthRateLimitFilter`; testes: 20 passam e a 21ª dá 429 com o título "Muitas tentativas", IP diferente não é afetado, `/auth/refresh` continua livre.
- [x] 3.2 Adicionar os `location = ` com `limit_req zone=auth_abuse burst=10 nodelay` em `frontend/frontend-web/nginx.conf` e atualizar `API_PROXY.md`; verificar que `nginx -t` passa e conferir o 429 na 12ª requisição seguida com `curl` no container.

## 4. Contrato OpenAPI

- [x] 4.1 Regenerar `contract/openapi.json` (`mvn test -Dtest=ContratoOpenApiIT -Dcontrato.atualizar=true`) e os `schema.d.ts` do front e do MCP (`npm run gerar:contrato`, `pnpm gerar:contrato`); verificar que o CI de contrato não aponta diferença.

## 5. Frontend web

- [x] 5.1 Criar as chamadas `esqueciSenha` e `redefinirSenha` em `src/auth/api` e testá-las na matriz padrão: 2xx, 400, 404, 409, 429, 500/timeout e HTML do proxy/JSON inválido.
- [x] 5.2 Criar `EsqueciSenhaPage` (`/esqueci-senha`) com confirmação neutra, botão desabilitado ao enviar, 429 e falha de rede; testes de cada estado e de que e-mail inválido não faz requisição.
- [x] 5.3 Criar `RedefinirSenhaPage` (`/redefinir-senha`): lê `#token=`, remove com `history.replaceState`, senha + confirmação com `SenhaChecklist`, aviso de link inválido/expirado com "Pedir novo link", redirecionamento ao login com a mensagem de sucesso; testes: sucesso, sem token (sem requisição), 400, confirmação diferente, rede, token fora da URL.
- [x] 5.4 Registrar as rotas públicas em `App.tsx`, adicionar o link "Esqueci a senha" em `LoginPage` e a mensagem de sucesso ao login; teste do link, do foco por teclado e de que o formulário de login não mudou. Rodar `npm run build` (typecheck dos testes com `vi.mocked`) e `npm run test:coverage` sem baixar o limite.

## 6. Mobile

- [x] 6.1 Adicionar o link "Esqueci a senha" em `LoginTela.kt` abrindo `<origem web>/esqueci-senha` via `LocalUriHandler`, derivando a origem da base URL da API (ou `WEB_BASE_URL` se a origem for diferente); verificar com teste que a URL montada está correta e que nenhuma chamada de API ocorre ao tocar.
- [x] 6.2 Rodar `./gradlew :shared:jvmTest :shared:koverVerifyJvm` sem baixar o limite de cobertura.

## 6b. Aviso de sessões no perfil

- [x] 6b.1 Em `PerfilSegurancaPage`, exibir após troca de senha bem-sucedida o aviso de sessões encerradas e novo login em até 15 min; testes: aparece no sucesso, não aparece no erro nem quando só o nome muda.

## 7. Verificação final

- [x] 7.1 Rodar `mvn test` e conferir o gate JaCoCo; subir o app, pedir a redefinição pelo navegador com o sender de log, abrir o link, redefinir e confirmar que uma sessão aberta antes cai.
- [x] 7.2 Registrar no PR a pendência operacional: verificar o domínio no Resend (SPF/DKIM) e definir as env em produção antes de ligar a feature.

## Workflow follow-up

- Arquivar a change depois do code-review e do teste como usuário real.
- Abrir issues separadas para verificação de e-mail no cadastro e para o fluxo nativo/deep link no mobile.
