# Tasks

## 1. Backend: gestão do feed

- [x] 1.1 Migração `ical_feed` (próxima versão livre), entidade e repositório; verificar que a aplicação sobe nos ITs
- [x] 1.2 `GET/POST/PUT/DELETE /calendario/feed` reusando `TokenOpaco`; IT cobrindo geração, regeneração que invalida a anterior, 401, 404 sem feed, 400 de horário, isolamento entre usuários e exclusão de conta

## 2. Backend: conteúdo do feed

- [x] 2.1 Gerador iCal puro; testes unitários de escape, dobra em 75 octetos com acentos, CRLF, calendário vazio, dia inteiro, horários empilhados e virada de meia-noite
- [x] 2.2 `IcalFeedService` e `GET /calendario/feed.ics` com `permitAll` (GET/HEAD); IT com `Clock` fixo cobrindo plano vigente, hábito, prazos 23:30 BRT, finalizada/excluída, token inválido → 404, conta excluída e `Cache-Control`
- [x] 2.3 Regenerar contrato (`ContratoOpenApiIT` + `gerar:contrato` no front e no MCP); verificar que `mvn test` passa e a cobertura não caiu
- [x] 2.4 Conferir que o Sentry do backend não envia a query string do feed (teste ou configuração)

## 3. Front

- [x] 3.1 Cliente `icalFeedApi` com a matriz de erros (2xx, 400, 401→refresh, 404, 409, 500, HTML do proxy); testes do arquivo passando
- [x] 3.2 Card "Calendário (iCal)" em `IntegracoesPage` (gerar, copiar, horário, regenerar/desativar com confirmação, rótulos acessíveis); testes do componente e `npm run build`
- [x] 3.3 `location ^~ /calendario/feed` no `nginx.conf` (sem access log, com limite de taxa), atualizar `API_PROXY.md`; teste de proxy no padrão de `apiProxy.integracoes.test.ts`

## 4. Integração

- [x] 4.1 Subir a stack com rebuild do front, assinar a URL em um app de calendário (ou validar o `.ics`) e conferir horários em BRT e a revogação

## 5. Achados de revisão

- [x] 5.1 Sem `error_page` no location do feed; `location` sem logs no template da VPS; testes de proxy
- [x] 5.2 Horário e desativação por query direta (token não regravado, sem 500 em concorrência); ITs
- [x] 5.3 Trocar/redefinir senha apaga o feed; aviso no card; testes

## Workflow follow-up

- Rodar `install-https.sh` na VPS no deploy.
- Benchmark: rodado em 2026-12-23, falhou em `/habitos` (p95 17,2 ms vs 4,2); o usuário decidiu seguir sem repetir.
