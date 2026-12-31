# ui-habito-card-acoes Specification

## Purpose
Define as ações visíveis, o menu "⋯" e o selo "Feito hoje" do card de hábito na lista `/habitos` web, mantendo o card em uma linha de ações em telas estreitas.

## Requirements

### Requirement: Card mostra só as ações de sessão e um menu "⋯"
O card de um hábito MUST exibir fora do menu apenas as ações de sessão do momento (Iniciar e ✓ Concluir, ou Finalizar e ⏸ Pausar sessão), ou Editar quando não há ação de sessão, e um botão "⋯" com nome acessível `Mais ações de <título>`. Editar/Ver, Pausar/Reativar, Excluir e Restaurar MUST ficar no menu. Excluir MUST aparecer em estilo de perigo. A 360 px de largura as ações MUST caber em uma linha, sem espremer o título.

#### Scenario: Hábito ativo agendado para hoje
- **WHEN** o card de "Ler" (ativo, tipo tempo, agendado para hoje, sem sessão) é exibido
- **THEN** mostra Iniciar, o botão "Concluir Ler" e "Mais ações de Ler"
- **AND** Editar, Pausar e Excluir não aparecem fora do menu

#### Scenario: Hábito do tipo métrica ou fora do dia
- **WHEN** o card é de um hábito ativo que não está em `/habitos/do-dia`
- **THEN** mostra Editar e "Mais ações de <título>", sem Iniciar, sem Concluir e sem contador

#### Scenario: Hábito de métrica ativo e agendado para hoje
- **WHEN** o card é de um hábito `METRICA` ativo e presente em `/habitos/do-dia`
- **THEN** mostra o contador de quantidade e "Mais ações de <título>", sem "Editar" fora do menu, sem Iniciar e sem Concluir
- **AND** o menu contém "Editar"

#### Scenario: Hábito de métrica fora do dia, ou ativo por tempo fora do dia
- **WHEN** o card é de um hábito ativo que não está em `/habitos/do-dia`
- **THEN** mostra Editar e "Mais ações de <título>", sem Iniciar, sem Concluir e sem contador

#### Scenario: Hábito pausado ou excluído
- **WHEN** o card é de um hábito pausado
- **THEN** mostra Reativar e o menu com Editar e Excluir
- **WHEN** o card é de um hábito excluído
- **THEN** mostra Restaurar e o menu com Ver

### Requirement: Menu "⋯" é acessível por teclado
O menu MUST abrir com Enter ou Espaço no botão, fechar com Esc devolvendo o foco ao botão, e fechar ao escolher um item.

#### Scenario: Esc fecha e devolve o foco
- **GIVEN** o menu de "Ler" aberto
- **WHEN** o usuário pressiona Esc
- **THEN** o menu fecha e o foco volta ao botão "Mais ações de Ler"

### Requirement: Pausar e Excluir pelo menu
Pausar, Reativar, Excluir e Restaurar no menu MUST disparar as mesmas ações do card atual (Excluir mantém a confirmação). Pausar MUST ficar desabilitado, com a dica "Indisponível com sessão ativa", quando a sessão ativa pertence ao hábito. Se a ação falhar, o erro MUST ser exibido e o card MUST permanecer como estava.

#### Scenario: Pausar pelo menu
- **WHEN** o usuário abre "Mais ações de Ler" e escolhe Pausar
- **THEN** o hábito é pausado pela mesma chamada usada antes e o card passa a Reativar

#### Scenario: Pausar com sessão ativa
- **GIVEN** a sessão ativa é do hábito "Ler"
- **WHEN** o usuário abre o menu
- **THEN** Pausar aparece desabilitado com a dica "Indisponível com sessão ativa"

#### Scenario: Falha ao pausar ou excluir
- **GIVEN** a API responde erro (409, 500 ou rede) ao pausar
- **WHEN** o usuário escolhe Pausar
- **THEN** uma mensagem de erro é exibida e o card continua ativo

### Requirement: Selo "Feito hoje"
Na lista `/habitos`, o card de um hábito cumprido hoje, segundo a lista do dia, MUST exibir o selo "✓ Feito hoje" (texto, não só cor) no início da linha de meta, com borda esquerda verde, e MUST ocultar Iniciar e Concluir, mantendo Editar e o menu. Hábito fora da lista do dia não exibe selo. Se a consulta da lista do dia falhar, os cards de hábitos por tempo MUST aparecer sem selo e com as ações normais.

#### Scenario: Hábito cumprido hoje
- **GIVEN** `/habitos/do-dia` marca "Ler" como cumprido
- **WHEN** a lista carrega
- **THEN** o card de "Ler" mostra "Feito hoje" e Editar, sem Iniciar nem Concluir

#### Scenario: Hábito não agendado para hoje
- **GIVEN** "Correr" não consta em `/habitos/do-dia`
- **WHEN** a lista carrega
- **THEN** o card de "Correr" não mostra selo

#### Scenario: Falha na lista do dia
- **GIVEN** `/habitos/do-dia` falha (500, timeout ou HTML do proxy)
- **WHEN** a lista carrega
- **THEN** os cards de hábitos por tempo aparecem sem selo e com as ações normais
- **AND** a lista mostra um único aviso "Não foi possível carregar o progresso de hoje dos hábitos." com "Tentar de novo"
- **AND** os cards `METRICA` ativos agendados para hoje mostram o contador bloqueado, sem valor 0

#### Scenario: Tentar de novo
- **GIVEN** o aviso de falha do `do-dia` visível
- **WHEN** o usuário aciona "Tentar de novo" e a consulta responde com sucesso
- **THEN** o aviso some e os contadores aparecem com o valor do servidor

### Requirement: Reordenar continua igual
A introdução do menu e do selo MUST NOT alterar o arrastar para reordenar.

#### Scenario: Arrastar com o novo card
- **WHEN** o usuário reordena dois cards pela alça
- **THEN** a nova ordem é enviada como antes

### Requirement: Contador e menu no card de métrica elegível
O card de um hábito `METRICA` ativo e presente em `/habitos/do-dia` MUST exibir fora do menu apenas o botão "⋯", com "Editar" dentro do menu, e MUST exibir o contador de quantidade em uma linha própria de largura total abaixo do cabeçalho. A 360 px de largura, a linha de ações MUST continuar em uma linha.

#### Scenario: Métrica elegível
- **WHEN** o card é de um hábito `METRICA` ativo e presente em `/habitos/do-dia`
- **THEN** o contador aparece abaixo do cabeçalho e "Editar" fica só no menu

### Requirement: Selo de métrica no card
O card de um hábito `METRICA` MUST NOT exibir "✓ Feito hoje" nem a borda esquerda verde. Quando houver lançamento hoje (valor > 0), MUST exibir no início da linha de meta o selo de estado da métrica: "Parcial", "Alvo batido" ou "Superou +N". Com valor 0, não exibe selo. A regra de sequência não muda.

#### Scenario: Lançamento parcial
- **GIVEN** um hábito `METRICA` com valor 12 e meta 20
- **THEN** o card mostra "Parcial" e não mostra "✓ Feito hoje"

### Requirement: Texto de hábito fora do dia
O card de um hábito ativo ausente de `/habitos/do-dia` MUST poder exibir "Não agendado para hoje" na linha de meta, sem selo e sem contador.

#### Scenario: Ativo fora do dia
- **GIVEN** "Correr" ativo e ausente de `/habitos/do-dia`
- **WHEN** a lista carrega
- **THEN** o card pode mostrar "Não agendado para hoje" e não mostra contador
