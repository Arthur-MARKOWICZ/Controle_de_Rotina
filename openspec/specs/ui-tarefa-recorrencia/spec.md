# ui-tarefa-recorrencia Specification

## Purpose
Configurar, indicar e cancelar tarefas recorrentes na web.

## Requirements

### Requirement: Configurar a repetição
A ficha de tarefa raiz SHALL oferecer em "Edições avançadas" o campo "Repetir" (não repete, diariamente, semanalmente, mensalmente) e, quando há repetição, a caixa "Copiar subtarefas nas próximas", marcada por padrão. Subtarefas MUST NOT mostrar os controles. Sem prazo, a ficha SHALL impedir o envio e explicar que a repetição exige prazo. Em edição, o prazo não alterado MUST NOT ser validado nem reenviado.

#### Scenario: Configurar semanal
- **WHEN** o usuário escolhe "semanalmente" com prazo definido e salva
- **THEN** a requisição leva a regra e a escolha sobre subtarefas

#### Scenario: Recorrente vencida
- **WHEN** o usuário salva, encerra ou pula uma tarefa vencida sem mexer no prazo
- **THEN** a requisição é enviada sem o prazo

#### Scenario: Sem prazo
- **WHEN** o usuário escolhe repetir sem definir prazo e salva
- **THEN** aparece a mensagem de erro e nada é enviado

#### Scenario: Erro do servidor
- **WHEN** o servidor recusa a regra
- **THEN** a mensagem é exibida e os valores preenchidos permanecem

### Requirement: Indicar tarefa recorrente
O card da tarefa SHALL indicar a frequência quando a tarefa é recorrente e está ativa (não finalizada, cancelada nem excluída).

#### Scenario: Card recorrente
- **WHEN** a lista mostra uma tarefa mensal
- **THEN** o card informa que ela repete mensalmente

### Requirement: Perguntar ao cancelar
Ao cancelar uma tarefa recorrente, na ficha ou na revisão semanal, a web SHALL perguntar entre "Encerrar repetição", "Pular para a próxima" e voltar, avisando quando as subtarefas também serão canceladas.

#### Scenario: Pular
- **WHEN** o usuário escolhe "Pular para a próxima"
- **THEN** a requisição cancela e pede a próxima ocorrência

#### Scenario: Encerrar
- **WHEN** o usuário escolhe "Encerrar repetição"
- **THEN** a requisição apenas cancela

#### Scenario: Voltar
- **WHEN** o usuário fecha a pergunta
- **THEN** nada é enviado e a tarefa não muda
