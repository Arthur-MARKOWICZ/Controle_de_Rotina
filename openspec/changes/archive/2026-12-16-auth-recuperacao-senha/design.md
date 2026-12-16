# Design

## Context

Hoje o backend não envia e-mail e não tem fluxo de recuperação. O que já existe e será reaproveitado:

- `RefreshTokenService`: token opaco (`SecureRandom`, 32 bytes, Base64 URL) com só o SHA-256 no banco, e `revogarFamilia` (privado) que revoga os refresh tokens ativos de um usuário.
- `AuthService.login`: hash fictício para igualar o custo quando o e-mail não existe (anti-enumeração).
- `AuthRateLimitFilter` + `IpRateLimiter`: limite por IP em memória, restrito a `/auth/login` e `/usuarios`; Nginx com `limit_req zone=auth_abuse` nas mesmas rotas.
- `SecurityConfig`: `permitAll` para `POST /auth/login|refresh|logout`; o prefixo `/auth` já está no proxy do Vite e do Nginx.
- `UsuarioService.atualizar` troca a senha sem revogar sessões.

Motivação e escopo: ver `proposal.md`.

## Goals / Non-Goals

**Goals:**
- Fluxo de recuperação que não revela se o e-mail existe, nem por corpo nem por tempo de resposta.
- Token que não vaza (nem no banco, nem em log, nem em `Referer`) e que vale uma vez.
- Dev e CI funcionando sem conta no Resend.

**Non-Goals:**
- Fila persistente ou retry de e-mail; templates configuráveis; e-mail de aviso "senha alterada".
- Limite distribuído: o estado continua em memória, instância única, como no rate limit atual.
- Fluxo nativo no mobile.

## Decisions

**1. Token em tabela própria `senha_redefinicao_token` (V38), reaproveitando o padrão do refresh.**
Colunas: `id`, `usuario_id` (FK com cascata, como V29), `token_hash` único, `expires_at`, `used_at`, `created_at`. O geração/hash do token é extraído para um helper compartilhado com `RefreshTokenService` (`gerarTokenOpaco` e `hash`) em vez de duplicar. Alternativa descartada: JWT assinado de curta duração, porque não dá uso único sem guardar estado e não permite invalidar os pendentes.

**2. Marcar o token como usado com `UPDATE ... WHERE used_at IS NULL AND expires_at > agora`** e checar a contagem de linhas afetadas. Isso torna a redefinição segura contra duas requisições simultâneas com o mesmo token: só uma vence, a outra recebe o mesmo 400.

**3. Anti-enumeração no tempo: o envio roda fora da request.** O service grava o token na transação e publica o envio depois do commit (`@Async` + `@TransactionalEventListener(AFTER_COMMIT)`); a resposta não espera o Resend. Pedido para e-mail inexistente faz uma busca e retorna, e o pedido para e-mail existente faz busca + insert; a diferença é de milissegundos e fica abaixo do ruído de rede, o que é aceitável para este nível de risco (sem hash de senha no caminho, ao contrário do login).

**4. Intervalo de 60 s por e-mail via o `created_at` do último token do usuário**, não em memória. Sobrevive a restart e vale entre instâncias. O rate limit por IP continua em memória, como hoje.

**5. Resend via `RestClient`**, `POST https://api.resend.com/emails` com `Authorization: Bearer`, sem SDK nem `spring-boot-starter-mail`. Interface `EnviadorEmail` com duas implementações: Resend (ativa quando `RESEND_API_KEY` existe) e "log" (padrão sem chave; loga o link só nos perfis `local`/`test`, nos demais loga um aviso sem o token e o e-mail não é enviado). O boot não falha sem a chave porque o deploy trata `RESEND_API_KEY` como opcional. Timeout curto de conexão e leitura. Falha é capturada, logada sem token e não propaga.

**6. Link com token no fragmento (`<APP_BASE_URL>/redefinir-senha#token=…`).** O fragmento não vai ao servidor, logo não aparece nos logs do Nginx nem no `Referer`. A página lê o token e o remove com `history.replaceState`. Alternativa descartada: query string (`?token=`), porque vaza em log de acesso e `Referer`.

**7. Revogação de sessões:** `RefreshTokenService` ganha `revogarTodos(usuarioId)` público (reusa a lógica de `revogarFamilia`), chamado na redefinição e no `PUT /me` quando há troca de senha. Access tokens já emitidos duram até expirar, como no logout atual; não se cria nova blocklist.

**8. Rate limit:** `AuthRateLimitFilter` passa a casar também `/auth/senha/esqueci` e `/auth/senha/redefinir`; `SecurityConfig` libera os dois como `permitAll` (POST); o Nginx ganha um `location = /auth/senha/esqueci` e `= /auth/senha/redefinir` com `limit_req zone=auth_abuse burst=10 nodelay`, no mesmo molde de `/auth/login`.

**9. Contrato:** os DTOs entram no `openapi.json`; `204` e `202` sem corpo. Regenerar conforme o `AGENTS.md`.

**10. Mobile só abre a web.** `LoginTela.kt` usa `LocalUriHandler.openUri` (já usado em `SugestoesGithubTela`). A origem web é derivada da base URL da API configurada no app, partindo da premissa de que em produção o Nginx serve SPA e API na mesma origem. Se `API_BASE_URL_*` apontar para outro host, a task de mobile adiciona uma propriedade `WEB_BASE_URL`.

## Risks / Trade-offs

- [Domínio sem SPF/DKIM no Resend: e-mails caem no spam ou só chegam ao dono da conta] → Registrar na task de config e no `.env.example`; produção exige domínio verificado antes de ligar a feature.
- [Falha de envio é silenciosa para o usuário] → Log de erro com contagem; o usuário pode pedir de novo após 60 s. Sem retry nesta change.
- [Diferença de tempo entre e-mail existente e inexistente] → Mitigada pelo envio assíncrono; risco residual de poucos ms aceito.
- [Rate limit por IP em memória reinicia com o processo] → Já é o comportamento atual; o intervalo por e-mail (banco) cobre o abuso mais danoso (spam de caixa alheia).
- [Access token continua válido até expirar após redefinir] → Mesma janela do logout; TTL do access token é curto.
- [Quem tem acesso à caixa de e-mail redefine a senha] → Inerente ao fluxo; token curto e de uso único reduz a janela.
- [Mobile abre navegador externo, sem volta automática ao app] → Aceito: o usuário redefine na web e volta a logar no app.

## Migration Plan

1. Aplicar `V38` (tabela nova, sem alterar dados existentes).
2. Definir `APP_BASE_URL`, `MAIL_FROM` e `RESEND_API_KEY` no ambiente; sem a chave a feature não envia e-mail (em `local`/`test` só loga o link; em `prod` só avisa, sem o token).
3. Rebuild da imagem do frontend para o Nginx novo (`limit_req` e rotas).
4. Rollback: reverter o deploy; a tabela nova pode ficar sem uso. Limpeza de tokens vencidos entra no job diário já existente de limpeza de refresh tokens.
