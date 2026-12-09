# ui-habito-drawer-estado Specification

## Purpose

Define como a página de edição de hábito exibe o status e a sequência do hábito, permite pausar e reativar sem fechar, e isola a exclusão numa zona de risco.

## Requirements

### Requirement: Badge de status no cabeçalho
A página do hábito (`/habitos/:id`) MUST exibir no cabeçalho um badge com o status do hábito ("Ativo" ou "Pausado"). Hábito excluído MUST exibir "Excluído" e o drawer de criação MUST NOT exibir badge.

#### Scenario: Hábito ativo
- **GIVEN** um hábito com status ATIVO
- **WHEN** o usuário abre a página do hábito
- **THEN** o cabeçalho mostra o badge "Ativo"

#### Scenario: Modo criar
- **WHEN** o usuário abre o drawer de novo hábito
- **THEN** não há badge, sequência nem Zona de risco

### Requirement: Bloco Estado com sequência
A página do hábito MUST exibir, no cabeçalho, a sequência atual e a melhor sequência do hábito.

#### Scenario: Sequência exibida
- **GIVEN** um hábito com sequência atual 5 e melhor 12
- **WHEN** a página abre
- **THEN** o cabeçalho mostra "Sequência 5 · Melhor 12"

### Requirement: Pausar e reativar pelo drawer
O cabeçalho da página MUST oferecer Pausar quando o status é ATIVO e Reativar quando é PAUSADO. A ação MUST ocorrer sem confirmação, atualizar o badge sem recarregar a página, mostrar um toast de sucesso e não alterar nem descartar valores digitados na seção em edição.

#### Scenario: Pausar hábito ativo
- **GIVEN** um hábito ATIVO aberto na página
- **WHEN** o usuário aciona Pausar
- **THEN** o badge passa a "Pausado", o botão vira Reativar e um toast confirma

#### Scenario: Pausar com alterações não salvas
- **GIVEN** o usuário alterou um campo de uma seção em edição e não salvou
- **WHEN** aciona Pausar
- **THEN** o valor digitado continua no campo

#### Scenario: Pausar hábito já pausado (409)
- **GIVEN** o hábito já foi pausado em outro lugar e a página ainda mostra Pausar
- **WHEN** o usuário aciona Pausar e o servidor responde 409
- **THEN** a mensagem do servidor aparece no alerta da página e o status exibido não muda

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
Excluir MUST aparecer apenas numa "Zona de risco" ao fim da página, em estilo de perigo, e MUST exigir confirmação. Hábito excluído MUST NOT mostrar Pausar, Reativar nem Excluir.

#### Scenario: Excluir com confirmação
- **WHEN** o usuário aciona Excluir na zona de risco e confirma
- **THEN** o hábito é excluído e o usuário volta para `/habitos`

#### Scenario: Excluir cancelado
- **WHEN** o usuário aciona Excluir e cancela o diálogo
- **THEN** nenhuma exclusão é feita e a página permanece

#### Scenario: Hábito excluído
- **GIVEN** um hábito excluído aberto na página
- **THEN** não há Pausar, Reativar nem Excluir; Restaurar fica no cabeçalho
