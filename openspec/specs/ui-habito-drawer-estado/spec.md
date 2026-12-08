# ui-habito-drawer-estado Specification

## Purpose

Define como o drawer de edição de hábito exibe o status e a sequência do hábito, permite pausar e reativar sem fechar, e isola a exclusão numa zona de risco.

## Requirements

### Requirement: Badge de status no cabeçalho
Em modo editar, o drawer MUST exibir no cabeçalho um badge com o status do hábito ("Ativo" ou "Pausado"). Hábito excluído MUST exibir "Excluído" e modo criar MUST NOT exibir badge.

#### Scenario: Hábito ativo
- **GIVEN** um hábito com status ATIVO
- **WHEN** o usuário abre o drawer de edição
- **THEN** o cabeçalho mostra o badge "Ativo"

#### Scenario: Modo criar
- **WHEN** o usuário abre o drawer de novo hábito
- **THEN** não há badge, bloco Estado nem Zona de risco

### Requirement: Bloco Estado com sequência
Ao fim do formulário, antes do histórico, o drawer MUST exibir o bloco "Estado" com a sequência atual e a melhor sequência do hábito.

#### Scenario: Sequência exibida
- **GIVEN** um hábito com sequência atual 5 e melhor 12
- **WHEN** o drawer abre
- **THEN** o bloco Estado mostra 5 e 12 e a linha antiga "Sequência atual" no meio do formulário não existe mais

### Requirement: Pausar e reativar pelo drawer
O bloco Estado MUST oferecer Pausar quando o status é ATIVO e Reativar quando é PAUSADO. A ação MUST ocorrer sem confirmação, atualizar badge e lista sem fechar o drawer, mostrar um toast de sucesso e não alterar nem descartar valores digitados no formulário.

#### Scenario: Pausar hábito ativo
- **GIVEN** um hábito ATIVO aberto no drawer
- **WHEN** o usuário aciona Pausar
- **THEN** o badge passa a "Pausado", o botão vira Reativar, a lista reflete o novo status e um toast confirma

#### Scenario: Pausar com alterações não salvas
- **GIVEN** o usuário alterou o título e não salvou
- **WHEN** aciona Pausar
- **THEN** o título digitado continua no campo e o aviso "Alterações não salvas" permanece

#### Scenario: Pausar hábito já pausado (409)
- **GIVEN** o hábito já foi pausado em outro lugar e o drawer ainda mostra Pausar
- **WHEN** o usuário aciona Pausar e o servidor responde 409
- **THEN** a mensagem do servidor aparece no alerta do drawer e o status exibido não muda

#### Scenario: Falha de rede ao pausar
- **WHEN** a chamada falha por rede ou timeout
- **THEN** o alerta mostra "Não foi possível pausar o hábito." e o status permanece inalterado

### Requirement: Pausar bloqueado com sessão ativa
Quando a sessão ativa do usuário pertence ao hábito aberto, o botão Pausar MUST ficar desabilitado e exibir a dica "Finalize a sessão para pausar".

#### Scenario: Sessão em andamento do mesmo hábito
- **GIVEN** a sessão ativa é do hábito aberto
- **THEN** Pausar está desabilitado com a dica e nenhuma chamada de pausar é feita

#### Scenario: Sessão de outro hábito
- **GIVEN** a sessão ativa é de outro hábito
- **THEN** Pausar está habilitado

### Requirement: Excluir na zona de risco
Excluir MUST aparecer apenas numa "Zona de risco" ao fim do formulário, separada do bloco Estado, em estilo de perigo, e MUST continuar exigindo a confirmação atual. Hábito excluído MUST NOT mostrar Pausar, Reativar nem Excluir.

#### Scenario: Excluir com confirmação
- **WHEN** o usuário aciona Excluir na zona de risco e confirma
- **THEN** o hábito é excluído e o drawer fecha

#### Scenario: Excluir cancelado
- **WHEN** o usuário aciona Excluir e cancela o diálogo
- **THEN** nenhuma exclusão é feita

#### Scenario: Hábito excluído
- **GIVEN** um hábito excluído aberto no drawer
- **THEN** não há Pausar, Reativar nem Excluir; Restaurar permanece no rodapé
