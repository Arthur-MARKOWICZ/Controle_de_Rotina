# Proposal

## Why

Só quem conecta o Google Calendar vê o plano fora do app (issue #219, OPP-014). Um feed iCal assinável cobre Outlook, Apple Calendar e Thunderbird sem OAuth.

## What Changes

- Novo feed somente leitura em `GET /calendario/feed.ics`, protegido por um token secreto na URL: blocos dos planos aprovados e prazos de tarefas, de hoje (BRT) em diante.
- API autenticada para gerar, regenerar, configurar e desativar o feed. Regenerar invalida a URL anterior.
- Horário opcional "começar o dia às": com ele os blocos são empilhados a partir desse horário; sem ele, cada bloco é um evento de dia inteiro. Prazos aparecem no instante exato.
- Card "Calendário (iCal)" em Perfil → Integrações.

## Capabilities

### New Capabilities
- `feed-ical`: gestão da URL secreta e conteúdo do feed iCal.
- `ui-feed-ical`: card na tela de integrações para gerar, copiar, configurar horário e desativar.

### Modified Capabilities

Nenhuma.

## Impact

- Backend: pacote `calendario`, migração Flyway nova, `SecurityConfig` (rota pública).
- Front: `integracao/IntegracoesPage`, `nginx.conf` (location nova), `API_PROXY.md`.
- Infra: template do Nginx da VPS (reaplicar com `install-https.sh`).
- Trocar ou redefinir a senha passa a desativar o feed.
- Contrato: `contract/openapi.json` e `schema.d.ts` (front e MCP) regenerados.
- Sem dependência nova. Sem quebra de API.
