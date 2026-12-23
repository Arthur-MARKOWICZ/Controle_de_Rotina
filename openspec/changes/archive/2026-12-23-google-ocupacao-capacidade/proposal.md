# Proposal

## Why

O plano pode encher um dia que já está tomado por compromissos: a integração com o Google só envia prazos, não lê a ocupação (issue #220).

## What Changes

- Opt-in "descontar compromissos": o usuário autoriza a leitura da agenda principal e define uma janela diária (ex.: 18h–23h).
- Os minutos ocupados dentro da janela reduzem a capacidade do dia no plano (geração e ajuste) e no calendário.
- Eventos de dia inteiro, marcados como "livre", cancelados ou recusados são ignorados; sobreposições contam uma vez.
- Só a agenda principal é lida, então o calendário "Controle de Rotina" não conta duas vezes.
- A ocupação é lida em segundo plano e guardada como minutos por dia. Gerar o plano nunca chama o Google.
- A tela do plano e a do calendário mostram quanto foi descontado e por quê.
- Respostas de capacidade, calendário e status do Google ganham campos (aditivo). `horas` continua sendo a capacidade declarada.

Fora de escopo: agendas secundárias, janela por dia da semana ou cruzando a meia-noite, encaixar blocos por horário, telas no mobile.

## Capabilities

### New Capabilities
- `google-ocupacao-capacidade`: leitura da ocupação do Google, janela do usuário e desconto na capacidade.
- `ui-google-ocupacao`: ativar/desativar no card do Google e mostrar o desconto no plano e no calendário.

### Modified Capabilities
- `integracao-google-calendar`: o consentimento pode pedir o escopo de leitura, uma conexão ativa pode ampliar a permissão e o status informa permissão e janela.

## Impact

- Backend: `integracao/google`, `capacidade`, `planner`, `calendario`, export LGPD, migration V43 (a V42 é do feed iCal).
- API: `PUT`/`DELETE /integracoes/google/ocupacao` (prefixo já está no proxy). Contrato OpenAPI regenerado (front, MCP, validação Kotlin).
- Front web: card do Google, plano do dia, calendário.
- Externo: novo escopo `calendar.events.owned.readonly` na tela de consentimento do Google Cloud; o Google pode exigir verificação do app.
