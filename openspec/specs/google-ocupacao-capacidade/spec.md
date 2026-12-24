# google-ocupacao-capacidade Specification

## Purpose

Lê os compromissos da agenda principal do Google do usuário e reduz a capacidade diária pelo tempo ocupado dentro da janela que ele escolheu.

## Requirements

### Requirement: Ativar e desativar o desconto
`PUT /integracoes/google/ocupacao` com `inicio` e `fim` (hora BRT, `fim` depois de `inicio`) MUST gravar a janela e agendar a leitura, sem esperar por ela. `DELETE` no mesmo caminho MUST apagar a janela e a ocupação guardada. O desconto MUST começar desativado.

#### Scenario: Ativar
- **GIVEN** uma conexão ativa com permissão de agenda
- **WHEN** o usuário envia `18:00`–`23:00`
- **THEN** a resposta é 200 com o status e a janela gravada

#### Scenario: Janela inválida
- **WHEN** `fim` é igual ou anterior a `inicio`, ou um dos dois falta
- **THEN** a resposta é 400 e a janela anterior é mantida

#### Scenario: Sem permissão de agenda ou conexão revogada
- **GIVEN** uma conexão sem a permissão de leitura, ou `REVOGADA`
- **WHEN** o usuário chama `PUT`
- **THEN** a resposta é 409 com `$.title` "Permissão de agenda não concedida" e nada é gravado

#### Scenario: Sem conexão
- **GIVEN** que só outro usuário tem conexão
- **WHEN** o usuário chama `PUT` ou `DELETE`
- **THEN** a resposta é 404 com `$.title` "Conexão com Google Calendar não encontrada" e a conexão do outro não muda

#### Scenario: Desativar
- **WHEN** o usuário chama `DELETE /integracoes/google/ocupacao`, mesmo duas vezes
- **THEN** a resposta é 204 e a capacidade volta à declarada

### Requirement: O que conta como ocupado
O sistema MUST ler só a agenda principal e contar apenas eventos com hora marcada que ocupam tempo. Eventos de dia inteiro, marcados como "livre", cancelados, recusados pelo usuário ou de local de trabalho MUST NOT contar. Convites sem resposta ou "talvez" MUST contar.

#### Scenario: Evento de dia inteiro
- **GIVEN** um evento de dia inteiro "ocupado" e uma reunião das 19h às 20h no mesmo dia
- **WHEN** a leitura roda com janela 18h–23h
- **THEN** o dia tem 60 minutos ocupados

#### Scenario: Evento livre, cancelado ou recusado
- **WHEN** os eventos na janela são "livre", cancelados ou recusados
- **THEN** o dia tem 0 minutos ocupados

#### Scenario: Eventos do próprio app
- **GIVEN** prazos espelhados no calendário "Controle de Rotina"
- **WHEN** a leitura roda
- **THEN** eles não entram na ocupação

### Requirement: Minutos ocupados dentro da janela
Para cada dia BRT, de hoje aos 30 dias seguintes, a ocupação MUST ser a união dos trechos dos eventos que caem dentro da janela.

#### Scenario: Sobreposição
- **GIVEN** reuniões 19h–20h30 e 20h–21h
- **WHEN** a leitura roda
- **THEN** o dia tem 120 minutos ocupados

#### Scenario: Parcialmente fora da janela
- **GIVEN** janela 18h–23h e uma reunião 17h–19h
- **THEN** contam 60 minutos

#### Scenario: Fora da janela
- **GIVEN** janela 18h–23h e uma reunião às 10h
- **THEN** o dia tem 0 minutos ocupados

#### Scenario: Evento que atravessa a meia-noite
- **GIVEN** janela 18h–23h59 e um evento das 23h de um dia às 19h do seguinte
- **THEN** o primeiro dia conta 59 minutos e o segundo 60

### Requirement: Capacidade disponível desconta a ocupação
A capacidade disponível de um dia sem janela de horário MUST ser a declarada menos os minutos ocupados, nunca abaixo de zero; em dia com janela vale `janelas-horario`, e `minutosOcupados` é só o que a ocupação tirou além do limite das janelas. O `minutosOcupados` das respostas MUST ser o tempo de fato descontado: o ocupado na janela limitado à capacidade declarada, e 0 sem capacidade declarada. Geração do plano, ajuste do plano e calendário MUST usar o mesmo valor. Planos já gerados MUST NOT ser alterados pela leitura.

#### Scenario: Desconto parcial
- **GIVEN** 3h declaradas e 60 minutos ocupados
- **WHEN** o plano é gerado
- **THEN** os blocos somam no máximo 120 minutos

#### Scenario: Ocupação maior que a capacidade
- **GIVEN** 2h declaradas e 300 minutos ocupados
- **THEN** o dia não recebe blocos, a capacidade disponível é 0 e `minutosOcupados` é 120

#### Scenario: Sem desconto ativo ou conexão revogada
- **GIVEN** desconto desativado ou conexão `REVOGADA`
- **THEN** a capacidade disponível é igual à declarada

#### Scenario: Respostas informam o desconto
- **WHEN** o cliente chama `GET /capacidades/resolvida` ou o calendário
- **THEN** cada dia traz `minutosOcupados` (o tempo descontado) e a capacidade declarada continua inalterada

#### Scenario: Dia com janela de horário
- **GIVEN** 2h declaradas, janelas somando 5h e 60 minutos ocupados
- **THEN** a capacidade disponível é 120 e `minutosOcupados` é 0

### Requirement: Falha do Google não impede o plano
Gerar ou ajustar o plano MUST NOT chamar o Google. Se uma leitura falhar, a última ocupação guardada MUST continuar valendo; dia nunca lido MUST contar como livre.

#### Scenario: Google fora do ar
- **GIVEN** o Google respondendo 500
- **WHEN** o usuário gera o plano
- **THEN** o plano é gerado (201/200) com a última ocupação conhecida

#### Scenario: Resposta malformada
- **WHEN** a leitura recebe um corpo inválido
- **THEN** a ocupação guardada não muda

### Requirement: Privacidade e ciclo de vida
O sistema MUST guardar só minutos por dia, sem título, participantes ou descrição. Desconectar e excluir a conta MUST apagar janela e ocupação. O export LGPD MUST incluir a janela e a ocupação por dia.

#### Scenario: Leitura não persiste conteúdo
- **WHEN** a leitura roda sobre um evento com título e participantes
- **THEN** nada além dos minutos do dia é gravado ou logado

#### Scenario: Desconectar
- **WHEN** o usuário desconecta o Google ou exclui a conta
- **THEN** não resta linha de ocupação dele
