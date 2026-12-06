# Proposal

## Why

Os lembretes locais do Android (`mobile-lembretes-locais`) têm um único horário por tipo (Resumo 08:00, Prazo 19:00). Quem quer ser lembrado do que ainda falta fazer nos hábitos ao longo do dia (ex.: 12:00, 18:00 e 21:00) não tem como. Esta change (issue #124, H-04 da #120) adiciona um lembrete "o que falta hoje" com quantidade livre de horários, que só avisa quando ainda há hábito pendente.

## What Changes

- Novo lembrete **Hábitos pendentes** na tela Perfil > Lembretes: liga/desliga geral e uma lista de horários, cada um com seu próprio liga/desliga, "Excluir" e "+ Adicionar horário" (opção 6 do comparativo `.ui-opcoes/mobile-lembrete-habitos-faltam.html`).
- Cartão **Faltam hoje (N)** na mesma tela, informativo: mostra 3 hábitos pendentes; "Ver todos" expande e pagina de 10 em 10 (Anterior/Próxima, "1–10 de N"); "Recolher" volta a 3. Os dados vêm de `/habitos/do-dia`, buscado ao abrir a tela e ao voltar das configurações.
- Em cada horário ligado o app consulta `/habitos/do-dia` e, se houver hábito `cumprido=false`, notifica "Faltam 3 hábitos hoje: Ler, Treinar e mais 1". Tudo cumprido ou nenhum hábito no dia → nada. Métrica parcial conta como pendente.
- Limite de **6 horários** (decisão da issue, fixa e sem configuração); horário duplicado é rejeitado.
- Um disparo por horário por dia (`ultimoDia` por horário) e um agendamento do WorkManager por horário; remover ou desligar um horário cancela o agendamento dele.
- Mesmas regras dos lembretes existentes: tolerância de 2 h, só com rede, falha de API silenciosa, sem permissão a execução é pulada, logout cancela tudo.
- Toque na notificação abre a aba Hábitos.
- Fora de escopo: alarme exato, texto configurável, horário por hábito (isso é a H-03), edição pela web, iOS, mudança de backend ou de contrato.

## Capabilities

### New Capabilities
- `mobile-lembrete-habitos-faltam`: lembrete local "o que falta hoje" dos hábitos, com lista de horários configuráveis (lista, limite, liga/desliga por horário, disparo, conteúdo, falhas, logout e a lista paginada de hábitos que faltam hoje na tela).

### Modified Capabilities

(nenhuma: `mobile-lembretes-locais` ainda não foi arquivado em `openspec/specs/`, e os requisitos de Resumo e Prazo não mudam)

## Impact

- Mobile `shared` (Kotlin): `dominio/` (limite, validação, ordenação e texto do aviso, puros), `lembrete/` (preferências de horários, executor, agendador por horário, ViewModel), `ui/LembretesTela.kt` (novo cartão), `AppDependencias`.
- Mobile `androidApp`: agendador por horário (WorkManager), worker e `MainActivity` (destino Hábitos), reaproveitando `LembretesAndroid.kt`.
- Convive com a change `mobile-lembretes-habitos` (H-03): ambas precisam de `Notificacao.id` e `DestinoLembrete.HABITOS`; quem entrar primeiro cria, a segunda reaproveita.
- A tela passa a fazer uma leitura de `/habitos/do-dia` ao abrir (a mesma já usada pelo app). Sem mudança de backend, contrato OpenAPI ou proxy. Cobertura: pisos do Kover só sobem.
