# Design

## Context

Ver `proposal.md` para a motivação. Estado atual relevante:

- `POST /auth/login` emite access JWT (15 min) e um refresh opaco, guardado só como hash em `refresh_token`, entregue em cookie `refresh_token`. `POST /auth/refresh` rotaciona o refresh. O `api-client` do MCP já extrai esse cookie e o reenvia.
- `RefreshToken` não tem origem, rótulo nem último uso. A rotação cria um token novo a cada refresh, então "o agente" precisa sobreviver à rotação.
- `SecurityConfig` libera por lista explícita as rotas públicas de `/auth`; o resto exige JWT. O Nginx tem `location ^~ /auth` e locations exatas com `limit_req` para login e recuperação de senha.
- O ADR-0001 manda a sessão local do MCP ficar em `mcp-session.json` (`0600`) e proíbe tokens em log.
- A rota `/mcp/...` do front não pode coincidir com um prefixo de API: o Nginx e o Vite mandariam a navegação para a API e o usuário veria `404` ou JSON em vez do app.

## Goals / Non-Goals

**Goals:**
- Sessão do MCP obtida sem senha no terminal, aprovada no app já logado.
- Cada agente identificável, listável e revogável individualmente.
- Reaproveitar `RefreshToken`, o cookie, a rotação e a revogação que já existem.

**Non-Goals:**
- Escopos por permissão configuráveis: o agente tem uma allowlist fixa de rotas (D10), igual para todos.
- Reconfirmar senha ao aprovar, push ou e-mail de aviso, aprovação pelo celular.
- Publicar o pacote no npm.
- Mudar o login web.

## Decisions

### D1. Endpoints sob `/auth/dispositivo`, sem prefixo novo
Tudo fica em `/auth/dispositivo/...` (códigos, token, aprovar, negar, agentes). O proxy já cobre `/auth`, então não há mudança em `vite.config.ts`, `nginx.conf` (além do limite) nem `API_PROXY.md` para o prefixo. A rota do front é `/mcp/autorizar`.
*Alternativa:* controller em `/mcp`. Rejeitada: exigiria prefixo no proxy e colidiria com a rota do front (ver Context).

### D2. Entidade `autorizacao_dispositivo`
Tabela nova com `id`, `device_code_hash`, `user_code_hash`, `rotulo`, `status` (`PENDENTE`, `APROVADO`, `NEGADO`, `ENTREGUE`), `usuario_id` (nulo até aprovar), `expires_at`, `ultima_consulta_em`, `created_at`.
- `deviceCode`: 32 bytes aleatórios em base64url; `userCode`: 8 caracteres do alfabeto `ABCDEFGHJKMNPQRSTUVWXYZ23456789` (sem 0, O, 1, I, L), exibido `XXXX-XXXX`. 31^8 ≈ 8,5e11 combinações; com 10 min de vida e limite por IP, adivinhar é inviável.
- Ambos guardados como SHA-256 (mesmo padrão do `TokenOpaco` do refresh). O `userCode` é normalizado (maiúsculas, sem hífen) antes do hash.
- Troca de estado por `UPDATE ... WHERE status = 'PENDENTE'` e verificação do número de linhas: garante "um único aprovador" sob concorrência e a entrega única (`APROVADO` → `ENTREGUE`).
*Alternativa:* guardar em memória/cache. Rejeitada: o app pode ter mais de uma instância e perderia códigos em restart.

### D3. Entrega reaproveita o login
`/token` aprovado chama o mesmo caminho de `AuthService.login`: emite access e `refreshTokenService.emitir(usuarioId, lembrar = true)` e responde com o mesmo cookie. O CLI não precisa de código novo para guardar a sessão. Sessão longa porque o agente não tem "sessão do navegador" para fechar.

### D4. Identificar o agente ao longo da rotação
Colunas novas em `refresh_token`: `origem` (`WEB` padrão, `MCP`), `rotulo` e `ultimo_uso_em`, mais `agente_id` (UUID estável). Ao rotacionar, o token novo herda `origem`, `rotulo` e `agente_id` e atualiza `ultimo_uso_em`. A lista agrupa pelo token ativo de cada `agente_id`; revogar marca como revogado o token ativo e impede novas rotações.
*Alternativa:* tabela `agente` separada com FK. Mais limpa, porém mexe na rotação em dois lugares. Fica como evolução se surgirem escopos.

### D5. Revogar não derruba o access já emitido
Revogar o refresh basta para parar a renovação; o access vale até 15 min. Não há `jti` guardado por agente para a lista negra de `AccessTokenRevogacaoService`. Aceito e documentado na spec. Guardar o último `jti` por agente fica como melhoria.

### D6. Anti-abuso
- Nginx: `/auth/dispositivo/codigo` usa a zona do login (5 r/m, rajada 10). `/auth/dispositivo/token` precisa de zona própria de 30 r/m com rajada 10 (D12), porque o polling a cada 5 s (12/min) excederia a taxa base do login.
- Backend: o `AuthRateLimitFilter` tem três limitadores por IP: o de login (20/min, inclui `/codigo`), um só para `/token` (30/min) e um para consulta/aprovar/negar (30/min, por padrão de caminho com `{userCode}`). Ver D12.
- `ultima_consulta_em` + intervalo de 5 s dá o `429` de "polling rápido" por código, independente do IP.
- `GET autorizacoes/{userCode}` exige JWT; erros sempre `404` genérico para não revelar se um código existiu.

### D7. Aprovar não reconfirma a senha
O usuário já está logado e o código tem 10 min de vida. O risco real é phishing de código ("digite este código"); a tela mostra o rótulo do agente, a hora do pedido e a lista do que o agente pode fazer (a allowlist da D10), e o usuário só chega nela vindo do próprio terminal. Reconfirmar a senha fica fora, e pode ser adicionado depois sem mudar o contrato.

### D8. CLI: código por padrão
`login-cli` chama `/codigo`, imprime código e URL, e faz polling respeitando `intervaloSegundos` (backoff ao receber `429`, teto de 10 minutos). `--senha` mantém `runInteractiveLogin`. O `rotulo` vem de `os.platform()` mais a variável do host quando existir. A base da URL de autorização é `CONTROLE_ROTINA_API_BASE_URL`, pois front e API ficam na mesma origem atrás do Nginx; se a origem do front for diferente, o usuário abre o app e digita o código (a tela aceita os dois caminhos).

### D9. Receitas no front
Os trechos por agente são funções puras (host, URL da instância, caminho do clone) → texto, cobertas por teste unitário. A URL da instância vem de `window.location.origin`. O caminho do clone é só um campo de texto, guardado em `localStorage`; nada vai para o servidor. Quando o pacote for publicado no npm, troca-se o comando em um único lugar.

### D10. Escopo do agente: claim `origem=MCP` e allowlist
O access token emitido para sessão de agente (`DispositivoService.trocar` e toda rotação de refresh `MCP`) leva a claim `origem=MCP`; o `Rotacao` devolve a origem para o `AuthService.refresh` propagá-la. O `JwtAuthenticationFilter` lê a claim e, para `origem=MCP`, só deixa passar a lista de **método + caminho** que `mcp/src/api-client.ts` chama (tarefas: listar, criar, ver, editar; `GET /capacidades/resolvida`, `POST /capacidades/overrides`; planos: ver, gerar, blocos, aprovar; execuções: listar, iniciar, concluir, abortar; `GET /historico/dia` e `/semana`; `GET /me`; `POST /auth/refresh` e `/auth/logout`); o resto responde `403` ProblemDetail com título "Agente sem permissão" direto no filtro (antes do controller). Token web não tem a claim e não é afetado. Sem a claim = web; por isso só o caminho do agente emite `origem=MCP` (teste garante).
*Alternativa:* authority `ROLE_AGENTE` + `hasRole` no `SecurityConfig`. Rejeitada: espalharia a allowlist em `requestMatchers` e a lista é curta e estável, melhor num só lugar.
*Consequência:* a allowlist é por método e caminho (não por prefixo): `DELETE /tarefas/{id}`, `/tarefas/{id}/github-issue` e a prévia, que usam a integração GitHub do usuário, ficam bloqueados. Um agente não pode aprovar outro código, revogar agentes nem tocar em conta, projetos ou integrações; um token de agente vazado não escala para a conta.

### D11. Rotação e revogação por agente, sem corrida
- A rotação só revoga o token atual por `UPDATE refresh_token SET revoked_at = :agora WHERE id = :id AND revoked_at IS NULL`; 0 linhas = outro pedido já o gastou (reuso) e responde `401`.
- Token revogado ou reusado de origem `MCP` revoga somente o `agente_id` dele; só sessão `WEB` continua revogando a família do usuário (reuso é sinal de roubo; um agente revogado pelo usuário não é).
- A revogação do agente repete o `UPDATE ... WHERE agente_id = ? AND revoked_at IS NULL` uma segunda vez: sob READ COMMITTED a segunda instrução enxerga o token que uma rotação concorrente acabou de inserir (a primeira esperou o lock da linha antiga e não o via). Depois dela, nenhum token do agente fica ativo.

### D13. Renovações simultâneas da sessão web não derrubam a família
Duas abas chamando `POST /auth/refresh` quase juntas com o mesmo cookie fazem a 2ª perder a rotação; tratar isso como reuso derrubaria a sessão válida emitida pela 1ª. Janela de tolerância: se o token apresentado foi revogado **por rotação** há no máximo `app.security.refresh-reuse-window` (padrão 10 s, `Clock` injetado), a 2ª requisição responde `401` sem efeito colateral (a sessão emitida pela 1ª segue ativa). "Revogado por rotação" = existe um token do mesmo usuário e origem com `created_at` igual ao `revoked_at` do apresentado (a rotação usa o mesmo `agora` nos dois); logout e revogação manual não criam sucessor, então não ganham tolerância e sem coluna nova. Fora da janela, ou sem sucessor, o reuso segue como em D11 (web derruba a família; MCP revoga só o `agente_id`). Quando o UPDATE condicional perde a corrida, o `revoked_at` é relido do banco (a entidade carregada ainda o tem nulo).

### D12. Limitadores do filtro de rate limit
Três baldes por IP: `login` (login, cadastro, senha, `/codigo`; `requests-per-minute`, 20), `token` (30) e `decisao` (consulta, aprovar e negar, 30). `/token` precisa de balde próprio porque dois agentes no mesmo NAT consultam a cada 5 s (24/min) e consumiriam o do login; consulta/aprovar/negar tem balde próprio porque são GET/POST autenticados de uso humano que não devem competir com o login nem entre si nos casos de IP compartilhado. O Nginx de `/token` sobe para 30 r/m (rajada 10).

### D13. Rótulo e hora do pedido
O rótulo aceita só caracteres imprimíveis: rejeita (`400` "Rótulo inválido") qualquer ponto de código de controle, formatação (inclui bidi `U+202A..202E`, `U+2066..2069`, `U+200B..200F`), separadores de linha/parágrafo, uso privado ou não atribuído. Impede um rótulo que se disfarce ou quebre a tela. A consulta devolve `criadoEm` e a tela mostra "pedido às HH:mm" para o usuário conferir com o horário do comando no terminal.

### D14. Aprovar é idempotente para o mesmo usuário
Aprovar um código `APROVADO`/`ENTREGUE` pelo mesmo `usuario_id` responde `204` (clique duplo não vira "Código não encontrado" na tela). Outro usuário, ou outra decisão, continua `409`. Negar grava `usuario_id`.

## Risks / Trade-offs

- [Phishing de código: alguém convence o usuário a aprovar o código de outro] → tela mostra rótulo e sistema do agente, texto "só autorize se você rodou o comando agora", expiração de 10 min e revogação visível.
- [Agente continua com access por até 15 min após revogar] → documentado (D5); nesse prazo ele só alcança a allowlist (D10).
- [Polling de 5 s por até 10 min por login] → custo desprezível; zona própria no Nginx (D6).
- [Refresh herdando `agente_id` complica a rotação] → cobrir com teste de rotação que preserva rótulo e atualiza `ultimo_uso_em`.
- [Migração em `refresh_token`] → colunas com padrão (`origem = 'WEB'`), sem reescrever linhas existentes; reversível.
- [Receitas dos hosts mudam] → trechos isolados em um arquivo, com teste de snapshot por host.

## Migration Plan

1. Flyway: criar `autorizacao_dispositivo` e adicionar as colunas em `refresh_token` com padrão.
2. Subir backend e Nginx com os endpoints e os limites; o front antigo continua funcionando.
3. Subir o front (rota e abas) e atualizar o MCP; `pnpm auth-login` antigo segue válido enquanto o CLI novo não for usado.
4. Rollback: o front some com a rota; os endpoints novos ficam sem uso. As colunas novas são inofensivas.

## Open Questions

- O nome do host para o rótulo ("Cursor", "Claude Code") não é padronizado no protocolo MCP. Se não houver variável confiável, o rótulo fica só com o sistema operacional e o usuário reconhece pelo horário. Não muda specs nem tarefas.
