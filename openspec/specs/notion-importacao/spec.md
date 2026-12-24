# notion-importacao Specification

## Purpose
Permite trazer as linhas de uma base do Notion para o app como tarefas, por ação manual do usuário, sem sincronização e sem duplicar.

## Requirements

### Requirement: Conexão por token
O sistema SHALL conectar o usuário ao Notion com um token de integração interna, validado no Notion antes de ser gravado, guardado cifrado e nunca devolvido em resposta, log ou export. Desconectar SHALL apagar o token.

#### Scenario: Token válido
- **WHEN** o usuário envia um token que o Notion aceita
- **THEN** a conexão é gravada e o status passa a conectado, sem expor o token

#### Scenario: Token inválido
- **WHEN** o Notion recusa o token
- **THEN** o sistema responde 422 "Token do Notion inválido" e nada é gravado

#### Scenario: Token mal colado
- **WHEN** o token tem espaço, quebra de linha ou caractere fora do ASCII
- **THEN** o sistema responde 422 "Token do Notion inválido" sem chamar o Notion

#### Scenario: Acesso revogado depois
- **WHEN** o Notion recusa o token guardado numa listagem, prévia ou importação
- **THEN** o sistema responde 409 "Acesso ao Notion revogado" e nenhuma tarefa é criada

#### Scenario: Servidor sem chave de cifra
- **WHEN** a chave de cifra não está configurada
- **THEN** o status informa a integração como indisponível e conectar responde 503

#### Scenario: Isolamento entre usuários
- **WHEN** um usuário sem conexão pede bases, prévia ou importação
- **THEN** o sistema responde 409 "Notion não conectado", sem usar o token de outro usuário

### Requirement: Escolha da base e das colunas
O sistema SHALL listar as bases acessíveis ao token e, para a base escolhida, as colunas utilizáveis: prazo (tipo data), estimativa (tipo número) e conclusão (tipo status ou caixa de seleção). As três escolhas são opcionais.

#### Scenario: Nenhuma base compartilhada
- **WHEN** o token não tem acesso a nenhuma base
- **THEN** a lista vem vazia

#### Scenario: Base inacessível
- **WHEN** a base pedida não existe, não está compartilhada com o token ou o id não é um UUID
- **THEN** o sistema responde 422 "Base não encontrada no Notion"

#### Scenario: Coluna incompatível ou removida
- **WHEN** a coluna enviada não existe na base ou é de outro tipo
- **THEN** o sistema responde 422 "Coluna inválida" e nada é criado

### Requirement: Prévia sem gravação
O sistema SHALL calcular, sem gravar nada, o resultado da importação: linhas novas com seus avisos e linhas ignoradas com o motivo (sem título, concluída, já importada).

#### Scenario: Prévia
- **WHEN** o usuário pede a prévia de uma base
- **THEN** recebe as linhas e as contagens, e nenhuma tarefa é criada

#### Scenario: Base vazia
- **WHEN** a base não tem linhas
- **THEN** a prévia vem com contagens zeradas, sem erro

### Requirement: Campos ausentes ou fora do padrão viram aviso
A importação SHALL ajustar o valor e registrar um aviso em vez de falhar: sem estimativa ou estimativa inválida (zero, negativa ou acima de 6000 minutos) usa 30 minutos; estimativa fora de múltiplo de 15 sobe para o próximo múltiplo; prazo já passado é descartado; título acima de 120 caracteres é cortado.

#### Scenario: Sem estimativa
- **WHEN** a linha não tem estimativa ou a coluna não foi escolhida
- **THEN** a tarefa nasce com 30 minutos e a linha traz o aviso

#### Scenario: Estimativa em horas
- **WHEN** a unidade é horas e o valor é 1,5
- **THEN** a tarefa nasce com 90 minutos

#### Scenario: Arredondamento
- **WHEN** a estimativa é 20 minutos
- **THEN** a tarefa nasce com 30 minutos e a linha traz o aviso

#### Scenario: Prazo passado
- **WHEN** o prazo da linha é anterior ao momento da importação, mesmo que vença durante a gravação
- **THEN** a tarefa nasce sem prazo e a linha traz o aviso

#### Scenario: Título longo
- **WHEN** o título tem 130 caracteres
- **THEN** a tarefa nasce com 120 e a linha traz o aviso

#### Scenario: Sem título
- **WHEN** o título está vazio ou só tem espaços
- **THEN** a linha é ignorada com o motivo "sem título" e as demais seguem

### Requirement: Interpretação do prazo
O sistema SHALL tratar data sem hora como 23:59 em America/Sao_Paulo, respeitar o fuso de data com hora e, em intervalo, usar o fim.

#### Scenario: Data sem hora
- **WHEN** o prazo é 2027-01-12
- **THEN** a tarefa vence em 12/01/2027 às 23:59 de Brasília

#### Scenario: Intervalo
- **WHEN** o prazo vai de 2027-01-10 a 2027-01-12
- **THEN** a tarefa vence em 12/01/2027

### Requirement: Linhas concluídas ficam de fora
Quando há coluna de conclusão escolhida, o sistema SHALL ignorar as linhas marcadas: caixa de seleção marcada, ou status de uma opção do grupo de concluídos.

#### Scenario: Status concluído
- **WHEN** a linha tem status do grupo de concluídos
- **THEN** ela é ignorada com o motivo "concluída"

#### Scenario: Sem coluna de conclusão
- **WHEN** nenhuma coluna de conclusão foi escolhida
- **THEN** todas as linhas com título são candidatas

### Requirement: Importação sem duplicar
O sistema SHALL criar uma tarefa pendente, prioridade média, por linha candidata, e SHALL nunca criar segunda tarefa para a mesma página do Notion no mesmo usuário, mesmo que a primeira tenha sido concluída ou apagada. Tarefas existentes não são alteradas.

#### Scenario: Reimportar
- **WHEN** o usuário importa de novo a mesma base
- **THEN** só as páginas novas viram tarefas; as demais contam como já importadas

#### Scenario: Tarefa apagada
- **WHEN** a tarefa importada foi apagada e a base é reimportada
- **THEN** ela não é recriada nem restaurada

#### Scenario: Importações simultâneas
- **WHEN** duas importações da mesma base correm ao mesmo tempo
- **THEN** cada página gera no máximo uma tarefa e a perdedora responde 409 sem criar nada

#### Scenario: Outro usuário
- **WHEN** outro usuário importa a mesma página
- **THEN** ele recebe a própria tarefa

### Requirement: Limites e falhas do Notion
O sistema SHALL ler no máximo 2000 linhas e criar no máximo 500 tarefas por importação, informando quando houver corte. Falha do Notion durante a leitura SHALL abortar sem criar tarefas.

#### Scenario: Mais de 500 novas
- **WHEN** há 620 linhas novas
- **THEN** 500 são criadas, o resultado informa que restam 120 e uma nova importação traz o restante

#### Scenario: Base maior que o limite de leitura
- **WHEN** a base passa de 2000 linhas
- **THEN** o resultado avisa que a leitura foi parcial

#### Scenario: Resultado cortado pelo Notion
- **WHEN** o Notion marca a consulta como incompleta e ainda devolve cursor
- **THEN** o sistema continua lendo até o limite e avisa que a leitura foi parcial

#### Scenario: Leitura demorada demais
- **WHEN** a leitura do esquema e das linhas passa de 40 segundos
- **THEN** o sistema responde 502 e nenhuma tarefa é criada

#### Scenario: Notion fora do ar
- **WHEN** o Notion falha ou excede o tempo no meio da paginação
- **THEN** o sistema responde 502 e nenhuma tarefa é criada

#### Scenario: Limite de requisições
- **WHEN** o Notion responde 429 e a espera pedida não cabe na requisição
- **THEN** o sistema responde 429 "Notion ocupado" e nenhuma tarefa é criada

### Requirement: Uma leitura por vez e replanejamento único
O sistema SHALL executar no máximo uma prévia ou importação por usuário ao mesmo tempo. Uma importação SHALL gerar no máximo uma proposta de plano, e só quando alguma tarefa criada cair numa janela aprovada.

#### Scenario: Segunda leitura simultânea
- **WHEN** o usuário pede uma prévia ou importação com outra dele em andamento
- **THEN** o sistema responde 409 "Importação do Notion em andamento"

#### Scenario: Importação com plano aprovado
- **WHEN** a importação cria várias tarefas e há plano aprovado na janela
- **THEN** uma única proposta é gerada e a sincronização da agenda é agendada uma única vez
