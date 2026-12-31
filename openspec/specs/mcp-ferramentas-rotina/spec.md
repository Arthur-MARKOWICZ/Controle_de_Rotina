# mcp-ferramentas-rotina Specification

## Purpose
Permitir que um agente MCP consulte e mantenha hábitos, itens para decidir, projetos, objetivos e tags da conta autorizada, sem apagar nada.

## Requirements

### Requirement: Ferramentas de hábitos
O MCP SHALL expor ferramentas para listar, consultar, criar, editar, pausar, reativar e concluir hábitos, listar os hábitos de um dia, lançar ou definir o valor de métrica e consultar o histórico de um hábito.

#### Scenario: Marcar hábito
- **WHEN** o agente chama `concluir_habito` com o id de um hábito ainda não concluído no dia
- **THEN** o hábito é concluído e a resposta traz a execução e o XP

#### Scenario: Descobrir o id
- **WHEN** o agente chama `list_habitos_do_dia` sem data
- **THEN** recebe os hábitos de hoje (fuso de São Paulo) com id e situação

#### Scenario: Repetição de lançamento
- **WHEN** o agente lê a descrição de `lancar_metrica_habito`
- **THEN** ela avisa que repetir a chamada soma de novo e indica `definir_valor_metrica_habito` para retentar

### Requirement: Ferramentas de decidir
O MCP SHALL expor ferramentas para listar, consultar, criar, editar e promover a tarefa itens de decidir.

#### Scenario: Adicionar item
- **WHEN** o agente chama `create_decidir` só com `titulo`
- **THEN** o item é criado e devolvido com id

#### Scenario: Promover
- **WHEN** o agente chama `promover_decidir` para um item não promovido
- **THEN** uma tarefa é criada a partir dele

#### Scenario: Promover duas vezes
- **WHEN** o item já foi promovido
- **THEN** a ferramenta devolve erro com o status e o `title` da API, sem criar outra tarefa

### Requirement: Ferramentas de projetos, objetivos e tags
O MCP SHALL expor ferramentas para listar, consultar, criar, editar, arquivar e reativar projetos; listar, consultar, criar, editar, concluir, arquivar e reabrir objetivos; e listar, criar e editar tags. `update_projeto` MUST NOT aceitar campos da integração GitHub.

#### Scenario: Vincular tarefa a projeto
- **WHEN** o agente chama `list_projetos` e usa o id em `create_tarefa`
- **THEN** a tarefa é criada no projeto

#### Scenario: Concluir objetivo concluído
- **WHEN** o agente chama `concluir_objetivo` para um objetivo `CONCLUIDO`
- **THEN** recebe o erro `409` da API e o objetivo não muda

#### Scenario: Lista vazia
- **WHEN** a conta não tem tags e o agente chama `list_tags`
- **THEN** recebe uma lista vazia, sem erro

### Requirement: Ferramentas não destrutivas e com erro identificável
Nenhuma ferramenta nova SHALL excluir ou restaurar registros. Entrada inválida MUST ser recusada antes de chamar a API; erro da API MUST chegar ao agente com status e corpo, sem tokens.

#### Scenario: Sem exclusão
- **WHEN** o agente lista as ferramentas
- **THEN** não há ferramenta de exclusão ou restauração

#### Scenario: Id inválido
- **WHEN** o agente passa um id que não é UUID
- **THEN** a chamada é recusada sem requisição à API

#### Scenario: Registro de outro usuário
- **WHEN** o agente usa o id de um registro de outra conta
- **THEN** recebe `404` e nada é alterado

#### Scenario: Sessão expirada
- **WHEN** não há sessão válida nem refresh
- **THEN** recebe `AUTH_REQUIRED` com a instrução de login

### Requirement: Metas nas descrições, nomes estáveis
Os títulos e as descrições das ferramentas do MCP MUST chamar o módulo de "meta". Os nomes das ferramentas (`list_objetivos`, `create_objetivo` e as demais) e dos campos (`objetivoIds`) MUST NOT mudar, para não quebrar agentes já configurados.

#### Scenario: Descrição usa meta
- **WHEN** o agente lista as ferramentas
- **THEN** `create_objetivo` tem a descrição "Cria uma meta."

#### Scenario: Nome antigo continua funcionando
- **GIVEN** um agente configurado antes da mudança
- **WHEN** chama `list_objetivos`
- **THEN** recebe as metas da conta, no mesmo formato de antes

### Requirement: Vincular tarefa a metas
`create_tarefa` e `update_tarefa` SHALL aceitar `objetivoIds`. Na edição, omitir o campo MUST manter os vínculos, uma lista MUST substituir o conjunto, e lista vazia ou `null` MUST remover todos. As descrições MUST explicar essas regras.

#### Scenario: Criar já vinculada
- **GIVEN** uma meta ativa
- **WHEN** o agente chama `create_tarefa` com o id dela em `objetivoIds`
- **THEN** a tarefa é criada e devolvida com a meta em `objetivos`

#### Scenario: Editar sem enviar o campo
- **GIVEN** uma tarefa vinculada a uma meta
- **WHEN** o agente chama `update_tarefa` só com `titulo`
- **THEN** o título muda e o vínculo permanece

#### Scenario: Remover vínculos
- **WHEN** o agente chama `update_tarefa` com `objetivoIds` vazio
- **THEN** a tarefa fica sem metas

#### Scenario: Meta encerrada
- **WHEN** o agente cria uma tarefa vinculada a uma meta concluída
- **THEN** recebe o erro 409 com `title` "Meta não está ativa" e nenhuma tarefa é criada

#### Scenario: Subtarefa
- **WHEN** o agente chama `update_tarefa` com `objetivoIds` numa subtarefa
- **THEN** recebe o erro 400 "Subtarefa não pode ser vinculada a uma meta" e nada muda

### Requirement: Ler itens e evolução da meta
O MCP SHALL expor `list_itens_objetivo`, com tarefas, hábitos e projetos vinculados, e `evolucao_objetivo`, com a evolução em minutos e, se houver, na unidade do alvo.

#### Scenario: Itens
- **WHEN** o agente chama `list_itens_objetivo` com o id de uma meta
- **THEN** recebe os três grupos, com a origem de cada item

#### Scenario: Evolução com alvo
- **GIVEN** uma meta de 12 livros com avanços
- **WHEN** o agente chama `evolucao_objetivo`
- **THEN** recebe os pontos em livros, com o acumulado

#### Scenario: Meta sem itens
- **WHEN** o agente lista os itens de uma meta sem vínculos
- **THEN** recebe os três grupos vazios, sem erro

#### Scenario: Meta de outro usuário
- **WHEN** o agente usa o id de uma meta de outra conta
- **THEN** recebe `404` com `title` "Meta não encontrada"

### Requirement: Início, alvo e filtros nas ferramentas de metas
`create_objetivo` e `update_objetivo` SHALL aceitar `inicio` e `alvo`, com valor e unidade ou hábito de métrica. Na edição, omitir MUST manter e `null` MUST remover. `list_objetivos` SHALL aceitar `ano` ou `semPeriodo`.

#### Scenario: Criar meta anual com alvo
- **WHEN** o agente chama `create_objetivo` com início, prazo e alvo de 12 livros
- **THEN** a meta é criada com esses dados

#### Scenario: Editar só o prazo
- **GIVEN** uma meta com início e alvo
- **WHEN** o agente chama `update_objetivo` só com `prazo`
- **THEN** início e alvo permanecem

#### Scenario: Alvo inválido
- **WHEN** o agente envia alvo com valor 0
- **THEN** a chamada é recusada sem requisição à API

#### Scenario: Metas do ano
- **WHEN** o agente chama `list_objetivos` com `ano` 2027
- **THEN** recebe só as metas cujo período toca 2027

### Requirement: Registrar avanço pelo agente
O MCP SHALL expor `lancar_avanco_objetivo`, `corrigir_lancamento_objetivo` e `list_lancamentos_objetivo`. O lançamento MUST aceitar um id opcional, devolver o id usado, inclusive quando a chamada à API falhar, e explicar que repetir com o mesmo id não duplica. Sem data, MUST valer hoje em São Paulo. MUST NOT existir ferramenta para remover lançamento.

#### Scenario: Registrar um livro
- **GIVEN** uma meta com alvo manual de 12 livros e avanço 4
- **WHEN** o agente chama `lancar_avanco_objetivo` com valor 1
- **THEN** o avanço passa a 5 e a resposta traz o id do lançamento

#### Scenario: Retentar com o mesmo id
- **GIVEN** a chamada anterior falhou por tempo esgotado e devolveu o id usado
- **WHEN** o agente repete com esse id
- **THEN** o avanço sobe uma única vez

#### Scenario: Meta somada de hábito
- **WHEN** o agente lança numa meta cujo alvo vem de um hábito
- **THEN** recebe o erro 409 com `title` "Alvo somado por hábito" e nada muda

#### Scenario: Corrigir
- **WHEN** o agente chama `corrigir_lancamento_objetivo` mudando o valor de 2 para 1
- **THEN** o avanço da meta diminui 1

#### Scenario: Hoje perto da meia-noite
- **GIVEN** o instante 2027-03-11T02:30Z
- **WHEN** o agente lança sem data
- **THEN** o lançamento fica em 10/03/2027

### Requirement: Retentativa segura do lançamento
O erro de `lancar_avanco_objetivo` MUST trazer o id e a data usados, e orientar a repetição com os dois só em tempo esgotado, falha de rede, resposta ilegível ou 5xx. A chamada MUST desistir antes do tempo de ferramenta do cliente MCP (20s). Se o id já existir, a resposta MUST avisar que nada foi somado.

#### Scenario: API não responde
- **WHEN** a API não responde ao lançamento em 20s
- **THEN** o erro traz o id, a data e a orientação de repetir

#### Scenario: Erro de regra
- **WHEN** a API responde 4xx
- **THEN** o erro traz o id e a data, sem orientar a repetição

#### Scenario: Id repetido com outro valor
- **GIVEN** um lançamento gravado com um id
- **WHEN** o agente repete o id com outro valor
- **THEN** a resposta avisa que o lançamento já existia e nada foi somado
