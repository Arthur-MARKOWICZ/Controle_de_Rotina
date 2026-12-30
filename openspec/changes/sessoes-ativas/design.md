# Design

## Context

Motivação em `proposal.md`. Specs: `auth-sessoes`, `ui-sessoes-ativas`, delta de `mcp-autorizacao-dispositivo`.

Hoje cada renovação web cria um `refresh_token` novo sem identidade estável. `created_at` é o instante da rotação. Reapresentar um refresh revogado por logout ou revogação manual derruba a família web. O cookie `refresh_token` tem `Path=/auth`. O Android já envia esse cookie em `/auth/*`.

## Goals / Non-Goals

**Goals:**
- Identidade de sessão estável entre rotações.
- Listar e encerrar sessões web/Android sem afetar agentes MCP.
- Encerrar um aparelho perdido sem desconectar os outros (P6).
- Compatibilidade com a versão anterior em rollback (colunas anuláveis + atribuição preguiçosa).

**Non-Goals:**
- Cortar o access token na hora.
- Guardar IP ou User-Agent bruto.
- Nova origem `ANDROID` no enum de autorização.

## Decisions

### D1. `sessao_id` estável na cadeia de refresh
Colunas anuláveis: `sessao_id UUID`, `sessao_iniciada_em TIMESTAMPTZ`, `dispositivo VARCHAR(80)`, `motivo_revogacao VARCHAR(16)`. Índice parcial `WHERE revoked_at IS NULL AND sessao_id IS NOT NULL`.

Backfill: cada token **ativo** recebe `sessao_id` próprio; MCP usa `agente_id`. `sessao_iniciada_em = created_at`. `dispositivo` nulo.

Login web gera `sessao_id` novo. Rotação copia os três campos. Token sem `sessao_id` (rollback da versão anterior) recebe atribuição preguiçosa na rotação e na listagem.

### D2. Dispositivo sem IP
`X-Cliente` no formato `android/<versão>` (validar, limitar tamanho, ignorar se inválido) → `"App Android"`. Caso contrário, resumo do User-Agent ("Chrome no Windows"). Cabeçalho nunca autoriza. Sem IP.

### D3. Sessão atual pelo cookie
`GET /auth/sessoes` e `POST /auth/sessoes/revogar-outras` leem o cookie `refresh_token` (Path=/auth), buscam por `token_hash` em consulta somente leitura e conferem `usuario_id` = Bearer. Sem detecção de reuso. Sem claim nova no JWT.

Se `revogar-outras` não identificar a sessão atual, falha com `409` e não revoga nada.

### D4. Revogação MANUAL não é reuso
Motivos: `ROTACAO`, `LOGOUT`, `MANUAL`, `REUSO`, `SENHA`. Nulos antigos mantêm o comportamento atual.

Antes da janela de 10 s: se o token (ou qualquer token da mesma `sessao_id`) foi revogado como `MANUAL`, refresh responde só `401`. Na corrida em que `revogarSeAtivo` devolve 0, reler o motivo no banco.

Logout continua `LOGOUT` e o reuso após logout continua derrubando a família. Reuso verdadeiro (`ROTACAO` fora da janela) continua. Troca/redefinição de senha usa `SENHA`.

`DELETE` de sessão alheia ou inexistente → `404` uniforme. Sessão já encerrada do próprio usuário → sucesso idempotente (`204`).

### D5. Lock da sessão
Rotação e revogação da mesma sessão chamam `pg_advisory_xact_lock` sobre o hash do `sessao_id`, na mesma ordem, e filtram sempre por `usuario_id`. A revogação repete o UPDATE (padrão MCP) para pegar o sucessor inserido pela rotação concorrente.

### D6. UI
Web: card independente abaixo de "Alterar senha". `ConfirmDialog` ganha `tomConfirmar`, `focoInicial`, `conteudoExtra`, `confirmando`, `rotuloConfirmando`, todos opcionais. Na nova tentativa de carga, o foco só volta ao botão ou ao título se ainda estiver no botão, no `body` ou nulo; encerrar sessão continua levando o foco ao próximo controle ou ao título. Android: tela empilhada a partir do Perfil. O texto introdutório só entra na ordem de foco enquanto recebe o foco de fallback e permanece focável até perder esse foco. Textos da spec de design da issue.

## Risks / Trade-offs

- Access token segue válido até 15 min: a confirmação avisa.
- User-Agent pode ser genérico: cai em "Dispositivo não identificado".
- Cookie ausente na listagem: sessões aparecem com `atual=false`; `revogar-outras` recusa.
