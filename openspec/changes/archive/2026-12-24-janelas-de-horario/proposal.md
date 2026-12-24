## Why

O plano diz quanto fazer em cada dia, mas não em que horário (issue #225, OPP-016). Com janelas disponíveis (ex.: 19h–22h), o planejador passa a dizer quando fazer cada bloco.

## What Changes

- Cadastro de janelas de horário por dia da semana (várias por dia, sem exceção por data).
- Em dia com janela, a capacidade disponível é `min(declarada, total das janelas − compromissos do Google)`.
- Os blocos gerados recebem hora de início dentro das janelas. O que não cabe inteiro fica sem horário, com aviso.
- No rascunho, o usuário pode mandar dividir um bloco de tarefa que não coube ("Dividir"). Hábito não é dividido.
- O horário aparece na web (plano do dia e calendário), no app Android (tela Hoje) e no feed iCal.
- Sem janelas configuradas, nada muda.

Fora do escopo: janelas por data, desviar do horário dos compromissos do Google, dividir pelo mobile/MCP, configurar janelas pelo mobile/MCP, arrastar blocos para outro horário.

## Capabilities

### New Capabilities

- `janelas-horario`: cadastro das janelas, limite de capacidade, posicionamento e divisão dos blocos.
- `ui-janelas-horario`: configuração na web e exibição do horário na web e no Android.

### Modified Capabilities

- `google-ocupacao-capacidade`: em dia com janela, o compromisso consome o espaço das janelas, não as horas declaradas.
- `feed-ical`: bloco com horário sai nesse horário; bloco que não coube fica fora do feed.

## Impact

- Backend: migration nova (janelas e horário do bloco), pacotes `capacidade`, `planner`, `calendario`, export/exclusão de conta.
- API: `GET`/`PUT /capacidades/janelas` e `POST /planos/{planoId}/blocos/{blocoId}/dividir`; campos novos em capacidade resolvida, bloco do plano e bloco do calendário. Contrato e tipos regenerados. O prefixo `/capacidades` já está no proxy.
- Front: `CapacidadePage`, plano do dia, calendário. Mobile: `shared` (modelo e tela Hoje).
