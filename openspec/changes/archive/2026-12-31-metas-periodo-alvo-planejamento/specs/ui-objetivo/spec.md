# Spec Delta

## MODIFIED Requirements

### Requirement: Card de objetivo
Cada objetivo MUST aparecer como card com título, descrição truncada (quando houver) e, sem alvo, o progresso: a barra de progresso quando houver progresso, ou o convite "Vincule tarefas, hábitos ou projetos para medir o progresso." quando não houver, sem barra e sem 0%. O título MUST ser um link para a página de detalhe do objetivo. Objetivo ativo MUST mostrar o prazo em data local (ou nada, se não tiver prazo); encerrado MUST mostrar as datas que tiver, "Concluída em" e "Arquivada em", e não o prazo; arquivado MUST ficar visualmente atenuado, inclusive a barra.

#### Scenario: Ativo com prazo futuro
- **GIVEN** hoje é 17/11/2026 em BRT e um objetivo ativo com prazo 20/11/2026
- **WHEN** a lista é renderizada
- **THEN** o card mostra o prazo em formato local e quantos dias faltam

#### Scenario: Ativo sem prazo
- **GIVEN** um objetivo ativo sem prazo
- **WHEN** a lista é renderizada
- **THEN** o card não mostra linha de prazo

#### Scenario: Concluído mostra data de conclusão
- **GIVEN** um objetivo concluído em 12/11/2026
- **WHEN** a visão Encerradas é renderizada
- **THEN** o card mostra que foi concluído em 12/11/2026 e não mostra prazo

#### Scenario: Arquivado direto de ativo mostra data de arquivamento
- **GIVEN** um objetivo arquivado em 15/11/2026 sem nunca ter sido concluído
- **WHEN** a visão Encerradas é renderizada
- **THEN** o card mostra "Arquivada em" 15/11/2026 e não mostra data de conclusão

#### Scenario: Concluído e depois arquivado mostra as duas datas
- **GIVEN** um objetivo concluído em 05/11/2026 e arquivado em 20/11/2026
- **WHEN** a visão Encerradas é renderizada
- **THEN** o card mostra "Concluída em" 05/11/2026 e "Arquivada em" 20/11/2026

#### Scenario: Card com progresso
- **GIVEN** um objetivo ativo com progresso de 40%, 120 de 300 minutos
- **WHEN** a lista é renderizada
- **THEN** o card mostra uma barra de progresso em 40% e o texto "40% cumprido até hoje · 2h de 5h"

#### Scenario: Progresso ainda indisponível
- **GIVEN** um objetivo cujo progresso vem nulo da API
- **WHEN** a lista é renderizada
- **THEN** o card mostra "Vincule tarefas, hábitos ou projetos para medir o progresso."
- **AND** não há barra de progresso nem indicação de 0%

#### Scenario: Concluído mantém o progresso congelado
- **GIVEN** um objetivo concluído com progresso de 60%
- **WHEN** a visão Encerradas é renderizada
- **THEN** o card mostra a barra em 60%

#### Scenario: Título abre o detalhe
- **GIVEN** a visão Encerradas na página 2
- **WHEN** o usuário aciona o título de um card
- **THEN** navega para `/metas/:id` daquele objetivo
- **AND** o link "Voltar a Metas" do detalhe leva de volta à visão Encerradas, página 2

### Requirement: Indicador de progresso do objetivo
O indicador MUST mostrar o percentual devolvido pela API, sem recalcular, e um texto em tempo no formato "Xh Ymin de Xh Ymin". Ele MUST ser anunciado como barra de progresso, com valor mínimo 0, máximo 100, valor atual igual ao percentual, o texto em tempo como valor legível e um nome que inclui o título do objetivo. Percentual fora de 0–100 MUST ser limitado a esse intervalo. Progresso nulo ou com total de minutos ≤ 0 MUST contar como "sem progresso".

#### Scenario: Valores anunciados
- **GIVEN** um objetivo "Perder 5 kg" com progresso de 40%, 120 de 300 minutos
- **WHEN** o indicador é renderizado
- **THEN** há uma barra de progresso com valor 40, mínimo 0 e máximo 100
- **AND** o valor legível é "40% cumprido até hoje, 2h de 5h" e o nome cita "Perder 5 kg"

#### Scenario: Zero por cento
- **GIVEN** um progresso de 0%, 0 de 90 minutos
- **WHEN** o indicador é renderizado
- **THEN** a barra mostra 0% sem preenchimento e o texto "0% cumprido até hoje · 0min de 1h 30min"

#### Scenario: Cem por cento
- **GIVEN** um progresso de 100%, 300 de 300 minutos
- **WHEN** o indicador é renderizado
- **THEN** a barra está cheia, com valor 100

#### Scenario: Percentual acima de 100 vindo da API
- **GIVEN** a API devolve percentual 130
- **WHEN** o indicador é renderizado
- **THEN** a barra está cheia e o valor anunciado é 100

#### Scenario: Percentual negativo vindo da API
- **GIVEN** a API devolve percentual -5
- **WHEN** o indicador é renderizado
- **THEN** a barra está vazia e o valor anunciado é 0

#### Scenario: Total de minutos zero com objeto presente
- **GIVEN** a API devolve progresso com `minutosTotais` 0
- **WHEN** o indicador é renderizado
- **THEN** é tratado como sem progresso: não há barra nem 0%

### Requirement: Progresso no detalhe do objetivo
Sem alvo, a página de detalhe MUST mostrar o indicador de progresso entre o cabeçalho e a seção de itens, em qualquer status. Sem progresso e com itens vinculados carregados, MUST mostrar "Os itens vinculados ainda não somam tempo. Tarefas canceladas e hábitos pausados não contam." no lugar da barra. Sem progresso e sem itens, ou com itens carregando ou em erro, MUST NOT mostrar barra nem texto próprio. Após editar, concluir, arquivar ou reabrir, MUST refletir o progresso da resposta.

#### Scenario: Detalhe com progresso
- **GIVEN** um objetivo ativo com progresso de 80%, 120 de 150 minutos
- **WHEN** o usuário abre o detalhe
- **THEN** a página mostra a barra em 80% e "80% cumprido até hoje · 2h de 2h 30min" antes da seção de itens

#### Scenario: Itens que não somam tempo
- **GIVEN** um objetivo ligado só a um hábito pausado, com progresso nulo
- **WHEN** o usuário abre o detalhe e os itens carregam
- **THEN** a página mostra "Os itens vinculados ainda não somam tempo. Tarefas canceladas e hábitos pausados não contam."
- **AND** não há barra de progresso

#### Scenario: Objetivo sem itens não repete o convite
- **GIVEN** um objetivo sem vínculos, com progresso nulo
- **WHEN** o usuário abre o detalhe
- **THEN** não há barra nem texto de progresso
- **AND** só a seção de itens mostra o convite de vínculo

#### Scenario: Falha nos itens não inventa explicação
- **GIVEN** um objetivo com progresso nulo e a busca de itens falhando
- **WHEN** o usuário abre o detalhe
- **THEN** não há barra nem texto de progresso
- **AND** a seção de itens mostra o alerta de falha

#### Scenario: Concluir atualiza o progresso
- **GIVEN** o detalhe de um objetivo ativo com progresso de 50%
- **WHEN** o usuário conclui e a API responde o objetivo concluído com progresso de 55%
- **THEN** a barra passa a mostrar 55%

### Requirement: Evolução no detalhe do objetivo
Para objetivo sem alvo, o detalhe MUST mostrar a seção "Evolução", entre o progresso e os itens vinculados, com um gráfico dos minutos acumulados por dia vindos da API, em degraus, e o total acumulado atual em texto. Quando houver `antesDoHistorico` maior que zero, a seção MUST informar esse total como "antes do histórico" e o gráfico MUST partir dele.

#### Scenario: Objetivo com evolução
- **GIVEN** um objetivo ativo com pontos em 03/11 (30) e 05/11 (75)
- **WHEN** o usuário abre o detalhe
- **THEN** vê a seção "Evolução" entre a barra de progresso e os itens vinculados
- **AND** o gráfico sobe em 03/11 e em 05/11 e o texto indica 1h 15min acumuladas

#### Scenario: Minutos antes do histórico
- **GIVEN** a API devolve `antesDoHistorico` 120 e um ponto em 05/11 com acumulado 150
- **WHEN** o usuário abre o detalhe
- **THEN** a seção informa 2h antes do histórico
- **AND** o gráfico começa em 2h e sobe para 2h 30min em 05/11

#### Scenario: Evolução recarrega após ação no detalhe
- **GIVEN** o detalhe de um objetivo ativo com a evolução carregada
- **WHEN** o usuário conclui, arquiva ou reabre o objetivo pelo detalhe
- **THEN** a seção relê a evolução, porque a janela dos hábitos muda com o encerramento, sem recarregar a página
- **AND** ao concluir, passa a mostrar o marcador de encerramento

## ADDED Requirements

### Requirement: Início no formulário
Os formulários de criar e editar meta MUST oferecer um início opcional, que aceita datas passadas e pode ser removido. Início posterior ao prazo MUST mostrar erro no campo, sem chamar a API.

#### Scenario: Início no passado
- **GIVEN** hoje é 10/03/2027 em BRT
- **WHEN** o usuário informa início 01/01/2027 e salva
- **THEN** a meta é salva com esse início

#### Scenario: Início depois do prazo
- **WHEN** o usuário informa início 02/06/2027 e prazo 01/06/2027 e salva
- **THEN** o formulário mostra "O início não pode ser depois do prazo." e nenhuma requisição é enviada

#### Scenario: Remover início
- **GIVEN** uma meta com início
- **WHEN** o usuário limpa o início e salva
- **THEN** o detalhe deixa de mostrar o início

### Requirement: Meta futura no card
O card de meta ativa que ainda não começou MUST mostrar "Começa em" com a data, no lugar do progresso, do avanço do alvo e do convite para vincular itens.

#### Scenario: Meta que ainda não começou
- **GIVEN** hoje é 31/12/2026 e uma meta ativa com início em 01/02/2027
- **WHEN** a lista é renderizada
- **THEN** o card mostra "Começa em" com 01/02/2027
- **AND** não mostra barra, percentual nem o convite para vincular itens

#### Scenario: Começa hoje
- **GIVEN** uma meta ativa com início hoje, sem itens vinculados
- **WHEN** a lista é renderizada
- **THEN** o card mostra o convite para vincular itens, e não "Começa em"

### Requirement: Texto do percentual sem alvo
O percentual de objetivo sem alvo MUST vir seguido de "cumprido até hoje" quando ativo, ou só de "cumprido" quando encerrado, no card, no detalhe e no valor legível da barra, para não parecer o total da meta.

#### Scenario: Ativa
- **GIVEN** uma meta ativa sem alvo, com progresso de 100%, 30 de 30 minutos, no primeiro dia
- **WHEN** o card é renderizado
- **THEN** o texto é "100% cumprido até hoje · 30min de 30min"

#### Scenario: Encerrada
- **GIVEN** uma meta concluída sem alvo, com progresso de 60%
- **WHEN** o card é renderizado
- **THEN** o texto diz "60% cumprido", sem "até hoje"

### Requirement: Início no detalhe
O detalhe MUST mostrar o início em data local quando existir. Meta ativa que ainda não começou MUST mostrar "Começa em" com a data, no lugar do progresso e da evolução.

#### Scenario: Meta futura
- **GIVEN** uma meta ativa com início no mês que vem e uma tarefa vinculada já finalizada
- **WHEN** o usuário abre o detalhe
- **THEN** vê "Começa em" com a data e os itens vinculados
- **AND** não vê barra de progresso nem a seção Evolução

#### Scenario: Meta em andamento
- **GIVEN** uma meta com início em 01/01/2027 e prazo em 31/12/2027, e hoje é 10/03/2027
- **WHEN** o usuário abre o detalhe
- **THEN** vê o início e o prazo

### Requirement: Filtro por ano na lista
A lista MUST oferecer um filtro com "Todos os anos" (padrão), anos e "Sem data", nas visões Ativas e Encerradas. A escolha MUST ficar na URL, valer ao trocar de visão, voltar à primeira página quando mudar e ser mantida ao voltar do detalhe. Valor inválido na URL MUST valer como "Todos os anos".

#### Scenario: Filtrar por 2027
- **WHEN** o usuário escolhe 2027
- **THEN** a lista mostra só metas que tocam 2027, com o total delas, e a URL guarda o ano

#### Scenario: Sem data
- **WHEN** o usuário escolhe "Sem data"
- **THEN** a lista mostra só metas sem início e sem prazo

#### Scenario: Trocar de visão mantém o ano
- **GIVEN** a visão Ativas filtrada por 2027
- **WHEN** o usuário seleciona Encerradas
- **THEN** a lista mostra as encerradas que tocam 2027

#### Scenario: Ano sem metas
- **WHEN** o usuário escolhe um ano sem nenhuma meta
- **THEN** vê "Nenhuma meta em" com o ano e a ação "Ver todos os anos"

#### Scenario: Ano inválido na URL
- **WHEN** o usuário abre `/metas?ano=abc`
- **THEN** vê todas as metas ativas, sem erro
