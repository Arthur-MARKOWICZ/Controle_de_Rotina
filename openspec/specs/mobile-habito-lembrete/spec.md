# mobile-habito-lembrete Specification

## Purpose

Avisar no Android cada hábito do dia no horário preferencial e 5 ou 10 minutos antes, conforme `lembretesMinutosAntes` configurado na web, sem ruído (nada de aviso de hábito já cumprido) e sem depender de o app estar aberto.

## Requirements

### Requirement: Um aviso por hábito e antecedência
O app MUST agendar um aviso para cada par (hábito, antecedência) do dia, no instante `horarioPreferencial − antecedência` no fuso do aparelho, somente em dias em que o hábito aparece em `/habitos/do-dia`. Antecedências fora de {0, 5, 10} MUST ser ignoradas sem falhar. Reagendar o mesmo par MUST substituir o alarme anterior.

#### Scenario: Hábito 07:00 com lembretes 0 e 10
- **GIVEN** um hábito às 07:00 com `lembretesMinutosAntes` [0, 10] listado no do-dia de hoje
- **WHEN** o app agenda os avisos de hoje antes das 06:50
- **THEN** existem dois alarmes, às 06:50 e às 07:00 (horário do aparelho)

#### Scenario: Dia em que o hábito não está agendado
- **GIVEN** um hábito que não aparece em `/habitos/do-dia` de hoje
- **WHEN** o app agenda os avisos de hoje
- **THEN** nenhum alarme é criado para esse hábito

#### Scenario: Valor de antecedência desconhecido
- **GIVEN** um hábito às 07:00 com `lembretesMinutosAntes` [10, 15]
- **WHEN** o app agenda os avisos
- **THEN** só o aviso das 06:50 é criado e nada falha

#### Scenario: Reagendar substitui
- **GIVEN** um alarme das 06:50 já agendado para o hábito
- **WHEN** o app agenda de novo o mesmo par
- **THEN** continua existindo um único alarme das 06:50

### Requirement: Horário já passado não agenda
O app MUST NOT criar alarme cujo instante já passou. Um aviso no passado MUST NOT ser disparado de forma retroativa pelo agendamento.

#### Scenario: Abrir o app depois do horário
- **GIVEN** um hábito às 07:00 com lembretes [0, 10] e o app aberto às 06:55
- **WHEN** o app agenda os avisos
- **THEN** só o aviso das 07:00 é criado

#### Scenario: Tudo no passado
- **GIVEN** o app aberto às 08:00 e o hábito às 07:00
- **WHEN** o app agenda os avisos
- **THEN** nenhum alarme é criado

### Requirement: Cobertura sem abrir o app
O app MUST executar diariamente (~00:05 no fuso do aparelho) um agendamento que busca `/habitos/do-dia` de hoje e de amanhã e agenda os avisos. Do dia de amanhã MUST agendar apenas os avisos cujo instante cai até 00:09 de amanhã (hábitos de 00:00 a 00:09, com ou sem antecedência), pois o agendamento de amanhã às 00:05 chegaria tarde para eles. O worker MUST reencadear o próximo dia mesmo quando a API falhar.

#### Scenario: Aviso antes da meia-noite
- **GIVEN** um hábito de amanhã às 00:05 com lembretes [10]
- **WHEN** o agendamento roda hoje
- **THEN** existe um alarme hoje às 23:55 (BRT)

#### Scenario: Hábito às 00:00 na hora
- **GIVEN** um hábito de amanhã às 00:00 com lembretes [0]
- **WHEN** o agendamento roda hoje às 00:05
- **THEN** existe um alarme amanhã às 00:00 (BRT)

#### Scenario: Hábito de amanhã fora da janela
- **GIVEN** um hábito de amanhã às 07:00 com lembretes [0, 10]
- **WHEN** o agendamento roda hoje às 00:05
- **THEN** nenhum alarme de amanhã é criado para ele (o agendamento de amanhã cuida)

#### Scenario: Troca de dia
- **GIVEN** o app fechado desde ontem e um hábito às 07:00 com lembretes [0, 10]
- **WHEN** o agendamento diário roda às 00:05
- **THEN** os alarmes das 06:50 e 07:00 de hoje existem

#### Scenario: Falha da API no agendamento diário
- **WHEN** o agendamento diário roda sem rede
- **THEN** os alarmes já agendados ficam como estão e o próximo agendamento diário é reencadeado

#### Scenario: Lista vazia
- **GIVEN** alarmes agendados de hábitos que deixaram de ser do dia
- **WHEN** o agendamento recebe uma lista de hábitos vazia
- **THEN** todos os alarmes antigos de hábito são cancelados

### Requirement: Recheck no disparo
Ao disparar, o app MUST consultar o hábito na API. Se ele estiver `cumprido`, ausente do do-dia (pausado ou excluído) ou o aviso pertencer a um dia que não é o do hábito, MUST NOT notificar. Concluir o hábito antes do disparo MUST silenciar os avisos restantes do dia.

#### Scenario: Hábito cumprido antes do disparo
- **GIVEN** um aviso das 07:00 e o hábito concluído às 06:55
- **WHEN** o alarme das 07:00 dispara
- **THEN** nenhuma notificação é exibida

#### Scenario: Hábito pausado ou excluído
- **WHEN** o alarme dispara e o hábito não está no do-dia
- **THEN** nenhuma notificação é exibida

#### Scenario: Hábito pendente
- **WHEN** o alarme dispara e o hábito está no do-dia e não cumprido
- **THEN** a notificação é exibida

#### Scenario: Concluir no app
- **GIVEN** avisos das 06:50 e 07:00 agendados
- **WHEN** o usuário conclui o hábito no app às 06:40
- **THEN** os alarmes restantes do hábito para hoje são cancelados

### Requirement: Fallback com cache quando a API falha
Se a consulta no disparo falhar (rede, HTTP, JSON inválido), o app MUST notificar usando o estado salvo na agenda local. Sem agenda local para aquele aviso, MUST NOT notificar. Sessão expirada MUST NOT notificar. Nenhuma falha MUST gerar notificação de erro.

#### Scenario: Sem rede com cache
- **GIVEN** a agenda local com o hábito não cumprido
- **WHEN** o alarme dispara sem rede
- **THEN** a notificação é exibida

#### Scenario: Cache diz cumprido
- **GIVEN** a agenda local marcando o hábito como cumprido
- **WHEN** o alarme dispara sem rede
- **THEN** nenhuma notificação é exibida

#### Scenario: Sem rede e sem cache
- **GIVEN** nenhuma entrada na agenda local para o aviso
- **WHEN** o alarme dispara sem rede
- **THEN** nenhuma notificação é exibida e nenhuma notificação de erro aparece

#### Scenario: Resposta malformada
- **WHEN** a API devolve HTML (proxy) no disparo
- **THEN** o aviso é tratado como falha: usa o cache se existir, senão silêncio

#### Scenario: Sessão expirada
- **WHEN** a renovação do token falha com sessão expirada no disparo
- **THEN** nenhuma notificação é exibida

### Requirement: Tolerância curta de atraso
O app MUST notificar somente até 10 minutos depois do horário-alvo do aviso (`horarioPreferencial − antecedência`). Depois disso MUST descartar o aviso sem notificar. Execução adiantada até 5 minutos MUST ser aceita.

#### Scenario: Execução atrasada demais
- **GIVEN** um aviso das 06:50 e o alarme executado às 07:05 por Doze
- **THEN** nenhuma notificação é exibida

#### Scenario: Execução dentro da tolerância
- **GIVEN** um aviso das 07:00 e o alarme executado às 07:08
- **THEN** a notificação é exibida

#### Scenario: Aviso não repete
- **GIVEN** o aviso (hábito, antecedência, dia) já exibido
- **WHEN** o alarme é executado de novo (retry ou reboot)
- **THEN** nenhuma segunda notificação é exibida

### Requirement: Conteúdo e navegação
A notificação MUST usar o título do hábito e o texto "<título> — começa em N min" para antecedências 5 e 10, e "<título> — agora" para 0. Tocar nela MUST abrir o app na aba Hábitos. Na tela bloqueada MUST aparecer apenas o texto genérico dos demais lembretes. Cada (hábito, antecedência, dia) MUST ter um id de notificação próprio, para os avisos não se substituírem.

#### Scenario: Antecedência 10
- **WHEN** o aviso de 10 min do hábito "Ler" é exibido
- **THEN** o texto é "Ler — começa em 10 min"

#### Scenario: Na hora
- **WHEN** o aviso de 0 min do hábito "Ler" é exibido
- **THEN** o texto é "Ler — agora"

#### Scenario: Toque na notificação
- **WHEN** o usuário toca na notificação de hábito
- **THEN** o app abre na aba Hábitos (e no login se não houver sessão)

#### Scenario: Dois hábitos no mesmo horário
- **WHEN** dois hábitos às 07:00 disparam
- **THEN** duas notificações distintas ficam na bandeja

### Requirement: Permissão e status visível
Sem permissão de notificação, o app MUST NOT falhar ao agendar ou disparar; o aviso MUST ser pulado com o motivo "sem permissão". A tela de lembretes MUST mostrar o status dos lembretes de hábito: quantos avisos de hoje estão agendados ou que estão bloqueados por falta de permissão, com a ação de liberar. O app MUST NOT pedir a permissão por conta própria ao agendar.

#### Scenario: Sem permissão
- **GIVEN** a permissão de notificação negada
- **WHEN** o app agenda ou o alarme dispara
- **THEN** nada quebra, nenhuma notificação aparece e o disparo é registrado como pulado por falta de permissão

#### Scenario: Status bloqueado
- **GIVEN** hábitos com lembretes e a permissão negada
- **WHEN** o usuário abre a tela de lembretes
- **THEN** a linha de hábitos mostra que os avisos estão bloqueados e oferece liberar a permissão

#### Scenario: Status com avisos agendados
- **GIVEN** a permissão concedida e 3 avisos futuros hoje
- **WHEN** o usuário abre a tela de lembretes
- **THEN** a linha mostra 3 avisos agendados hoje

#### Scenario: Nenhum hábito com lembrete
- **WHEN** nenhum hábito do dia tem lembretes
- **THEN** a linha informa que nenhum hábito pede aviso e orienta configurar na versão web

### Requirement: Reboot, logout e isolamento
O app MUST restaurar os alarmes futuros da agenda local após reinício do aparelho. O logout ou a sessão encerrada MUST cancelar todos os alarmes, limpar as notificações de hábito e apagar a agenda local. A agenda MUST ser isolada por usuário: um novo login MUST NOT herdar entradas do usuário anterior.

#### Scenario: Reinício do aparelho
- **GIVEN** alarmes futuros na agenda local
- **WHEN** o aparelho reinicia
- **THEN** os alarmes futuros são recriados e os passados são descartados

#### Scenario: Logout
- **WHEN** o usuário encerra a sessão
- **THEN** nenhum alarme de hábito permanece e a agenda local fica vazia

#### Scenario: Outro usuário no mesmo aparelho
- **GIVEN** logout do usuário A e login do usuário B
- **WHEN** um alarme antigo seria executado
- **THEN** ele não existe e nenhuma notificação de A aparece para B

### Requirement: Virada de dia em BRT
Os instantes MUST ser calculados no fuso do aparelho com o relógio injetável, incluindo a virada da meia-noite e a troca de fuso.

#### Scenario: Meia-noite
- **GIVEN** o relógio fixo em 23:59 BRT e um hábito às 00:00 com lembrete 0 no do-dia de amanhã
- **WHEN** o app agenda
- **THEN** o alarme existe às 00:00 BRT de amanhã, um minuto à frente

#### Scenario: Troca de fuso
- **GIVEN** alarmes agendados e o aparelho muda de fuso
- **WHEN** o app volta ao primeiro plano
- **THEN** os alarmes são recalculados no fuso novo
