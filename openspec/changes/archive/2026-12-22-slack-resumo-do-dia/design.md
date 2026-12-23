# Design

## Context

Não há nada de Slack no repositório. `integracao/google` dá o molde: properties tudo-ou-nada, `IntegracaoStateService` para o `state`, conexão única por usuário, `TokenCifrador` (hoje preso a `GoogleCalendarProperties`), página de retorno no front. `PlannerGeracaoDiariaJob` gera os planos às 06:00 com `PostgresAdvisoryLock`. O plano corrente (`RASCUNHO` ou `APROVADO`) vem de `PlanoConsultaService.buscarPorData`; blocos têm ordem e duração, sem horário. `/integracoes` já está no proxy e os endpoints novos exigem login como os demais, sem mudança no `SecurityConfig`.

## Goals / Non-Goals

**Goals:** enviar o resumo do dia com desconexão efetiva; deixar `team_id` e `slack_user_id` gravados para o comando da segunda change.

**Non-Goals:** comando `/rotina add`, horário configurável, lista de canais, reenvio, rotação de tokens do Slack.

## Decisions

### 1. Bot token com `chat:write`, não incoming webhook
O bot manda DM passando o ID do usuário como canal e posta em canais para os quais foi convidado. O webhook fixa o canal na instalação e a documentação não garante DM. `chat:write.public` não é pedido: o convite é a autorização do canal. `authed_user.id`, `team.id` e `access_token` são obrigatórios na resposta de `oauth.v2.access`; sem qualquer um, a conexão falha.

### 2. Destino nunca pode ser uma pessoa
`chat.postMessage` com um `U…` abre DM com aquela pessoa. Por isso o valor digitado só é aceito como ID de canal (`^[CG][A-Z0-9]{8,}$`) ou nome (`#?[\p{Ll}\p{N}._-]{1,80}`, gravado com `#`). A DM usa sempre o `slack_user_id` da própria conexão. O nome é minusculizado (o Slack só tem nomes em minúsculas) depois de conferido o ID de canal; IDs de pessoa (`U…`, `W…`, `D…`) são recusados antes disso. Grava-se o nome (para exibir) e o ID devolvido pelo Slack no teste (para enviar), então renomear o canal não quebra o envio.

### 3. Modelo (`V41__slack_conexao.sql`)
`id`, `usuario_id` (único, FK com cascade), `team_id`, `slack_user_id`, `bot_token_cifrado`, `canal` e `canal_id` (nulos = DM), `situacao` (`ATIVA`/`REVOGADA`), `erro_envio` (nulo), `ultimo_envio` (date), `created_at`. A exclusão de conta não precisa de listener: a cascata basta.

### 4. Endpoints (`/integracoes/slack`)
`GET` (disponivel, conectado, situacao, canal, erroEnvio, conectadoEm), `GET /instalar`, `POST /conexoes` (201), `PUT /destino` `{canal?: string}` (nulo = DM), `DELETE` (204). Erros: 409 já conectado, 404 não conectado, 400 formato de canal, 422 canal recusado pelo Slack (título distinto por motivo), 502 Slack fora, 503 indisponível ou limite de taxa, seguindo os status já usados no Google.

### 5. Desconectar só apaga a linha
`auth.revoke` desativaria o bot, que é compartilhado por todos os usuários do mesmo workspace. O app continua instalado no Slack; o diálogo de confirmação diz que ele pode ser removido lá.

### 6. Chave de cifra própria, cifrador compartilhado
`TokenCifrador` sai de `integracao/google` para `integracao` e passa a receber a chave no construtor; Google e Slack criam cada um o seu. Config `app.slack`: `APP_SLACK_CLIENT_ID`, `APP_SLACK_CLIENT_SECRET`, `APP_SLACK_REDIRECT_URI`, `APP_SLACK_TOKEN_ENCRYPTION_KEY`, tudo ou nada. Reusar a chave do Google amarraria uma integração à outra.

### 7. Envio
`@Scheduled(cron = "0 0 7 * * *", zone = BRT)` com advisory lock próprio. Para cada conexão ativa: sem blocos, pula; senão marca `ultimo_envio = hoje` com update condicional e só então chama o Slack. Marcar antes garante no máximo uma mensagem; uma falha transitória não é reenviada (`shortcut:` adicionar fila de reenvio se virar problema). `RestClient` com timeouts de conexão e leitura; erros do Slack vêm em `ok:false` e o corpo é sempre conferido.

`token_revoked`, `invalid_auth` e `account_inactive` marcam `REVOGADA`. `not_in_channel`, `channel_not_found` e `is_archived` preenchem `erro_envio`, sem cair para DM por conta própria. Qualquer outra falha (timeout, 5xx, limite de taxa, outro `ok:false`, token que não decifra) grava `falha_envio`, sem reenvio. Sucesso limpa `erro_envio`.

### 8. Formato e prévia
```
*Rotina de terça, 22/12*
1. Estudar Cálculo, 1h30
2. Revisar PR do app, 45 min
_Plano aguardando sua aprovação_
```
Escapar `&`, `<`, `>` (nesta ordem) e trocar quebras de linha do título por espaço. O exemplo fica em `frontend-web/src/integracao/slackResumoExemplo.txt`: o card o importa como texto e um teste do backend exige que o formatador produza exatamente esse arquivo para os mesmos dados. Assim a prévia não diverge do envio.

A mensagem de teste é fixa ("Conexão com o Rotina confirmada. O resumo do dia chega aqui às 07:00."), sem títulos.

## Risks / Trade-offs

- [Convidar o bot para um canal permite que qualquer usuário do Rotina do mesmo workspace do Slack envie o próprio resumo para lá] → aceito.
- [Reinício às 07:00 perde o dia] → aceito; sem reenvio nesta versão.
- [Geração das 06:00 passar de 07:00] → quem não tiver plano fica sem resumo no dia; improvável no volume atual.
- [Dois usuários do mesmo workspace: um aponta para o canal onde o outro convidou o bot] → expõe só os próprios títulos; aceito.
- [Formato da resposta do OAuth difere do documentado] → os testes usam stub; há uma tarefa de verificação com um workspace real.
- [`*` ou `_` em títulos alteram a formatação] → cosmético; aceito.
- [`/invite` e DM na aba de mensagens dependem da configuração do app no Slack] → verificar no teste real.

## Migration Plan

Criar o app no Slack (escopo de bot `chat:write`, redirect `https://<domínio>/perfil/integracoes/slack/retorno`, aba de mensagens ligada) e definir as variáveis. Sem elas nada muda. Rollback: imagem anterior; a tabela `V41` fica sem uso.

## Open Questions

- Para workspaces além do próprio, o app precisa de distribuição pública no Slack. Não muda o código; decidir ao criar o app.
