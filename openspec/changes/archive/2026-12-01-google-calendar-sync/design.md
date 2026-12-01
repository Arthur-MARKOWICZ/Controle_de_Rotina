# Design

## Context

Motivação e escopo: ver `proposal.md`. Requisitos: `specs/integracao-google-calendar` e `specs/ui-google-calendar`.

Estado atual:
- `integracao/IntegracaoStateService` já emite e valida o `state` por provedor (`aud = integracao-<provedor>`, TTL de 10 min). O Google só passa a ser um novo provedor.
- `integracao/github` é o modelo a seguir: properties opcionais com `disponivel()`, cliente `RestClient` com timeouts e erro uniforme (502), entidade por usuário, service, controller `/integracoes/github`, `DesinstalacaoNaExclusaoDeConta` (escuta `ContaExcluindoEvent`, age depois do commit, best-effort) e a conexão no `ExportService`.
- O prefixo `/integracoes` já está no proxy do web (`vite.config.ts`, `nginx.conf`). O web tem a página de integrações com o card do GitHub e `GithubRetornoPage`.
- `Tarefa.prazo` é um `Instant` (pode ser nulo). Status: `PENDENTE`, `EM_PROGRESSO`, `FINALIZADA`, `ATRASADA`, `CANCELADA`. A exclusão é soft delete (`deletedAt`). O status muda por vários caminhos (`TarefaService`, execução, fechamento de issue do GitHub, `TarefaAtrasoJob`).
- Há jobs `@Scheduled` com zona BRT e `Clock` como bean. A regra do projeto é não chamar HTTP externo dentro de transação.
- Migration atual: V34.

## Goals / Non-Goals

**Goals:**
- Um estado desejado simples ("a tarefa tem evento se for elegível"), calculado a partir do banco e comparado com o que existe, para que qualquer caminho que mude uma tarefa acabe refletido no Google.
- Sincronização idempotente: repetir, rodar em paralelo ou cair no meio não duplica evento.
- Nenhuma falha do Google atrapalha salvar uma tarefa.
- Sem dependência nova.

**Non-Goals:**
- Sentido inverso (Google → app) e qualquer ligação com o planner ou a capacidade.
- Fila durável ou broker. A tabela de vínculo mais o job de reconciliação fazem esse papel.
- Abstração genérica de "provedor de calendário". Só existe o Google.
- Webhooks/push do Google Calendar (`events.watch`).

## Decisions

### D1. Pacote `integracao/google`, fluxo controller → service → entity
`GoogleCalendarProperties` (`app.google.*`), `GoogleOAuthClient` (troca de `code`, renovação e revogação), `GoogleCalendarClient` (calendário e eventos), `TokenCifrador`, entidades `GoogleCalendarConexao` e `GoogleCalendarEvento`, repositórios, `IntegracaoGoogleService` (conectar, status, desconectar), `GoogleCalendarSyncService` (reconciliação), `GoogleCalendarSyncJob`, `DesconexaoNaExclusaoDeConta` e `IntegracaoGoogleController` (`@RequestMapping("/integracoes/google")`).

### D2. Configuração opcional
`app.google.client-id`, `client-secret`, `redirect-uri` e `token-encryption-key`, vindos de `APP_GOOGLE_CLIENT_ID`, `APP_GOOGLE_CLIENT_SECRET`, `APP_GOOGLE_REDIRECT_URI` e `APP_GOOGLE_TOKEN_ENCRYPTION_KEY`, com padrão vazio. Mais `oauth-url`, `token-url` e `calendar-api-url` com os endereços do Google como padrão, sobrescritos nos testes.

- `disponivel()` só é verdadeiro com as quatro primeiras preenchidas.
- Preenchida pela metade, ou com a chave de cifra inválida, a API **falha ao subir** (como o `JwtSecretValidator` e a chave do GitHub). Vazia por inteiro, a integração fica indisponível (503 nos endpoints) e o job não faz nada.

### D3. OAuth do servidor, com `RestClient` direto no REST do Google
Fluxo de código: a URL de consentimento leva `client_id`, `redirect_uri`, `response_type=code`, `scope=https://www.googleapis.com/auth/calendar.app.created`, `access_type=offline`, `prompt=consent` (garante que o Google devolva refresh token) e `state`. O backend troca o `code` em `POST {token-url}` com o `client_secret`, e renova com `grant_type=refresh_token`. O `access_token` (1 h) **não é guardado**: é pedido a cada rodada de sincronização e usado em memória.

Escopo `calendar.app.created`: cria calendários secundários e permite gerenciar **só** eventos e dados dos calendários que o app criou. A agenda principal fica inacessível por construção, o que sustenta a decisão do calendário dedicado.

Alternativas descartadas: o SDK `google-api-client` (dezenas de dependências para cinco chamadas REST) e o escopo `calendar.events` (acesso à agenda inteira do usuário, pedido de verificação mais pesado).

### D4. Refresh token cifrado em repouso
AES-256-GCM com IV aleatório por valor, guardado como `iv || ciphertext` em base64. A chave tem 32 bytes em base64 (`openssl rand -base64 32`). `TokenCifrador` expõe só `cifrar` e `decifrar`. O token decifrado vive apenas em variável local, nunca em log, exceção ou DTO.

Alternativa descartada: guardar em texto claro, como o `webhook-secret` fica em variável de ambiente. O refresh token dá acesso a dados de terceiros e fica no banco, que vai para backups.

### D5. Modelo de dados (migration V35)
- `google_calendar_conexao`: `id`, `usuario_id` (`UNIQUE`, FK `ON DELETE CASCADE`), `calendar_id`, `refresh_token_cifrado`, `situacao` (`ATIVA`/`REVOGADA`), `sincronizando_ate` (nulo ou instante, a trava de D8), `created_at`.
- `google_calendar_evento`: `tarefa_id` (PK, FK `ON DELETE CASCADE`), `conexao_id` (FK `ON DELETE CASCADE`), `data_dia` (`date`), `titulo` (`varchar`, o que foi enviado), `sincronizado_em`.

`data_dia` e `titulo` são o "último estado enviado". Comparar com o desejado dispensa consultar o Google para saber se algo mudou. A PK por `tarefa_id` garante um evento por tarefa.

### D6. Estado desejado × estado existente (reconciliação)
`sincronizar(usuarioId)` faz, com a conexão `ATIVA`:
1. **Desejado:** tarefas do usuário com `deletedAt` nulo, prazo não nulo e status em `PENDENTE`, `EM_PROGRESSO` ou `ATRASADA`. Para cada uma: `data_dia` = dia civil do prazo em BRT (`PeriodoBRT.ZONE`) e `titulo`.
2. **Existente:** linhas de `google_calendar_evento` da conexão.
3. **Diferença:** sem vínculo → criar; vínculo com `data_dia` ou `titulo` diferentes → atualizar; vínculo sem tarefa desejada → apagar.
4. Cada operação é uma chamada ao Google **fora de transação**, seguida de um `INSERT`/`UPDATE`/`DELETE` curto no vínculo.

Uma tarefa que muda por qualquer caminho (inclusive um novo no futuro) entra na próxima diferença sem que o código dela precise saber de Google. É por isso que a reconciliação é o mecanismo principal, e o gatilho de D9 é só uma otimização de latência.

`shortcut: lê todas as tarefas elegíveis do usuário a cada rodada, sem filtro por data de alteração; trocar por um corte por updated_at se alguém passar de alguns milhares de tarefas ativas.`

Alternativa descartada: um hook por operação (criar → insere, editar → atualiza...). Todo caminho novo que muda status (como o fechamento por issue do GitHub) precisaria lembrar de chamar o hook, e um esquecimento deixaria evento órfão.

### D7. Id do evento determinístico
O evento é criado com `id` = UUID da tarefa sem hífens (32 caracteres hexadecimais, que o Google aceita: `a-v` e `0-9`). Se a requisição for repetida depois de uma queda entre o Google e o banco, o Google responde 409, e o código trata isso como "já existe" e segue para a atualização. Assim não nasce evento duplicado nem preciso adivinhar um `event_id` perdido.

Um evento apagado no Google continua existindo como `cancelled` e ocupa o id: ao recriar, o 409 é seguido de um `PUT` com `status: confirmed`. **Validar esse caminho num teste contra o Google real (spike) antes de fechar a tarefa 5.** Se não funcionar, o fallback é gerar um id novo (`<uuid-sem-hifens>` + sufixo de versão) e guardá-lo em `google_calendar_evento`.

### D8. Trava por usuário com lease
Duas sincronizações do mesmo usuário (job + gatilho) não podem rodar juntas. A conexão tem `sincronizando_ate`; antes de começar, `UPDATE ... SET sincronizando_ate = :agora + 2 min WHERE id = :id AND (sincronizando_ate IS NULL OR sincronizando_ate < :agora)`. Se afetou 0 linhas, outra rodada está ativa e esta termina sem fazer nada (o job cobre depois). Ao fim, zera a coluna. Segue o padrão de UPDATE condicional do projeto, não segura transação durante HTTP e se recupera sozinho se o processo morrer (a lease expira).

### D9. Gatilho rápido e job de segurança
- **Gatilho:** `TarefaService` publica `TarefaAlteradaEvent(usuarioId)` em criar, atualizar, excluir e restaurar. Um listener `@TransactionalEventListener(AFTER_COMMIT)` agenda `sincronizar(usuarioId)` num executor assíncrono de uma thread. Sem conexão ativa, retorna sem fazer nada. Qualquer exceção é capturada e logada: salvar a tarefa nunca falha por causa do Google.
- **Job:** `@Scheduled(fixedDelay = 5 min)` percorre as conexões `ATIVA` e chama `sincronizar` para cada uma, uma por vez, com pausa curta entre elas. Cobre os caminhos sem gatilho (execução, issue do GitHub), as falhas temporárias e as mudanças feitas direto no Google (D6: o app é a fonte da verdade).

Reconciliar também o que o usuário mexeu no Google exige consultar os eventos: `events.list` no calendário dedicado, filtrado pelos ids dos vínculos (`privateExtendedProperty` com o `tarefaId`), uma vez por rodada. O que estiver a menos ou diferente é refeito.

### D10. Falhas do Google
`GoogleCalendarClient` e `GoogleOAuthClient` traduzem:
- `invalid_grant` ou 401 na renovação → `GoogleAcessoRevogadoException` → conexão `REVOGADA`, e o job passa a ignorá-la.
- 404 no calendário → recria o calendário, descarta os vínculos e refaz.
- 404/410 ao apagar evento → conta como apagado.
- 429, 5xx, rede, timeout → `GoogleIndisponivelException` (502 nos endpoints síncronos; na reconciliação, a rodada do usuário para e o resto fica para o próximo ciclo).
- 403 por cota ou `accessNotConfigured` → mesmo tratamento de indisponível, com `WARN` (é configuração errada, não falha passageira).

Timeouts de 3 s para conectar e 10 s para ler, como no GitHub. Mensagens de erro e logs nunca incluem token, `client_secret` nem corpo bruto da resposta.

### D11. Desconectar e excluir a conta
- `DELETE /integracoes/google`: lê a conexão, apaga o calendário no Google (`DELETE /calendars/{id}`), revoga o token, e só então remove a conexão (os vínculos saem por cascata). Falha do Google → 502 e nada local muda. 404/410 do calendário conta como apagado. Conexão `REVOGADA`: pula as chamadas ao Google e remove só o local, porque o token já não vale.
- Exclusão de conta: `DesconexaoNaExclusaoDeConta` escuta `ContaExcluindoEvent`, lê `calendar_id` e o token cifrado antes da cascata e, depois do commit, tenta apagar o calendário e revogar. Qualquer falha vai para o log.

### D12. Carga inicial
Ao confirmar a conexão, depois de gravar, dispara `sincronizar(usuarioId)` pelo mesmo executor assíncrono. A resposta de `POST /integracoes/google/conexoes` não espera. Se a carga cair no meio, o job de 5 min completa.

### D13. Web
Card novo no mesmo arquivo da página de integrações, ao lado do GitHub, com o cliente `integracaoGoogleApi` (matriz padrão de clientes de API) e `GoogleRetornoPage` na rota `/perfil/integracoes/google/retorno`, com proteção contra dupla execução (o mesmo `useRef` do retorno do GitHub). O card do Google não derruba o do GitHub se o status falhar.

## Risks / Trade-offs

- **App em modo de teste no Google** → o refresh token expira em 7 dias e o limite é de 100 usuários de teste. Para uso real, publicar o app. `calendar.app.created` deve exigir menos verificação que `calendar.events`, mas **confirmar na tela de consentimento do Google Cloud** antes de assumir. Tarefa operacional registrada em `tasks.md`; o código trata a expiração como `REVOGADA` e pede reconexão.
- **Cota do Google Calendar** → carga inicial grande pode bater em 429. Mitigação: reconciliação em ordem estável, parar a rodada no 429 e continuar no ciclo seguinte; a carga se completa sozinha.
- **Privacidade** → o título da tarefa vai para o Google. Mitigação: só título e data, aviso explícito no card, apagado na desconexão e na exclusão de conta. O título pode ser sensível, e o usuário decide conectar sabendo disso.
- **Latência de até 5 min** nos caminhos sem gatilho (execução, issue do GitHub) → aceita; o gatilho cobre as edições manuais, que são as que o usuário espera ver na hora.
- **Tarefas `ATRASADA` antigas** entram na carga inicial e podem poluir o calendário com datas passadas → mantido de propósito, para o evento continuar onde o prazo estava. Se incomodar, a regra muda numa linha de D6.
- **Id determinístico de evento (D7)** → comportamento do Google para ids de eventos apagados precisa de validação real; há um fallback descrito.
- **`events.list` por rodada** custa uma chamada por usuário a cada 5 min → desprezível na escala atual; revisar se o número de conexões crescer.
- **Usuário apaga o calendário "Controle de Rotina" no Google** → recriado na próxima rodada (D10). Pode surpreender, mas é coerente com "o app é a fonte da verdade".

## Migration Plan

1. Aplicar a V35 (aditiva; nada existente muda).
2. Criar o projeto no Google Cloud, habilitar a Google Calendar API, criar o cliente OAuth "aplicativo da Web" com a URI de redirecionamento `https://<domínio>/perfil/integracoes/google/retorno` e a tela de consentimento.
3. Definir as quatro variáveis `APP_GOOGLE_*` no ambiente. Sem elas, a integração fica indisponível e nada mais muda.
4. Rebuild do frontend (o prefixo `/integracoes` já está no `nginx.conf`, então nenhuma regra nova de proxy).
5. Rollback: remover as variáveis desativa a integração. As tabelas ficam inertes. Para limpar de vez, desconectar pelo app antes (apaga o calendário no Google).

## Open Questions

- Cor ou prefixo no título do evento por prioridade? Fica para depois, sem impacto nas specs.
- Mostrar no card a data da última sincronização? Depende de guardar `ultimo_sync_em`; decidir no UI sem mudar as specs.
