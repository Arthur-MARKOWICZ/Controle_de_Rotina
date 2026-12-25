# ui-modo-foco Specification

## Purpose

Permite acompanhar o bloco em execução numa visão sem distrações na web e ver o tempo do timer pelo título da aba.

## Requirements

### Requirement: Abrir e sair do modo foco
A barra de sessão ativa SHALL oferecer o modo foco, que cobre o app inteiro com o título do bloco e o tempo. Sair, pelo botão ou por Esc, MUST NOT concluir, abortar, pausar nem reiniciar a sessão.

#### Scenario: Entrar
- **WHEN** o usuário aciona o modo foco com uma sessão ativa
- **THEN** aparecem o título e o tempo restante ou excedido, e o resto do app fica inacessível por teclado, incluídos os atalhos globais

#### Scenario: Sair sem interromper
- **WHEN** o usuário sai do modo foco
- **THEN** a barra mostra a mesma sessão, com o timer contando do mesmo início, e o foco volta ao botão que abriu o modo

#### Scenario: Sessão encerrada em outro lugar
- **WHEN** a sessão deixa de estar ativa com o modo foco aberto
- **THEN** o modo foco fecha

#### Scenario: Servidor em outra execução
- **WHEN** o modo foco abre e o servidor responde com uma execução diferente da exibida
- **THEN** nenhuma subtarefa é listada e a sessão é relida

#### Scenario: Volta à aba
- **WHEN** a aba volta a ficar visível depois de a sessão ter sido pausada, retomada ou encerrada em outro lugar
- **THEN** a barra e o modo foco refletem o estado do servidor, e o modo foco fecha se não houver mais sessão

### Requirement: Concluir pelo modo foco
O modo foco SHALL oferecer Concluir, com o mesmo efeito do botão da barra. Ao acionar, o modo foco MUST fechar para que a confirmação, o XP ou o erro apareçam.

#### Scenario: Concluir
- **WHEN** o usuário aciona Concluir no modo foco
- **THEN** o modo fecha e a sessão é concluída uma única vez, com o retorno de XP de sempre

#### Scenario: Falha ao concluir
- **WHEN** o servidor recusa a conclusão
- **THEN** o erro é exibido e a sessão continua ativa na barra

### Requirement: Pausar e retomar pelo modo foco
O modo foco SHALL oferecer Pausar ou Retomar conforme o estado da sessão, com o Pomodoro ligado ou não, e MUST continuar aberto. Falha MUST aparecer dentro do modo foco sem mudar o estado exibido.

#### Scenario: Pausar e retomar
- **WHEN** o usuário aciona Pausar e depois Retomar
- **THEN** o tempo fica congelado e indicado como pausado, e volta a contar ao retomar

#### Scenario: Pausa recusada
- **WHEN** o servidor responde 409 ou 500 à pausa
- **THEN** a mensagem aparece no modo foco e o timer segue contando

#### Scenario: Pausa ou retomada feita em outro lugar
- **WHEN** pausar ou retomar falha porque o estado mudou no servidor
- **THEN** a sessão é relida, o botão e o tempo passam a refletir o servidor e a mensagem continua visível

#### Scenario: Falha depois de sair
- **WHEN** o usuário sai do modo foco antes de a resposta chegar e a ação (pausar, retomar ou marcar) falha
- **THEN** o erro aparece como aviso na tela

### Requirement: Pausa fora do ciclo não altera o Pomodoro
Retomar uma pausa iniciada antes de o ciclo de foco terminar MUST NOT contar um ciclo. Com o Pomodoro desligado, uma pausa ativa MUST ser apresentada como "Pausado", com "Retomar", sem a palavra "Pomodoro".

#### Scenario: Pausa no meio do ciclo
- **WHEN** o usuário pausa com 10 de 25 minutos de foco e retoma
- **THEN** o ciclo segue com 15 minutos restantes e a contagem de ciclos não muda

#### Scenario: Pausa com Pomodoro desligado
- **WHEN** o usuário pausa pelo modo foco e sai dele
- **THEN** a barra mostra "Pausado" e oferece "Retomar"

### Requirement: Subtarefas irmãs no modo foco
Quando a tarefa em execução é uma subtarefa, o modo foco SHALL mostrar o título da tarefa mãe e suas outras subtarefas não canceladas, permitindo marcar as pendentes como feitas sem concluir a sessão nem criar execução ou XP para elas.

#### Scenario: Marcar irmã
- **WHEN** o usuário marca uma subtarefa irmã
- **THEN** ela passa a feita e o timer continua

#### Scenario: Sem lista
- **WHEN** a sessão é de um hábito, de uma tarefa sem mãe ou de uma subtarefa sem irmãs
- **THEN** nenhuma seção de subtarefas aparece

#### Scenario: Irmã bloqueada ou já feita
- **WHEN** uma irmã está bloqueada por espera ou finalizada
- **THEN** ela aparece sem permitir marcação

#### Scenario: Falha ao carregar ou marcar
- **WHEN** a consulta ou a marcação falha
- **THEN** o erro aparece no modo foco, a subtarefa continua pendente, e tempo, Concluir e Pausar seguem funcionando

### Requirement: Tempo no título da aba
Com sessão ativa, o título da aba SHALL mostrar o tempo e o título do bloco, com o modo foco aberto ou não, inclusive após trocar de página. Sem sessão, MUST voltar ao título da página atual.

#### Scenario: Contando
- **WHEN** restam 12 minutos do bloco "Estudar"
- **THEN** o título é "12min · Estudar", atualizado a cada minuto

#### Scenario: Excedido ou pausado
- **WHEN** o tempo passou 5 minutos do previsto, ou a sessão está pausada
- **THEN** o título começa com "+5 min" ou "Pausado"

#### Scenario: Fim da sessão
- **WHEN** a sessão é concluída ou abortada
- **THEN** o título volta a ser o da página atual

### Requirement: Movimento reduzido
Com `prefers-reduced-motion: reduce`, o modo foco MUST abrir, fechar e atualizar o tempo sem animação ou transição.

#### Scenario: Preferência ligada
- **WHEN** o sistema pede movimento reduzido e o usuário abre o modo foco
- **THEN** a visão aparece de imediato, sem movimento
