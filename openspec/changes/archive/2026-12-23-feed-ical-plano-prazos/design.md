# Design

## Context

`CalendarioService` já monta planos aprovados e prazos por período (máx. 31 dias). `BlocoPlano` tem ordem e duração, mas não horário. `TokenOpaco` (32 bytes + SHA-256) já serve refresh token e redefinição de senha. O nginx do front só tem `location = /calendario`.

## Goals / Non-Goals

**Goals:** feed assinável, revogável, sem dependência nova.

**Non-Goals:** escrita pelo cliente de calendário, horário por dia ou por bloco, filtros, ETag/cache, mobile, MCP.

## Decisions

- **Tabela `ical_feed`** (`usuario_id` único com `ON DELETE CASCADE`, `token_hash` único, `inicio_dia time` nulo, `created_at`), na próxima versão Flyway livre (hoje V42). Guardar só o hash; alternativa (cifrar para reexibir com `TokenCifrador`) exigiria chave configurada em todo ambiente.
- **Token em query string** (`feed.ics?token=…`), mantendo o caminho pedido na issue. `permitAll` para GET e HEAD só nessa rota. Token inválido → 404, sem distinguir os casos.
- **URL montada no front** a partir de `window.location.origin` + o token devolvido: o backend não precisa de configuração de URL pública.
- **Consulta própria e enxuta** (`IcalFeedService`), reusando os repositórios de `CalendarioService`, sem o limite de 31 dias, sem capacidade e sem hábitos do dia. Título de bloco de hábito vem do hábito (o calendário atual deixa vazio). Sem limite futuro: o volume é o que o usuário aprovou ou agendou.
- **iCal escrito à mão** (uma classe pura): escape, dobra em 75 octetos, CRLF. ical4j é desnecessário para `VEVENT` simples. Horários em UTC (`…Z`), convertidos de `PeriodoBRT.ZONE`, sem `VTIMEZONE`.
- **UID**: `bloco-{blocoId}@controle-rotina` e `prazo-{tarefaId}@controle-rotina`. Replanejar troca os blocos; o cliente remove os que sumiram.
- **Senha**: trocar ou redefinir a senha apaga o `ical_feed`, junto da revogação dos refresh tokens.
- **Concorrência**: horário e desativação são `UPDATE`/`DELETE` diretos; o JPA nunca regrava a linha inteira (um token revogado voltaria a valer).
- **nginx**: `location ^~ /calendario/feed` (proxy para o backend, sem fallback para a SPA), com `access_log off`, `error_log … crit`, sem `error_page` (o redirecionamento interno voltaria a logar) e `limit_req` próprio (30 r/m, burst 10, por IP). O Nginx da VPS (`infra/nginx/controle-rotina.https.conf.template`) tem o mesmo `location` sem logs. No Vite o prefixo `/calendario` já cobre.

## Risks / Trade-offs

- [Token na URL vai para logs] → `access_log off` no nginx do front; o template do Nginx da VPS também (só vale depois de rodar `install-https.sh` na VPS); conferir que o Sentry não envia a query string.
- [URL vazada expõe o plano] → somente leitura, revogável, aviso na tela.
- [Blocos que passam da meia-noite com horário configurado] → viram eventos no dia seguinte; aceito.
- [Google/Outlook atualizam assinaturas com atraso de horas] → limitação do cliente; informar no card.

## Migration Plan

Migração só cria tabela. Rollback: voltar a imagem; a tabela pode ficar.
