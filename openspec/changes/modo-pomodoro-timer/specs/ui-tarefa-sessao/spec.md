## MODIFIED Requirements

### Requirement: Barra global de sessão ativa
Enquanto existir execução `EM_ANDAMENTO` do usuário, o AppShell MUST exibir a barra de sessão com título, tempo restante ou excedido, Concluir e Abortar, em qualquer rota autenticada. A barra MUST ser reconstruída a partir do servidor ao carregar a app. Com pausa ativa, o tempo de foco MUST ficar congelado até a retomada.

#### Scenario: Iniciar na lista e navegar
- **GIVEN** o usuário iniciou uma sessão pela lista de tarefas
- **WHEN** navega para outra rota autenticada
- **THEN** a barra de sessão permanece visível com Concluir e Abortar

#### Scenario: Sem sessão em andamento
- **GIVEN** não há execução `EM_ANDAMENTO`
- **WHEN** o usuário navega pela app
- **THEN** a barra de sessão não é exibida

#### Scenario: Recarregar com sessão avulsa de hábito
- **GIVEN** o usuário iniciou um hábito fora do plano aprovado
- **WHEN** recarrega a página
- **THEN** a barra de sessão reaparece com o título do hábito, o tempo desde o `iniciadoEm` do servidor e as ações Concluir e Abortar

#### Scenario: Recarregar com sessão avulsa de tarefa
- **GIVEN** o usuário iniciou uma sessão de tarefa pela lista `/tarefas` (fora do plano aprovado)
- **WHEN** recarrega a página
- **THEN** a barra de sessão reaparece com o título da tarefa

#### Scenario: Sessão que atravessa a meia-noite
- **GIVEN** uma sessão iniciada às 23:50 BRT e ainda em andamento
- **WHEN** o usuário recarrega a página às 00:10 BRT
- **THEN** a barra de sessão continua visível com essa sessão

#### Scenario: Recarregar com pausa Pomodoro
- **GIVEN** a sessão ativa está pausada no servidor
- **WHEN** o usuário recarrega a página
- **THEN** a barra reaparece com o estado de pausa restaurado da API
