# mobile-lembrete-habitos-faltam Specification

## Purpose

Avisar no Android, em horários escolhidos pelo usuário, quantos hábitos ainda faltam cumprir no dia, sem ruído: nada é notificado quando não há pendência.

## Requirements

### Requirement: Lista de horários com limite
O app MUST manter uma lista de horários `HH:mm` para o lembrete de hábitos pendentes, ordenada, sem repetição e com no máximo 6 itens. Horário duplicado ou além do limite MUST ser rejeitado sem alterar a lista.

#### Scenario: Adicionar horário
- **GIVEN** a lista com 12:00 e 21:00
- **WHEN** o usuário adiciona 18:00
- **THEN** a lista fica 12:00, 18:00, 21:00

#### Scenario: Horário duplicado
- **GIVEN** a lista com 12:00
- **WHEN** o usuário adiciona 12:00
- **THEN** o app rejeita, informa que o horário já existe e a lista não muda

#### Scenario: Limite de 6
- **GIVEN** a lista com 6 horários
- **WHEN** o usuário tenta adicionar outro
- **THEN** a ação fica indisponível, a tela informa o limite e a lista não muda

#### Scenario: Horário salvo inválido
- **GIVEN** uma entrada salva no aparelho que não é `HH:mm` válida
- **WHEN** o app lê a lista
- **THEN** a entrada é descartada e as demais continuam

### Requirement: Liga/desliga geral e por horário
O lembrete MUST ter um interruptor geral e um interruptor por horário. Só dispara um horário se o geral e o próprio estiverem ligados. Desligar o geral MUST preservar a lista e os estados individuais.

#### Scenario: Desligar um horário
- **GIVEN** o geral ligado com 12:00, 18:00 e 21:00 ligados
- **WHEN** o usuário desliga 18:00
- **THEN** o agendamento das 18:00 é cancelado e os outros dois permanecem

#### Scenario: Desligar o geral e religar
- **GIVEN** o geral ligado com 18:00 desligado individualmente
- **WHEN** o usuário desliga e religa o geral
- **THEN** 12:00 e 21:00 voltam a ser agendados e 18:00 continua desligado

#### Scenario: Ligar pela primeira vez
- **GIVEN** nenhum horário salvo
- **WHEN** o usuário liga o geral
- **THEN** a lista passa a ter o horário padrão 18:00 ligado

### Requirement: Remover horário
Remover um horário MUST cancelar o agendamento dele e esquecer seu registro de último disparo.

#### Scenario: Excluir
- **GIVEN** os horários 12:00 e 18:00 agendados
- **WHEN** o usuário exclui 12:00
- **THEN** só o agendamento das 18:00 permanece

### Requirement: Aviso só quando houver pendência
No horário, o app MUST consultar os hábitos do dia e notificar somente se houver pelo menos um com `cumprido=false`. Hábito com métrica parcial MUST contar como pendente. O texto MUST ser "Faltam N hábitos hoje: A, B e mais K" (N≥3), "Faltam 2 hábitos hoje: A e B" ou "Falta 1 hábito hoje: A".

#### Scenario: Três pendentes
- **GIVEN** horários 12:00 e 18:00 ligados e 3 hábitos pendentes em cada consulta
- **WHEN** os dois horários chegam
- **THEN** duas notificações "Faltam 3 hábitos hoje: Ler, Treinar e mais 1" são exibidas

#### Scenario: Contagem atualizada
- **GIVEN** 3 pendentes às 12:00 e 1 pendente às 18:00
- **WHEN** os horários chegam
- **THEN** a segunda notificação diz "Falta 1 hábito hoje: Meditar"

#### Scenario: Tudo cumprido
- **GIVEN** todos os hábitos do dia com `cumprido=true`
- **WHEN** o horário chega
- **THEN** nenhuma notificação é exibida

#### Scenario: Nenhum hábito no dia
- **GIVEN** `/habitos/do-dia` vazio
- **WHEN** o horário chega
- **THEN** nenhuma notificação é exibida

#### Scenario: Métrica parcial
- **GIVEN** um hábito com valor registrado abaixo da meta e `cumprido=false`
- **WHEN** o horário chega
- **THEN** ele conta como pendente

### Requirement: Um disparo por horário por dia
Cada horário MUST disparar no máximo uma vez por dia local. O registro de "já disparou" MUST ser por horário e o dia vira à meia-noite do fuso do aparelho.

#### Scenario: Execução repetida
- **GIVEN** o horário das 12:00 já disparou hoje
- **WHEN** o sistema executa o trabalho das 12:00 de novo no mesmo dia
- **THEN** nada é exibido e a API não é consultada

#### Scenario: Virada de dia
- **GIVEN** o horário das 23:30 disparou ontem
- **WHEN** o horário chega hoje
- **THEN** o aviso é avaliado e pode ser exibido

#### Scenario: Horários independentes
- **GIVEN** 12:00 já disparou hoje
- **WHEN** chega 18:00
- **THEN** 18:00 é avaliado normalmente

### Requirement: Falhas silenciosas e permissão
O app MUST NOT exibir notificação de erro. Falha de rede, HTTP ou resposta inválida MUST pular o aviso do dia daquele horário e manter o agendamento do dia seguinte. Sem permissão de notificação a execução MUST ser pulada sem alterar a configuração. Sessão expirada MUST pular sem reagendar.

#### Scenario: API fora do ar
- **GIVEN** a consulta de hábitos falha por erro de rede ou 500
- **WHEN** o horário chega
- **THEN** nada é exibido e o horário continua agendado para amanhã

#### Scenario: Resposta do proxy em HTML
- **GIVEN** a resposta não é um JSON válido
- **WHEN** o horário chega
- **THEN** nada é exibido e nenhum erro aparece ao usuário

#### Scenario: Sem permissão
- **GIVEN** as notificações do app bloqueadas
- **WHEN** o horário chega
- **THEN** a execução é pulada por falta de permissão e a lista de horários não muda

#### Scenario: Execução atrasada demais
- **GIVEN** um horário de 12:00 executado pelo sistema às 14:30
- **WHEN** a execução começa
- **THEN** o aviso é descartado por estar fora da tolerância de 2 horas

### Requirement: Lista de hábitos que faltam hoje
A tela de lembretes MUST mostrar o cartão "Faltam hoje (N)" com os hábitos de `/habitos/do-dia` com `cumprido=false`, na ordem da API. Recolhido, MUST exibir no máximo 3. A lista é informativa: MUST NOT permitir concluir hábito nela.

#### Scenario: Recolhido
- **GIVEN** 23 hábitos pendentes
- **WHEN** a tela abre
- **THEN** o título mostra "Faltam hoje (23)", 3 hábitos aparecem e o botão diz "Ver todos (20 a mais)"

#### Scenario: Poucos pendentes
- **GIVEN** 2 hábitos pendentes
- **WHEN** a tela abre
- **THEN** os 2 aparecem e não há botão "Ver todos"

#### Scenario: Nada pendente
- **GIVEN** todos cumpridos ou `/habitos/do-dia` vazio
- **WHEN** a tela abre
- **THEN** o cartão informa que não falta nada hoje, sem lista nem paginação

### Requirement: Expansão e paginação de 10 em 10
Ao expandir, a lista MUST ser paginada com 10 hábitos por página, com "Anterior", "Próxima" e o intervalo "início–fim de N". Anterior MUST ficar desabilitado na primeira página e Próxima na última. Recolher MUST voltar a 3 itens e à primeira página.

#### Scenario: Primeira página
- **GIVEN** 23 pendentes e o cartão recolhido
- **WHEN** o usuário toca em "Ver todos"
- **THEN** aparecem 10 hábitos, "1–10 de 23", e Anterior fica desabilitado

#### Scenario: Última página
- **GIVEN** a lista expandida na página 2 de 23 pendentes
- **WHEN** o usuário toca em "Próxima"
- **THEN** aparecem 3 hábitos, "21–23 de 23", e Próxima fica desabilitado

#### Scenario: Exatamente 10 pendentes
- **GIVEN** 10 pendentes e o cartão expandido
- **WHEN** a lista aparece
- **THEN** há uma só página, "1–10 de 10", com Anterior e Próxima desabilitados

#### Scenario: Recolher
- **GIVEN** a lista expandida na página 3
- **WHEN** o usuário toca em "Recolher"
- **THEN** voltam 3 itens e, ao expandir de novo, a página é a primeira

### Requirement: Atualização e falha da lista de faltantes
A lista MUST ser buscada ao abrir a tela e ao voltar ao primeiro plano. Se a lista encolher, a página atual MUST ser ajustada para uma existente. Falha na busca MUST mostrar uma mensagem no cartão ("Não foi possível carregar os hábitos") sem afetar os horários.

#### Scenario: Voltar ao primeiro plano
- **GIVEN** a lista expandida e um hábito cumprido na web
- **WHEN** o usuário volta ao app
- **THEN** a lista é recarregada sem aquele hábito

#### Scenario: Lista encolhe na última página
- **GIVEN** a lista expandida na página 3 de 21 pendentes
- **WHEN** a recarga traz 19 pendentes
- **THEN** a página passa para a 2 ("11–19 de 19")

#### Scenario: Falha de rede
- **GIVEN** a busca de hábitos falha ou a resposta é HTML do proxy
- **WHEN** a tela abre
- **THEN** o cartão mostra a mensagem de erro e a lista de horários continua utilizável

### Requirement: Navegação e logout
Tocar na notificação MUST abrir a aba Hábitos. O logout MUST cancelar todos os agendamentos deste lembrete e remover as notificações exibidas por ele.

#### Scenario: Tocar na notificação
- **GIVEN** uma notificação de hábitos pendentes exibida
- **WHEN** o usuário toca nela
- **THEN** o app abre na aba Hábitos

#### Scenario: Logout
- **GIVEN** três horários agendados
- **WHEN** o usuário sai da conta
- **THEN** nenhum agendamento resta e as notificações de hábitos pendentes são removidas
