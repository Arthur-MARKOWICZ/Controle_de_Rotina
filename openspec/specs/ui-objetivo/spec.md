# ui-objetivo Specification

## Purpose

Expõe na interface web os objetivos do usuário — o que ele quer alcançar — numa página própria, mantendo-os visíveis e permitindo criar, editar, concluir, arquivar e reabrir cada objetivo.

## Requirements

### Requirement: Destino Metas na navegação
O sistema MUST oferecer a rota `/metas` com o rótulo **Metas**: na sidebar, no grupo primário imediatamente após Projetos; em telas estreitas, dentro do menu "Mais", sem acrescentar item à barra inferior. O atalho de teclado `G` seguido de `O` MUST levar a `/metas` e constar na ajuda de atalhos. O título da aba MUST ser "Metas" na lista, "Nova meta" no drawer de criação, "Meta" na página de detalhe e "Editar meta" no drawer de edição.

#### Scenario: Abrir pela sidebar
- **GIVEN** o usuário autenticado em tela larga
- **WHEN** aciona o link Metas da sidebar
- **THEN** navega para `/metas`
- **AND** o link Metas aparece logo depois de Projetos

#### Scenario: Abrir pelo menu Mais no mobile
- **GIVEN** o usuário autenticado em tela estreita
- **WHEN** abre o menu "Mais" e aciona Metas
- **THEN** navega para `/metas`
- **AND** a barra inferior continua com os mesmos 5 destinos

#### Scenario: Atalho G O
- **GIVEN** o foco fora de campo editável
- **WHEN** o usuário pressiona `G` e depois `O`
- **THEN** navega para `/metas`

#### Scenario: Atalho ignorado em campo editável
- **GIVEN** o foco num campo de texto
- **WHEN** o usuário digita `g` e depois `o`
- **THEN** permanece na página atual

#### Scenario: Título da aba no detalhe e na edição
- **WHEN** o usuário abre `/metas/:id` e depois `/metas/:id/editar`
- **THEN** o título da aba é "Meta" no detalhe e "Editar meta" no drawer

### Requirement: Visões por status
A página `/metas` MUST listar os objetivos do usuário em duas visões exclusivas — Ativas e Encerradas — com Ativas como padrão. Encerradas MUST reunir concluídos e arquivados. A visão e a página atual MUST ficar na URL, de modo que recarregar ou compartilhar o link reabra a mesma visão. Links antigos com o status concluído ou arquivado na URL MUST abrir Encerradas. A ordem dos itens MUST ser a devolvida pela API, e a página MUST mostrar o total de objetivos da visão.

#### Scenario: Padrão mostra ativos
- **GIVEN** o usuário tem objetivos ativos, concluídos e arquivados
- **WHEN** abre `/metas`
- **THEN** vê apenas os ativos, com a visão Ativas marcada

#### Scenario: Trocar de visão reflete na URL
- **GIVEN** o usuário em `/metas`
- **WHEN** seleciona a visão Encerradas
- **THEN** a URL passa a indicar a visão de encerrados e a página volta à primeira
- **AND** a lista mostra concluídos e arquivados, na ordem da API, e nenhum ativo

#### Scenario: Link antigo de concluídos
- **WHEN** o usuário abre `/metas?status=CONCLUIDO`
- **THEN** vê a visão Encerradas marcada

#### Scenario: Link antigo de arquivados
- **WHEN** o usuário abre `/metas?status=ARQUIVADO&page=1`
- **THEN** vê a visão Encerradas na segunda página

#### Scenario: Visão inválida na URL
- **WHEN** o usuário abre `/metas` com uma visão ou status desconhecido na URL
- **THEN** vê a visão Ativas

#### Scenario: Paginação
- **GIVEN** mais objetivos ativos do que cabem numa página
- **WHEN** o usuário avança para a próxima página
- **THEN** vê a página seguinte e a URL reflete a página atual

### Requirement: Estados de carregando, vazio e erro
A página MUST mostrar placeholder de carregamento enquanto busca, estado vazio com orientação quando a visão não tem objetivos e alerta de erro quando a busca falha, no mesmo padrão das demais listas. O estado vazio de Ativas MUST oferecer criar o primeiro objetivo; o de Encerradas MUST oferecer voltar aos ativos.

#### Scenario: Carregando
- **WHEN** a lista está sendo buscada
- **THEN** a página mostra o placeholder de carregamento e nenhum card

#### Scenario: Nenhum objetivo ativo
- **GIVEN** o usuário sem objetivos ativos
- **WHEN** abre `/metas`
- **THEN** vê mensagem de lista vazia com exemplo de objetivo e ação "Criar primeira meta"

#### Scenario: Visão arquivada vazia
- **GIVEN** o usuário sem objetivos concluídos nem arquivados
- **WHEN** seleciona a visão Encerradas
- **THEN** vê "Nenhuma meta encerrada" e a ação "Ver ativas"

#### Scenario: Falha ao carregar
- **WHEN** a busca da lista falha (erro de servidor, timeout ou resposta inválida)
- **THEN** a página mostra "Não foi possível carregar as metas." em alerta
- **AND** não mostra cards nem estado vazio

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

### Requirement: Destaque de prazo vencido
Objetivo ativo cujo prazo é anterior à data de hoje em BRT MUST ser destacado como vencido no card, com texto (não só cor). Prazo igual a hoje MUST aparecer como "vence hoje", sem destaque de vencido. Concluídos e arquivados MUST NOT ser destacados como vencidos.

#### Scenario: Prazo de ontem
- **GIVEN** hoje é 17/11/2026 em BRT e um objetivo ativo com prazo 16/11/2026
- **WHEN** a lista é renderizada
- **THEN** o card mostra "Prazo vencido" e fica visualmente distinguível dos demais

#### Scenario: Prazo de hoje perto da meia-noite
- **GIVEN** o instante atual é 2026-11-18T02:30Z (17/11 23:30 em BRT) e um objetivo ativo com prazo 17/11/2026
- **WHEN** a lista é renderizada
- **THEN** o card mostra que vence hoje, sem destaque de vencido

#### Scenario: Concluído com prazo passado
- **GIVEN** um objetivo concluído cujo prazo já passou
- **WHEN** a visão Encerradas é renderizada
- **THEN** o card não tem destaque de vencido

### Requirement: Ações por status no card
O card MUST oferecer apenas as ações válidas para o status: Ativo → Editar, Concluir, Arquivar; Concluído → Editar, Arquivar, Reabrir; Arquivado → Editar, Reabrir. Enquanto uma ação de qualquer card está em andamento, os botões de ação de todos os cards MUST ficar desabilitados.

#### Scenario: Ações de um ativo
- **WHEN** a visão Ativas é renderizada
- **THEN** cada card oferece Editar, Concluir e Arquivar, e não oferece Reabrir

#### Scenario: Ações de um arquivado
- **GIVEN** a visão Encerradas com um objetivo concluído e um arquivado
- **WHEN** a lista é renderizada
- **THEN** o card do arquivado oferece Editar e Reabrir, e não oferece Concluir nem Arquivar
- **AND** o card do concluído oferece Editar, Arquivar e Reabrir

#### Scenario: Clique duplo durante a ação
- **GIVEN** o usuário confirmou Arquivar num card
- **WHEN** clica de novo antes da resposta
- **THEN** apenas uma requisição de arquivar é enviada

#### Scenario: Ação em andamento bloqueia os outros cards
- **GIVEN** uma ação de Reabrir em andamento num card
- **WHEN** a lista é renderizada
- **THEN** os botões de ação dos demais cards ficam desabilitados

### Requirement: Concluir e arquivar com confirmação
Concluir e Arquivar MUST pedir confirmação com o título do objetivo antes de chamar a API. Cancelar MUST NOT enviar requisição nem alterar a lista. Após sucesso, um toast MUST confirmar ("Meta concluída" / "Meta arquivada") e a lista MUST ser recarregada: o objetivo que deixa de pertencer à visão sai dela, e o que continua nela (arquivar um concluído em Encerradas) aparece com o novo status e as novas datas.

#### Scenario: Concluir confirmado
- **GIVEN** um objetivo ativo "Perder 5 kg"
- **WHEN** o usuário aciona Concluir e confirma
- **THEN** o objetivo sai da visão Ativas
- **AND** aparece o toast "Meta concluída"

#### Scenario: Arquivar cancelado
- **GIVEN** um objetivo ativo
- **WHEN** o usuário aciona Arquivar e cancela a confirmação
- **THEN** nenhuma requisição é enviada e o card permanece igual

#### Scenario: Arquivar um concluído
- **GIVEN** um objetivo concluído em 05/11/2026 na visão Encerradas
- **WHEN** o usuário aciona Arquivar e confirma
- **THEN** o objetivo continua em Encerradas, na mesma posição, com status Arquivada e as datas de conclusão e de arquivamento
- **AND** aparece o toast "Meta arquivada"

### Requirement: Reabrir sem confirmação
Reabrir MUST chamar a API direto, sem diálogo. Após sucesso, o objetivo MUST sair da visão atual e um toast MUST confirmar "Meta reaberta".

#### Scenario: Reabrir arquivado
- **GIVEN** um objetivo arquivado na visão Encerradas
- **WHEN** o usuário aciona Reabrir
- **THEN** o objetivo sai da visão Encerradas
- **AND** aparece o toast "Meta reaberta"

### Requirement: Erro em ação de ciclo de vida
Quando concluir, arquivar ou reabrir falha, a página MUST mostrar em alerta a mensagem da API (o `detail` da ProblemDetail, ou o `title` na falta dele) ou uma mensagem genérica quando não houver, MUST NOT mostrar toast de sucesso e MUST recarregar a lista para refletir o estado real.

#### Scenario: Conflito por mudança em outra aba
- **GIVEN** um objetivo já concluído em outra aba, ainda listado como ativo
- **WHEN** o usuário conclui e a API responde 409 "Meta já concluída" com detail "A meta informada já está concluída."
- **THEN** a página mostra "A meta informada já está concluída." em alerta
- **AND** a lista é recarregada e o objetivo deixa de aparecer em Ativas

#### Scenario: Objetivo removido
- **WHEN** o usuário arquiva e a API responde 404 "Meta não encontrada" com detail "Meta inexistente ou sem permissão de acesso."
- **THEN** a página mostra "Meta inexistente ou sem permissão de acesso." em alerta, sem toast de sucesso

#### Scenario: Falha de servidor
- **WHEN** o usuário reabre e a API responde 500 sem mensagem utilizável
- **THEN** a página mostra "Não foi possível reabrir a meta." em alerta

### Requirement: Criar objetivo no drawer
`/metas/nova` MUST abrir um drawer sobre a lista com título (obrigatório, até 80 caracteres), descrição (opcional, até 500) e prazo (opcional, sem data anterior a hoje em BRT). Dados inválidos MUST ser apontados sem chamar a API. Após sucesso, o drawer MUST fechar na visão Ativas, venha de qual visão vier, de modo que o novo objetivo apareça, e um toast MUST confirmar "Meta criada".

#### Scenario: Criar só com título
- **GIVEN** o drawer de novo objetivo aberto
- **WHEN** o usuário informa "Perder 5 kg" e salva
- **THEN** o drawer fecha, o objetivo aparece em Ativas e aparece o toast "Meta criada"

#### Scenario: Criar a partir de outra visão
- **GIVEN** o usuário abriu o drawer de novo objetivo a partir da visão Encerradas
- **WHEN** salva um objetivo válido
- **THEN** o drawer fecha e a lista mostra a visão Ativas

#### Scenario: Título em branco
- **WHEN** o usuário salva com título só de espaços
- **THEN** o drawer mostra erro no título e nenhuma requisição é enviada

#### Scenario: Prazo anterior a hoje
- **GIVEN** hoje é 17/11/2026 em BRT
- **WHEN** o usuário informa prazo 16/11/2026 e salva
- **THEN** o drawer mostra erro no prazo e nenhuma requisição é enviada

#### Scenario: Erro da API ao criar
- **WHEN** a API responde 400 "Prazo inválido" com detail "O prazo não pode estar no passado."
- **THEN** o drawer permanece aberto com os dados preenchidos e mostra "O prazo não pode estar no passado."

### Requirement: Editar objetivo no drawer
`/metas/:id/editar` MUST abrir o drawer sobre a página de detalhe, preenchido com o objetivo, em qualquer status, com as mesmas validações da criação. Um prazo já vencido que não foi alterado MUST ser aceito, e limpar o prazo MUST removê-lo. O "Editar" do card e o do detalhe MUST levar a essa rota. Após sucesso, o drawer MUST fechar no detalhe com os novos dados e um toast MUST confirmar "Meta atualizada". Objetivo inexistente MUST mostrar erro, sem formulário.

#### Scenario: Editar título
- **GIVEN** o drawer de edição de um objetivo ativo aberto sobre o detalhe
- **WHEN** o usuário troca o título e salva
- **THEN** o drawer fecha, o detalhe mostra o novo título e aparece o toast "Meta atualizada"

#### Scenario: Editar pelo card
- **GIVEN** a lista de objetivos ativos
- **WHEN** o usuário aciona Editar num card
- **THEN** navega para `/metas/:id/editar` com o drawer aberto sobre o detalhe daquele objetivo

#### Scenario: Manter prazo vencido
- **GIVEN** hoje é 05/12/2026 em BRT e um objetivo com prazo 30/11/2026
- **WHEN** o usuário edita só o título e salva
- **THEN** a edição é enviada sem erro de prazo

#### Scenario: Remover prazo
- **GIVEN** um objetivo com prazo
- **WHEN** o usuário limpa o prazo e salva
- **THEN** o detalhe deixa de mostrar prazo

#### Scenario: Objetivo não encontrado
- **WHEN** o usuário abre `/metas/:id/editar` de um objetivo inexistente
- **THEN** a página mostra a mensagem de não encontrado da API e nenhum campo editável

### Requirement: Descartar alterações ao fechar o drawer
Fechar o drawer (Cancelar, Esc ou fundo) com o formulário alterado MUST pedir confirmação de descarte; sem alterações MUST fechar direto. Ao fechar o drawer de criação sem criar, o usuário MUST voltar à lista na mesma visão e página. Ao fechar o drawer de edição, o usuário MUST voltar ao detalhe do objetivo.

#### Scenario: Fechar com alterações
- **GIVEN** o drawer com o título alterado
- **WHEN** o usuário pressiona Esc
- **THEN** aparece a confirmação de descarte
- **AND** ao escolher continuar editando, o drawer segue aberto com os dados

#### Scenario: Fechar sem alterações volta à visão
- **GIVEN** o usuário abriu o drawer de novo objetivo a partir da visão Encerradas
- **WHEN** fecha sem alterar nada
- **THEN** o drawer fecha sem confirmação e a lista continua na visão Encerradas

#### Scenario: Fechar edição volta ao detalhe
- **GIVEN** o drawer de edição aberto sobre o detalhe de um objetivo
- **WHEN** o usuário fecha sem alterar nada
- **THEN** o drawer fecha sem confirmação e o usuário continua em `/metas/:id`

### Requirement: Página de detalhe do objetivo
`/metas/:id` MUST mostrar uma página própria do objetivo, em qualquer status, com título, status, prazo (ou data de conclusão, conforme o status), descrição e um link "Voltar a Metas". O destaque de prazo vencido MUST seguir as mesmas regras do card. Objetivo inexistente ou de outro usuário MUST mostrar a mensagem de não encontrado, sem ações e sem itens.

#### Scenario: Abrir detalhe de objetivo ativo
- **GIVEN** um objetivo ativo "Passar na certificação" com prazo 15/12/2026
- **WHEN** o usuário abre `/metas/:id`
- **THEN** vê o título, o status Ativa, o prazo em formato local e a descrição

#### Scenario: Detalhe de objetivo vencido
- **GIVEN** hoje é 17/11/2026 em BRT e um objetivo ativo com prazo 16/11/2026
- **WHEN** o usuário abre o detalhe
- **THEN** a página mostra "Prazo vencido" em texto

#### Scenario: Objetivo de outro usuário
- **WHEN** o usuário abre `/metas/:id` e a API responde 404 "Meta não encontrada" com detail "Meta inexistente ou sem permissão de acesso."
- **THEN** a página mostra "Meta inexistente ou sem permissão de acesso."
- **AND** não mostra ações nem a seção de itens

#### Scenario: Falha ao carregar o objetivo
- **WHEN** a busca do objetivo falha por erro de servidor ou de rede
- **THEN** a página mostra "Não foi possível carregar a meta." em alerta e nenhuma ação

### Requirement: Itens vinculados no detalhe
O detalhe MUST listar os itens vinculados ao objetivo em três grupos — Tarefas, Hábitos e Projetos — cada um com sua contagem, na ordem devolvida pela API. Cada item MUST mostrar nome e status e ser um link para a tela do item. Tarefa herdada de um projeto MUST mostrar o selo "via projeto X", com o nome do projeto. Grupo sem itens MUST NOT ser exibido.

#### Scenario: Itens diretos e herdados
- **GIVEN** um objetivo com a tarefa "Estudar S3" vinculada direto e o projeto "Estudos AWS", que tem a tarefa "Simulado 1"
- **WHEN** o usuário abre o detalhe
- **THEN** o grupo Tarefas mostra "Estudar S3" sem selo e "Simulado 1" com o selo "via projeto Estudos AWS"
- **AND** o grupo Projetos mostra "Estudos AWS"

#### Scenario: Item leva à sua tela
- **GIVEN** o detalhe com o hábito "Flashcards" no grupo Hábitos
- **WHEN** o usuário aciona o hábito
- **THEN** navega para `/habitos/:id` daquele hábito

#### Scenario: Vínculo feito em outro formulário aparece ao voltar
- **GIVEN** o usuário vinculou a tarefa "Ler documentação" ao objetivo no drawer da tarefa
- **WHEN** abre o detalhe do objetivo
- **THEN** "Ler documentação" aparece no grupo Tarefas

#### Scenario: Desvínculo feito em outro formulário some ao voltar
- **GIVEN** o hábito "Flashcards" estava vinculado e o usuário o desvinculou no drawer do hábito
- **WHEN** abre o detalhe do objetivo
- **THEN** "Flashcards" não aparece e o grupo Hábitos não é exibido

### Requirement: Estados da seção de itens
A seção de itens MUST mostrar placeholder enquanto carrega. Sem nenhum item em nenhum grupo, MUST mostrar um estado vazio que orienta a vincular pelo formulário da tarefa, do hábito ou do projeto. Se a busca de itens falhar, MUST mostrar "Não foi possível carregar os itens vinculados." em alerta, sem afetar o cabeçalho nem as ações do objetivo.

#### Scenario: Carregando itens
- **WHEN** os itens estão sendo buscados
- **THEN** a seção mostra o placeholder e nenhum grupo

#### Scenario: Objetivo sem itens
- **GIVEN** a API devolve tarefas, hábitos e projetos vazios
- **WHEN** o usuário abre o detalhe
- **THEN** a seção mostra o estado vazio com a orientação de vínculo e nenhum grupo

#### Scenario: Falha de rede nos itens
- **GIVEN** o objetivo carrega, mas a busca de itens falha por erro de rede
- **WHEN** o usuário abre o detalhe
- **THEN** a seção mostra "Não foi possível carregar os itens vinculados." em alerta
- **AND** o cabeçalho e as ações do objetivo continuam visíveis

#### Scenario: Resposta inválida nos itens
- **WHEN** a busca de itens recebe HTML do proxy em vez de JSON
- **THEN** a seção mostra "Não foi possível carregar os itens vinculados." em alerta e nenhum grupo

### Requirement: Ações de ciclo de vida no detalhe
O detalhe MUST oferecer as mesmas ações por status do card (Ativo → Editar, Concluir, Arquivar; Concluído → Editar, Arquivar, Reabrir; Arquivado → Editar, Reabrir), com a mesma confirmação para Concluir e Arquivar. Após sucesso, o usuário MUST continuar no detalhe, com status e ações atualizados, e um toast MUST confirmar a ação. Em falha, MUST mostrar a mensagem da API em alerta, sem toast, e recarregar a meta.

#### Scenario: Concluir no detalhe
- **GIVEN** o detalhe de um objetivo ativo
- **WHEN** o usuário aciona Concluir e confirma
- **THEN** continua no detalhe, o status passa a Concluída, as ações passam a Editar, Arquivar e Reabrir
- **AND** aparece o toast "Meta concluída"

#### Scenario: Arquivar cancelado no detalhe
- **GIVEN** o detalhe de um objetivo ativo
- **WHEN** o usuário aciona Arquivar e cancela a confirmação
- **THEN** nenhuma requisição é enviada e o status continua Ativo

#### Scenario: Clique duplo durante a ação
- **GIVEN** o usuário confirmou Concluir no detalhe
- **WHEN** clica de novo antes da resposta
- **THEN** apenas uma requisição de concluir é enviada

#### Scenario: Conflito ao concluir
- **GIVEN** o objetivo já foi concluído em outra aba
- **WHEN** o usuário conclui e a API responde 409 "Meta já concluída" com detail "A meta informada já está concluída."
- **THEN** a página mostra "A meta informada já está concluída." em alerta, sem toast de sucesso
- **AND** o objetivo é recarregado e aparece como Concluída

#### Scenario: Falha de servidor ao reabrir
- **WHEN** o usuário reabre e a API responde 500 sem mensagem utilizável
- **THEN** a página mostra "Não foi possível reabrir a meta." em alerta

### Requirement: Seletor de objetivos nos formulários
Os formulários de criar e editar tarefa, hábito e projeto MUST oferecer um seletor de vários objetivos, com busca pelo título. As opções MUST ser só os objetivos ativos do usuário. Os objetivos escolhidos MUST aparecer como chips removíveis e ser salvos junto com o item. Remover todos os chips e salvar MUST desvincular o item de todos os objetivos diretos.

#### Scenario: Vincular tarefa a um objetivo
- **GIVEN** o drawer de nova tarefa e um objetivo ativo "Passar na certificação"
- **WHEN** o usuário escolhe esse objetivo no seletor e salva
- **THEN** a tarefa é criada vinculada a "Passar na certificação"

#### Scenario: Desvincular hábito
- **GIVEN** o drawer de um hábito vinculado ao objetivo "Correr 10 km"
- **WHEN** o usuário remove o chip "Correr 10 km" e salva
- **THEN** o hábito é salvo sem esse objetivo

#### Scenario: Arquivado e concluído não são opções
- **GIVEN** o usuário tem os objetivos "A" ativo, "B" concluído e "C" arquivado
- **WHEN** abre o seletor no formulário de um projeto
- **THEN** só "A" aparece como opção

#### Scenario: Busca sem resultado
- **GIVEN** objetivos ativos "Correr 10 km" e "Ler 12 livros"
- **WHEN** o usuário busca "inglês" no seletor
- **THEN** nenhuma opção aparece e o seletor informa que não há objetivo com esse termo

#### Scenario: Usuário sem objetivos ativos
- **GIVEN** o usuário não tem objetivos ativos
- **WHEN** abre o seletor
- **THEN** o seletor informa "Nenhuma meta ativa" e oferece um link para a página de Metas

#### Scenario: Falha ao carregar opções
- **WHEN** a busca de objetivos ativos falha por erro de rede
- **THEN** o seletor mostra "Não foi possível carregar as metas." em alerta
- **AND** os chips já escolhidos continuam visíveis e o formulário continua podendo ser salvo

#### Scenario: API recusa objetivo que deixou de estar ativo
- **GIVEN** o usuário escolheu o objetivo "A", que foi arquivado em outra aba antes de salvar
- **WHEN** salva e a API responde 409 "Meta não está ativa" com detail "Só é possível vincular a uma meta ativa."
- **THEN** o formulário continua aberto com os dados e mostra "Só é possível vincular a uma meta ativa."

### Requirement: Objetivo já vinculado que deixou de estar ativo
Um item já vinculado a um objetivo concluído ou arquivado MUST mostrar esse objetivo como chip selecionado, com o status escrito, sem que ele apareça nas opções. Salvar o formulário sem remover o chip MUST manter o vínculo. Remover o chip MUST desvinculá-lo, e ele MUST NOT poder ser escolhido de novo enquanto não estiver ativo.

#### Scenario: Chip de objetivo concluído
- **GIVEN** uma tarefa vinculada ao objetivo "Perder 5 kg", já concluído
- **WHEN** o usuário abre o drawer da tarefa
- **THEN** o seletor mostra o chip "Perder 5 kg" com o status Concluída
- **AND** "Perder 5 kg" não aparece nas opções

#### Scenario: Salvar outra alteração mantém o vínculo
- **GIVEN** uma tarefa vinculada a um objetivo arquivado
- **WHEN** o usuário altera só o título e salva
- **THEN** a tarefa continua vinculada ao objetivo arquivado

### Requirement: Seletor ausente em subtarefa
O formulário de uma subtarefa MUST NOT oferecer o seletor de objetivos, porque subtarefa não pode ser vinculada a objetivo. Salvar uma subtarefa MUST NOT enviar objetivos.

#### Scenario: Drawer de subtarefa
- **GIVEN** uma tarefa que é subtarefa de outra
- **WHEN** o usuário abre o drawer dela
- **THEN** o seletor de objetivos não aparece

#### Scenario: Salvar subtarefa
- **GIVEN** o drawer de uma subtarefa
- **WHEN** o usuário altera o título e salva
- **THEN** a requisição não leva objetivos e a subtarefa é salva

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

### Requirement: Período do gráfico de evolução
O eixo de tempo MUST ir do primeiro ponto até hoje em BRT para objetivo ativo, e até a data mais tarde entre o encerramento e o último ponto para objetivo encerrado. Em objetivo encerrado, o gráfico MUST marcar o dia do encerramento (conclusão, ou arquivamento quando não houver conclusão) com texto acessível.

#### Scenario: Ativo vai até hoje
- **GIVEN** hoje é 24/11/2026 em BRT e o último ponto de um objetivo ativo é 10/11
- **WHEN** o detalhe é renderizado
- **THEN** o eixo termina em 24/11 com a linha horizontal desde 10/11

#### Scenario: Encerrado termina no encerramento
- **GIVEN** um objetivo concluído em 12/11, com último ponto em 10/11, visto em 24/11
- **WHEN** o detalhe é renderizado
- **THEN** o eixo termina em 12/11 e há um marcador "Concluída em 12 nov"

#### Scenario: Ponto depois do encerramento
- **GIVEN** um objetivo concluído em 12/11 com um ponto em 15/11
- **WHEN** o detalhe é renderizado
- **THEN** o eixo termina em 15/11 e o marcador continua em 12/11

#### Scenario: Virada de mês
- **GIVEN** pontos em 30/11 e 01/12
- **WHEN** o detalhe é renderizado
- **THEN** os rótulos de data mostram 30/11 e 01/12 na ordem certa

### Requirement: Estados da seção de evolução
A seção de evolução MUST ter estados próprios, sem afetar o resto do detalhe: placeholder enquanto carrega; alerta "Não foi possível carregar a evolução." com ação "Tentar de novo" quando a busca falha; e, quando não há pontos nem `antesDoHistorico`, a seção MUST NOT aparecer. Com só `antesDoHistorico`, MUST mostrar o texto do total sem gráfico.

#### Scenario: Falha ao carregar a evolução
- **GIVEN** o objetivo e os itens carregam, mas a evolução responde 500
- **WHEN** o usuário abre o detalhe
- **THEN** a seção mostra "Não foi possível carregar a evolução." e "Tentar de novo"
- **AND** o cabeçalho, a barra e os itens continuam visíveis

#### Scenario: Tentar de novo
- **GIVEN** a seção em erro
- **WHEN** o usuário aciona "Tentar de novo" e a API responde 200
- **THEN** o gráfico aparece no lugar do alerta

#### Scenario: Sem nada para mostrar
- **GIVEN** a evolução vem com `pontos` vazio e `antesDoHistorico` 0
- **WHEN** o detalhe é renderizado
- **THEN** não há seção "Evolução"

#### Scenario: Só antes do histórico
- **GIVEN** a evolução vem com `pontos` vazio e `antesDoHistorico` 90
- **WHEN** o detalhe é renderizado
- **THEN** a seção mostra 1h 30min antes do histórico e nenhum gráfico

#### Scenario: Resposta inválida
- **WHEN** a evolução responde HTML do proxy ou JSON malformado
- **THEN** a seção mostra "Não foi possível carregar a evolução."

### Requirement: Gráfico de evolução acessível
O gráfico MUST ser acompanhado de uma alternativa textual para leitor de tela que liste cada dia com os minutos do dia e o acumulado, e MUST NOT depender só de cor para indicar o marcador de encerramento.

#### Scenario: Leitor de tela
- **GIVEN** um objetivo com três pontos de evolução
- **WHEN** o detalhe é lido por leitor de tela
- **THEN** há uma tabela com três linhas, cada uma com data, minutos no dia e acumulado

### Requirement: Nome do módulo nas telas
A web, o Android, a ajuda e as mensagens de erro MUST chamar o módulo de "Meta" ou "Metas", com os status no feminino ("Ativa", "Concluída", "Arquivada"). Nenhum texto visível desse módulo MUST usar "objetivo". A palavra "meta" MUST NOT nomear o valor diário de um hábito, que é "alvo".

#### Scenario: Seletor no Android
- **WHEN** o usuário abre o formulário de hábito no Android
- **THEN** o seletor aparece como "Metas", e sem opções mostra "Nenhuma meta ativa. Crie no site."

#### Scenario: Ajuda
- **WHEN** o usuário abre a ajuda da página de metas
- **THEN** a seção se chama "Metas" e não usa "objetivo"

#### Scenario: Busca pelo nome antigo na ajuda
- **WHEN** o usuário busca "objetivo" na ajuda
- **THEN** a seção Metas aparece no resultado

### Requirement: Endereços antigos de objetivos
Abrir uma tela em `/objetivos` ou em qualquer endereço abaixo dela MUST levar ao endereço equivalente em `/metas`, com o mesmo id e a mesma query. O endereço antigo MUST NOT ficar no histórico de navegação. Chamadas da API em `/objetivos` MUST continuar respondendo como antes.

#### Scenario: Detalhe por link antigo
- **WHEN** o usuário abre `/objetivos/abc/editar`
- **THEN** vê o drawer de edição daquela meta em `/metas/abc/editar`

#### Scenario: Filtros mantidos
- **WHEN** o usuário abre `/objetivos?visao=encerrados&page=1`
- **THEN** vai para `/metas?visao=encerrados&page=1`, na visão Encerradas, segunda página

#### Scenario: Voltar não prende
- **GIVEN** o usuário estava em `/tarefas` e abriu um link `/objetivos`
- **WHEN** aciona Voltar no navegador
- **THEN** retorna a `/tarefas`

#### Scenario: Sem sessão
- **GIVEN** o usuário não está logado
- **WHEN** abre `/objetivos/abc` e faz login
- **THEN** chega ao detalhe em `/metas/abc`

#### Scenario: API no mesmo caminho
- **WHEN** um cliente chama `GET /objetivos` pedindo JSON
- **THEN** recebe a lista paginada, sem redirecionamento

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
