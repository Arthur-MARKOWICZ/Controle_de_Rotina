# Proposal

## Why

A H-02 (change `habito-lembretes-horario`, issue #122) cria o dado "quando lembrar" no hábito, mas nada no celular o consome: o app só lê `/habitos/do-dia` e os lembretes locais existentes (`mobile-lembretes-locais`) cobrem só o resumo do dia e o aviso de prazo, um disparo por tipo por dia. Esta change (issue #123, H-03 da #120) faz o Android avisar cada hábito na hora e 5/10 minutos antes.

## What Changes

- Agendamento por `(hábito, antecedência)` com `AlarmManager.setAndAllowWhileIdle` (inexato, sem permissão especial). O alarme dispara um trabalho curto que rechecia o hábito e notifica. O WorkManager continua só para o worker diário.
- Worker diário (~00:05 no fuso do aparelho) busca `/habitos/do-dia` de hoje e de amanhã e agenda os alarmes, para funcionar sem abrir o app. Abrir o app e voltar ao primeiro plano também reagendam.
- Hábitos às 00:00–00:09 com antecedência: o aviso cai às 23:5x do dia anterior, então o agendamento do dia D também olha o do-dia de D+1.
- Agenda local persistida (hábito, dia, antecedência, horário-alvo, título, `cumprido`): serve para cancelar alarmes antigos, reagendar após reboot e como cache de fallback.
- No disparo, a API é consultada de novo: hábito `cumprido`, ausente (pausado/excluído) ou fora de hoje → silêncio. Se a API falha, notifica com o cache. Isso **substitui** o critério da #123 "API falha → falha silenciosa".
- Tolerância curta: só notifica até 10 min depois do horário-alvo do aviso (a tolerância de 2 h dos lembretes existentes não se aplica a hábitos).
- Texto "Ler — começa em 10 min" / "Ler — agora"; toque abre a aba Hábitos. Valores de antecedência fora de {0, 5, 10} são ignorados.
- Concluir o hábito no app cancela os avisos restantes do dia. Logout cancela tudo e apaga a agenda local.
- Tela de lembretes ganha uma linha de status dos lembretes de hábito (agendados hoje / bloqueado sem permissão) com a ação de liberar a permissão já existente.
- Fora de escopo: editar lembretes no app (continua na web), "resumo do que falta" em horário configurável (item 2 da #120), minutos livres, alarme exato (`SCHEDULE_EXACT_ALARM`), iOS.

## Capabilities

### New Capabilities
- `mobile-habito-lembrete`: avisos locais por hábito no Android (agendamento, recheck, cache, tolerância, conteúdo, permissão, logout).

### Modified Capabilities

(nenhuma: `mobile-lembretes-locais` ainda não foi arquivado em `openspec/specs/`, e os requisitos de resumo/prazo não mudam)

## Impact

- Mobile `shared` (Kotlin): `lembrete/` (novo agendador de hábitos, executor e agenda persistida), `dominio/` (regras puras de instante, tolerância e texto), `estado/HabitosViewModel` (reagendar ao carregar/concluir), `AppDependencias`, `LembretesViewModel`/`LembretesTela` (status).
- Mobile `androidApp`: `AgendadorAlarmManager`, `ReceptorAlarmeHabito`, receiver de `BOOT_COMPLETED`, worker diário, `AndroidManifest.xml` (`RECEIVE_BOOT_COMPLETED`), `MainActivity` (extra de destino Hábitos).
- Depende da H-02 (`HabitoDoDia.lembretesMinutosAntes`); esta change não adiciona o campo. Sem mudança de backend, contrato ou proxy.
- Cobertura: pisos do Kover só sobem.
