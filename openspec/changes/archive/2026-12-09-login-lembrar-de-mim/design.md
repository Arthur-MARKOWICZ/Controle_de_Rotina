# Design

## Context

O refresh token é opaco, guardado só como hash em `refresh_token` e rotacionado a cada `POST /auth/refresh` (o antigo é revogado, um novo é emitido com `agora + refresh-token-ttl`). O mesmo TTL único é lido em dois lugares: `RefreshTokenService.emitir` (grava `expires_at`) e `RefreshCookieFactory.criar` (`Max-Age`). `LoginRequest` só tem `email` e `senha`. A limpeza (`deleteExpiradosOuRevogadosAntesDe`) apaga o que expirou ou foi revogado há mais de 7 dias, medido por `expires_at`/`revoked_at`, portanto não toca tokens ativos.

Como cada refresh reemite o token, a duração escolhida no login precisa acompanhar a cadeia de rotações; senão a sessão de 30 dias volta a 5 no primeiro refresh. Ver proposal.md.

## Goals / Non-Goals

**Goals:**
- Duração por sessão (5 ou 30 dias) escolhida no login e herdada em cada rotação.
- Compatibilidade total: cliente que não envia `lembrar` e tokens já emitidos seguem em 5 dias.

**Non-Goals:**
- Teto absoluto de 30 dias desde o login (a janela continua deslizante).
- Cookie de sessão para quem desmarca.
- Mudar o app mobile ou a UI de gerenciar sessões.

## Decisions

1. **Coluna `lembrar boolean NOT NULL DEFAULT false` em `refresh_token`** (migração `V37`). `rotacionar` lê `atual.isLembrar()` e emite o próximo com o mesmo valor. Alternativa descartada: inferir pela diferença `expires_at - created_at`, que é implícita e quebra se um TTL mudar na configuração.
2. **Dois TTLs na configuração**: `refresh-token-ttl` (5d) e `refresh-token-ttl-lembrar` (30d) em `SecurityProperties.Jwt`. Um helper `ttlRefresh(boolean lembrar)` escolhe o valor, usado tanto pelo service quanto pela factory, para os dois nunca divergirem. A propriedade nova é obrigatória (sem default em código), e entra também em `src/test/resources/application.yml`.
3. **`emitir(UUID usuarioId, boolean lembrar)`** e `RefreshCookieFactory.criar(String token, boolean lembrar)`. `SessaoTokens` e `Rotacao` passam a carregar `lembrar`, para o controller montar o cookie com o `Max-Age` certo tanto no login quanto no refresh.
4. **`LoginRequest.lembrar` é `Boolean` (nulo = `false`)**, sem `@NotNull`, porque é opcional. Valor não booleano falha na desserialização e vira `400`. Por ser campo de **request** opcional, não precisa de `@Nullable` no contrato; o `openapi.json` o descreve como não obrigatório.
5. **Frontend**: o estado `lembrar` fica em `LoginPage` e `login()` de `authApi.ts` envia `lembrar`. O tipo do request vem do `schema.d.ts` gerado. O checkbox usa `<label>` envolvendo o `<input type="checkbox">`, com estilo no CSS de auth (`auth-home.css`), reaproveitando `accent-color` e tokens existentes.

## Risks / Trade-offs

- [Sessão de 30 dias em aparelho compartilhado] → o checkbox vem desmarcado por padrão e o logout continua revogando o token. Aviso explícito no rótulo foi descartado nesta change (opção 1 do comparativo), podendo ser revisto.
- [Janela deslizante: quem usa a cada <30 dias nunca precisa logar de novo] → igual ao comportamento atual com 5 dias e aceito; teto absoluto fica como evolução.
- [Migração em tabela com tokens ativos] → `ADD COLUMN ... NOT NULL DEFAULT false` é rápida e não reescreve semântica; tokens antigos viram "não lembrados", o que é o comportamento que já tinham.
- [Esquecer a propriedade nova em algum ambiente] → falha na subida (propriedade obrigatória), em vez de silenciosamente dar 0 dias.
- [Rate limit de login (5/min por IP)] → inalterado.

## Migration Plan

1. Deploy com a migração `V37` (coluna com default). O backend novo lê `lembrar = false` dos tokens existentes.
2. Rollback: reverter o código; a coluna extra é inofensiva e pode ficar. Tokens de 30 dias emitidos continuam válidos até o `expires_at` gravado.
3. Definir `refresh-token-ttl-lembrar` em `application.yml` antes do deploy (o proxy não muda: nenhum prefixo de controller novo).
