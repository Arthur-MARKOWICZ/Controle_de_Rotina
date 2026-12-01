# ui-conclusao-animacao Specification

## Purpose

Define o feedback visual ao concluir uma tarefa, concluir um hábito por tempo ou registrar progresso em um hábito por quantidade, na web e no Android: animação, estado parcial, saída do item da lista, movimento reduzido e tema escuro.

## Requirements

### Requirement: Animação ao concluir tarefa ou hábito por tempo
Depois que a API confirmar a conclusão de uma tarefa ou de um hábito por tempo (`TEMPO`), o item MUST exibir a animação de conclusão: faixa de sucesso que varre o card, check que se desenha, "pop" com anel, e o ganho de XP subindo e desaparecendo. O toast de XP existente MUST continuar sendo exibido.

#### Scenario: Concluir tarefa com ganho de XP
- **GIVEN** uma tarefa pendente na lista
- **WHEN** o usuário conclui e a API responde 2xx com `ganhoNesteRequest` 25
- **THEN** o card exibe a animação de conclusão com "+25 XP"
- **AND** o toast "+25 XP" aparece como antes

#### Scenario: Concluir sem ganho de XP
- **GIVEN** uma conclusão cuja resposta não traz `xp` ou traz `ganhoNesteRequest` 0
- **WHEN** a API responde 2xx
- **THEN** o card exibe a varredura e o check, sem o "+N XP" flutuante

#### Scenario: Hábito por tempo com a meta batida
- **GIVEN** um hábito `TEMPO` de 30 min
- **WHEN** o usuário conclui direto com 30 minutos e a API responde 2xx
- **THEN** o card exibe a animação completa em verde com o selo "Meta batida"

### Requirement: Hábito por tempo parcial no momento de concluir
Ao concluir direto um hábito `TEMPO` com minutos informados abaixo da duração, a animação MUST usar a cor de parcial, sem o anel de sucesso, e o card MUST mostrar o selo "Parcial X/Y min" (X informados, Y duração). O estado parcial MUST NOT ser comunicado só por cor. O XP e a sequência MUST continuar sendo os definidos em `habito-historico`: esta capability só exibe o resultado, sem recalculá-lo.

#### Scenario: Minutos abaixo da meta
- **GIVEN** um hábito `TEMPO` de 30 min
- **WHEN** o usuário conclui direto com 25 minutos e a API responde 2xx
- **THEN** o card exibe a animação em cor de parcial e o selo "Parcial 25/30 min"

#### Scenario: Minutos acima da meta
- **GIVEN** um hábito `TEMPO` de 30 min
- **WHEN** o usuário conclui direto com 60 minutos
- **THEN** o card exibe a animação verde com o selo "Meta batida", e não "Parcial"

#### Scenario: Android sem diálogo de minutos
- **GIVEN** o app Android, cujo concluir direto de hábito não pergunta minutos
- **WHEN** o usuário conclui um hábito `TEMPO` e a API responde 2xx
- **THEN** o card exibe a animação verde com o selo "Meta batida", sem estado parcial

#### Scenario: Sequência continua com tempo parcial
- **GIVEN** um hábito `TEMPO` de 30 min com sequência 3
- **WHEN** o usuário conclui direto com 5 minutos
- **THEN** a animação é de parcial e a sequência exibida depois do refetch é 4, conforme `habito-historico`

#### Scenario: XP exibido segue o servidor
- **GIVEN** um hábito `TEMPO` de 30 min
- **WHEN** o usuário conclui direto com 25 minutos e a API responde `ganhoNesteRequest` 10
- **THEN** o chip e o toast mostram "+10 XP", o valor devolvido pela API, sem cálculo no cliente

#### Scenario: Finalizar pelo timer na web
- **GIVEN** um hábito `TEMPO` com sessão ativa na web
- **WHEN** o usuário finaliza a sessão e a API responde 2xx
- **THEN** o bloco ativo exibe a animação verde padrão, sem selo de parcial

#### Scenario: Finalizar pela barra de sessão no Android
- **GIVEN** uma sessão ativa na barra do app Android
- **WHEN** o usuário finaliza a sessão e a API responde 2xx
- **THEN** a barra encerra a sessão sem animação de conclusão, e o toast de XP aparece como antes

### Requirement: Registro de progresso em hábito por quantidade
Em um hábito por quantidade (`METRICA`), cada lançamento confirmado pela API MUST exibir um chip com a variação do XP do dia (novo `xpDoDia` menos o anterior) quando positiva, sem varredura e sem o card sair da lista. Desfazer (variação negativa ou zero) MUST NOT exibir o chip. O toast "+N XP" MUST NOT ser exibido a cada lançamento; o toast de subida de nível MUST continuar. Os rótulos e cores de "Parcial", "Meta batida" e "Superou +N" MUST ser os definidos em `ui-habito-metrica`.

#### Scenario: Lançamento que sobe o XP
- **GIVEN** um hábito `METRICA` com meta 20, valor 10 e `xpDoDia` 5
- **WHEN** o usuário toca +5 e a API confirma `xpDoDia` 8
- **THEN** o chip "+3 XP" sobe e some e o card permanece na lista com 15/20

#### Scenario: Lançamento sem mudança de XP
- **GIVEN** um hábito com meta 20, valor 20 e `xpDoDia` 10
- **WHEN** o usuário toca +1 e a API confirma `xpDoDia` 10
- **THEN** nenhum chip aparece e o card mostra 21/20 "Superou +1"

#### Scenario: Desfazer
- **GIVEN** um hábito com valor 12 e `xpDoDia` 6
- **WHEN** o usuário toca −1 e a API confirma `xpDoDia` 5
- **THEN** o contador mostra 11 sem chip, sem celebração e sem toast de XP

#### Scenario: Subida de nível por um lançamento
- **GIVEN** um lançamento cuja resposta faz o nível do usuário subir
- **WHEN** a API confirma
- **THEN** o toast "Nível N!" é exibido, além do chip

### Requirement: Celebração ao cruzar a meta
Em hábito `METRICA`, quando um lançamento confirmado levar o estado de `PARCIAL` ou `VAZIO` para `COMPLETO`, o card MUST exibir a celebração (varredura, check, pop e anel) sem sair da lista. Lançamentos que mantêm o estado `COMPLETO` ou que voltam a um estado menor MUST NOT celebrar. O estado do card MUST vir do campo `estado` da API, e não de `cumprido`.

#### Scenario: Cruzar a meta
- **GIVEN** um hábito com meta 20 e valor 18 (`PARCIAL`)
- **WHEN** o usuário toca +5 e a API confirma valor 23 e `COMPLETO`
- **THEN** o card exibe a celebração e o selo "Meta batida" ou "Superou +3", e permanece na lista

#### Scenario: Continuar acima da meta
- **GIVEN** um hábito com valor 23 e meta 20 (`COMPLETO`)
- **WHEN** o usuário toca +1
- **THEN** o contador mostra 24/20 sem nova celebração

#### Scenario: Voltar abaixo e cruzar de novo
- **GIVEN** um hábito `COMPLETO` com valor 20
- **WHEN** o usuário desfaz até 19 (`PARCIAL`) e toca +1 de novo
- **THEN** o desfazer não celebra e o segundo cruzamento celebra uma vez

#### Scenario: Parcial não é concluído
- **GIVEN** um hábito com meta 20 e a API devolvendo `cumprido` verdadeiro com valor 1
- **WHEN** o card é exibido
- **THEN** o card mostra "Parcial" e não usa o estilo de concluído (check marcado e título riscado)

### Requirement: O item só celebra e só sai depois do sucesso
Em tarefa e em hábito `TEMPO`, a animação de conclusão MUST começar somente após a resposta de sucesso da API, e o card MUST sair da lista somente depois que a animação terminar. Em erro, o card MUST permanecer como estava, sem animação, e a mensagem de erro MUST ser exibida. Em hábito `METRICA`, o contador pode ser atualizado antes da resposta e MUST reverter em falha (conforme `ui-habito-metrica`), mas o chip, a celebração e o háptico MUST ocorrer somente após a confirmação da API.

#### Scenario: Erro da API
- **GIVEN** a API responde 409 ou 500 ao concluir uma tarefa
- **WHEN** o usuário clica em Concluir
- **THEN** nenhuma animação roda e o card continua na lista pendente
- **AND** o toast de erro é exibido

#### Scenario: Resposta HTML do proxy
- **GIVEN** a resposta é o HTML do proxy em vez de JSON
- **WHEN** o usuário conclui
- **THEN** o card não anima nem sai da lista e a mensagem de erro é exibida

#### Scenario: Clique duplo
- **GIVEN** a animação de um card de tarefa está rodando
- **WHEN** o usuário clica em Concluir de novo no mesmo card
- **THEN** nenhuma segunda conclusão é enviada e a animação não reinicia

#### Scenario: Lista vazia depois de concluir o último
- **GIVEN** o último item pendente da lista
- **WHEN** a conclusão termina e a animação acaba
- **THEN** a lista mostra o estado vazio normal, sem salto de layout

#### Scenario: Falha no lançamento de quantidade
- **GIVEN** um hábito `METRICA` com valor 12 e contador atualizado para 17 de forma otimista
- **WHEN** a API responde 500, timeout ou HTML do proxy
- **THEN** o contador volta a 12, nenhum chip, celebração nem háptico ocorre e o erro é exibido

### Requirement: Movimento reduzido
Com `prefers-reduced-motion: reduce` na web, ou com a escala de animação do sistema em zero no Android, o sistema MUST NOT mover nem escalar elementos na conclusão, no chip de XP e na celebração. O estado final (check marcado, selo de parcial quando houver, item fora da pendência) MUST aparecer de uma vez, e os toasts MUST continuar sendo exibidos.

#### Scenario: Web com movimento reduzido
- **GIVEN** `prefers-reduced-motion: reduce` ativo
- **WHEN** o usuário conclui uma tarefa
- **THEN** o card mostra o check marcado sem varredura, pop nem "+N XP" flutuante
- **AND** o toast "+N XP" aparece com `role="status"`

#### Scenario: Android com animações desligadas
- **GIVEN** a escala de duração de animação do sistema em 0
- **WHEN** o usuário conclui um hábito
- **THEN** o card vai direto ao estado final, sem varredura nem saída animada

#### Scenario: Parcial com movimento reduzido
- **GIVEN** movimento reduzido ativo e um hábito `TEMPO` de 30 min
- **WHEN** o usuário conclui direto com 25 minutos
- **THEN** o selo "Parcial 25/30 min" aparece imediatamente

#### Scenario: Cruzar a meta com movimento reduzido
- **GIVEN** movimento reduzido ativo e um hábito `METRICA` com valor 18 e meta 20
- **WHEN** o usuário toca +5 e a API confirma `COMPLETO`
- **THEN** o selo "Meta batida" ou "Superou" aparece de uma vez, sem chip flutuante

### Requirement: Tema escuro
As cores da animação, do chip e do selo de parcial MUST vir dos tokens de tema e MUST manter contraste legível de texto no tema claro e no escuro, também no Android.

#### Scenario: Tema escuro
- **GIVEN** o tema escuro ativo
- **WHEN** o usuário conclui um hábito `TEMPO` abaixo da meta
- **THEN** o selo "Parcial" e a faixa de parcial usam as cores do tema escuro com contraste de texto de pelo menos 4,5:1

#### Scenario: Troca de tema durante a animação
- **GIVEN** a animação em andamento
- **WHEN** o tema muda
- **THEN** o card termina a animação sem cor fixa do tema anterior

### Requirement: Feedback tátil no Android
Ao concluir uma tarefa ou um hábito `TEMPO` com sucesso no Android, ou ao cruzar a meta de um hábito `METRICA`, o app MUST disparar um toque háptico curto, uma única vez por evento confirmado. O toque MUST NOT disparar em erro, em conclusão repetida, nem em lançamentos de quantidade que não cruzam a meta.

#### Scenario: Concluir com sucesso
- **GIVEN** um hábito `TEMPO` pendente no Android
- **WHEN** a API confirma a conclusão
- **THEN** o app dispara um toque háptico curto uma única vez

#### Scenario: Cruzar a meta de quantidade
- **GIVEN** um hábito `METRICA` com valor 18 e meta 20
- **WHEN** o usuário toca +5 e a API confirma `COMPLETO`
- **THEN** o app dispara um toque háptico curto uma única vez

#### Scenario: Lançamento comum de quantidade
- **GIVEN** um hábito `METRICA` com valor 5 e meta 20
- **WHEN** o usuário toca +1 e a API confirma `PARCIAL`
- **THEN** nenhum toque háptico é disparado

#### Scenario: Concluir com erro
- **GIVEN** a API responde erro ao concluir
- **WHEN** o app exibe a falha
- **THEN** nenhum toque háptico é disparado

#### Scenario: Conclusão já registrada
- **GIVEN** a API responde 409 por conclusão já registrada
- **WHEN** o usuário toca em Concluir
- **THEN** nenhum toque háptico é disparado e o card não anima
