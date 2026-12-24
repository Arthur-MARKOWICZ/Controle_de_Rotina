# ui-pomodoro Specification

## Purpose

Oferece na barra de sessão da web ciclos configuráveis de foco e pausa, desligados por padrão, sem alterar o card de hábito nem clientes mobile/MCP.

## ADDED Requirements

### Requirement: Pomodoro desligado por padrão
O modo Pomodoro MUST iniciar desligado. Ligar/desligar e as durações MUST ser persistidos no `localStorage` do navegador. Sem preferência gravada, MUST valer 25 min de foco, 5 min de pausa curta, 15 min de pausa longa a cada 4 ciclos.

#### Scenario: Primeira visita
- **GIVEN** o navegador não tem preferência de Pomodoro
- **WHEN** a barra de sessão aparece
- **THEN** o Pomodoro está desligado
- **AND** o timer segue o comportamento atual, sem sugerir pausa

#### Scenario: Preferência restaurada
- **GIVEN** o usuário ligou o Pomodoro e alterou as durações
- **WHEN** recarrega a página
- **THEN** o modo e as durações voltam como foram salvos

#### Scenario: Limites recusados
- **WHEN** o usuário informa foco fora de 5–90, pausa curta fora de 1–30, pausa longa fora de 5–60 ou ciclos fora de 2–8
- **THEN** a UI rejeita o valor e mantém a configuração anterior

### Requirement: Controles na barra de sessão
A barra de sessão ativa MUST oferecer ligar/desligar e configuração rápida do Pomodoro, com rótulos explícitos de Pomodoro, para blocos do plano, tarefas avulsas e hábitos. O card de hábito MUST permanecer inalterado.

#### Scenario: Ligar na barra
- **GIVEN** uma sessão em andamento e Pomodoro desligado
- **WHEN** o usuário liga o Pomodoro na barra
- **THEN** a barra passa a mostrar o ciclo de foco com rótulo de Pomodoro

#### Scenario: Sessão de hábito
- **GIVEN** a sessão ativa é de um hábito
- **WHEN** o Pomodoro está ligado
- **THEN** os controles aparecem na barra global
- **AND** o card do hábito continua com as ações já existentes

### Requirement: Ciclo de foco oferece pausa explícita
Quando o ciclo de foco termina, a UI MUST oferecer **Iniciar pausa** e **Pular pausa**. A pausa MUST NÃO começar sozinha. Um sinal visual discreto MUST indicar o fim do foco. Um som opcional MUST poder ser gerado sem dependência externa.

#### Scenario: Fim do ciclo de foco
- **GIVEN** Pomodoro ligado e o tempo de foco do ciclo esgotou
- **WHEN** o usuário ainda não escolheu
- **THEN** a barra mostra Iniciar pausa e Pular pausa
- **AND** o servidor ainda não está em pausa

#### Scenario: Iniciar pausa
- **WHEN** o usuário escolhe Iniciar pausa
- **THEN** a UI chama a pausa no servidor e mostra o tempo da pausa
- **AND** oferece Retomar foco e Encerrar pausa

#### Scenario: Pular pausa
- **WHEN** o usuário escolhe Pular pausa
- **THEN** nenhum intervalo de pausa é aberto no servidor
- **AND** um novo ciclo de foco começa

#### Scenario: Pausa longa
- **GIVEN** o usuário completou o número configurado de ciclos de foco
- **WHEN** inicia a pausa seguinte
- **THEN** a duração oferecida é a da pausa longa

### Requirement: Pausa congela o tempo de foco e restaura pelo servidor
Durante a pausa, o tempo de foco da barra MUST ficar congelado. Recarregar a página ou abrir outra aba MUST restaurar pausa ativa e acumulado a partir de `GET /execucoes/ativa`. Retomar ou encerrar a pausa MUST chamar a retomada no servidor.

#### Scenario: Recarregar em pausa
- **GIVEN** a sessão está pausada no servidor
- **WHEN** o usuário recarrega a página
- **THEN** a barra reaparece em pausa Pomodoro com Retomar foco

#### Scenario: Retomar foco
- **WHEN** o usuário escolhe Retomar foco ou Encerrar pausa
- **THEN** a UI chama a retomada e o ciclo de foco seguinte começa

#### Scenario: Falha ao pausar
- **GIVEN** o servidor recusa a pausa
- **WHEN** o usuário tenta Iniciar pausa
- **THEN** a UI mostra o erro e a sessão permanece em foco
