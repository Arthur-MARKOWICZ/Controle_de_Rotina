# Spec Delta

## MODIFIED Requirements

### Requirement: Card de hábito reflete a sessão do servidor
Na lista `/habitos`, o card de um hábito elegível hoje MUST exibir Finalizar e o botão ⏸ "Pausar sessão de <título>" (só ícone) sempre que a sessão ativa do usuário, obtida do servidor, pertencer a esse hábito; caso contrário MUST exibir Iniciar e o botão ✓ "Concluir <título>" (só ícone). O estado MUST ser o mesmo antes e depois de recarregar a página.

#### Scenario: Recarregar com hábito em andamento
- **GIVEN** o usuário iniciou o hábito "Ler" em `/habitos`
- **WHEN** recarrega a página (F5)
- **THEN** o card de "Ler" mostra Finalizar e "Pausar sessão de Ler", sem o botão Iniciar
- **AND** a barra global de sessão mostra "Ler" com o tempo contado desde o `iniciadoEm` do servidor

#### Scenario: Outro hábito em andamento
- **GIVEN** a sessão ativa do servidor é do hábito "Meditar"
- **WHEN** o usuário vê o card de "Ler"
- **THEN** o card de "Ler" mostra Iniciar e "Concluir Ler"

#### Scenario: Sessão encerrada em outro dispositivo
- **GIVEN** o card de "Ler" mostrava Finalizar e a sessão foi concluída no app Android
- **WHEN** o usuário recarrega `/habitos`
- **THEN** o card de "Ler" mostra Iniciar e "Concluir Ler" e a barra global não aparece

#### Scenario: Falha ao consultar a sessão ativa
- **GIVEN** a consulta da sessão ativa falha (erro 500, timeout ou resposta HTML do proxy)
- **WHEN** a página carrega
- **THEN** os cards ficam no estado Iniciar/"Concluir" e nenhuma ação é disparada automaticamente
