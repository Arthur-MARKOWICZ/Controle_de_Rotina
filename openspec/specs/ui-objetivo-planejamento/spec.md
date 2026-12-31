# ui-objetivo-planejamento Specification

## Purpose

Ajuda a pessoa a montar as metas do ano em três passos curtos, sem preencher um formulário por meta e sem perder o que já escreveu.

## Requirements

### Requirement: Entrada do planejamento do ano
A página de metas MUST oferecer "Planejar o ano", que leva a `/metas/planejar`, ao lado de "Nova meta", que continua abrindo o formulário simples. O fluxo MUST ter três passos identificados ("Metas", "Período" e "Hábitos") e um ano, que começa no ano atual de janeiro a outubro e no seguinte em novembro e dezembro, e pode ser trocado.

#### Scenario: Abrir em dezembro
- **GIVEN** hoje é 31/12/2026 em BRT
- **WHEN** o usuário aciona "Planejar o ano"
- **THEN** abre o passo 1 com o ano 2027

#### Scenario: Abrir em janeiro
- **GIVEN** hoje é 02/01/2027 em BRT
- **WHEN** o usuário aciona "Planejar o ano"
- **THEN** abre o passo 1 com o ano 2027

#### Scenario: Formulário simples
- **WHEN** o usuário aciona "Nova meta"
- **THEN** abre o formulário de uma meta, como antes

### Requirement: Passo 1, metas em lista
O passo 1 MUST permitir escrever até 20 metas, uma por linha, com nome obrigatório e, se a pessoa quiser, valor e unidade do alvo. Enter no nome MUST abrir a linha seguinte. Linhas totalmente vazias MUST ser ignoradas. Linha com alvo e sem nome, ou com valor e sem unidade, MUST ser apontada no campo.

#### Scenario: Só nomes
- **WHEN** o usuário escreve "Ler mais", tecla Enter e escreve "Correr"
- **THEN** há duas metas na lista e nenhum erro

#### Scenario: Com alvo
- **WHEN** o usuário preenche "Ler mais", 12 e "livros"
- **THEN** a meta segue com esse alvo para os próximos passos

#### Scenario: Alvo sem nome
- **WHEN** o usuário preenche só 12 e "livros" e tenta avançar
- **THEN** o nome da linha mostra erro e o fluxo não avança

#### Scenario: Nenhuma meta
- **WHEN** todas as linhas estão vazias e o usuário tenta avançar ou criar
- **THEN** a página pede ao menos uma meta e nenhuma requisição é enviada

### Requirement: Criar a partir de qualquer passo
Todos os passos MUST oferecer a criação das metas, com a quantidade no botão. As metas não ajustadas MUST ser criadas com o ano inteiro como período e sem hábito. O passo 1 MUST informar esse período padrão. Após sucesso, a página MUST ir para a lista filtrada pelo ano e confirmar a quantidade criada.

#### Scenario: Criar no passo 1
- **GIVEN** três metas escritas no passo 1 com o ano 2027
- **WHEN** o usuário aciona "Criar 3 metas"
- **THEN** as três são criadas de 01/01/2027 a 31/12/2027
- **AND** a lista abre no ano 2027 com o toast "3 metas criadas"

#### Scenario: Clique duplo
- **WHEN** o usuário aciona criar duas vezes seguidas
- **THEN** as metas são criadas uma única vez

### Requirement: Passo 2, período na linha do ano
O passo 2 MUST mostrar, para cada meta, os 12 meses do ano para marcar o mês inicial e o final, e a opção "Sem período". O período MUST ir do primeiro dia do mês inicial ao último do final e aparecer em texto. Mês final já encerrado MUST NOT poder ser escolhido.

#### Scenario: Escolher de março a agosto
- **WHEN** o usuário marca março e depois agosto em 2027
- **THEN** a página mostra "De março a agosto de 2027"
- **AND** a meta é criada de 01/03/2027 a 31/08/2027

#### Scenario: Um mês só
- **WHEN** o usuário marca fevereiro duas vezes em 2028
- **THEN** o período vai de 01/02/2028 a 29/02/2028

#### Scenario: Marcar de trás para frente
- **WHEN** o usuário marca agosto e depois março
- **THEN** o período é de março a agosto

#### Scenario: Meses que já passaram
- **GIVEN** hoje é 15/05/2027 e o ano é 2027
- **WHEN** o usuário marca janeiro como início
- **THEN** pode marcar de maio a dezembro como fim, mas não de janeiro a abril

### Requirement: Meses no celular e no teclado
Os 12 meses MUST ficar todos visíveis sem rolagem horizontal em 360 px de largura, com alvos de toque de pelo menos 44 px. Cada mês MUST poder ser alcançado e marcado só pelo teclado, com foco visível, nome completo e estado anunciados a leitores de tela. O intervalo marcado MUST NOT depender só de cor.

#### Scenario: Celular estreito
- **WHEN** o passo 2 é aberto em 360 px de largura
- **THEN** os 12 meses aparecem quebrados em linhas, sem rolagem horizontal

#### Scenario: Só teclado
- **WHEN** o usuário chega aos meses com Tab, move com as setas e marca com Enter ou Espaço
- **THEN** o período é definido sem usar o mouse

#### Scenario: Leitor de tela
- **GIVEN** o período de março a agosto
- **WHEN** o foco está em abril
- **THEN** o leitor anuncia "abril" e que está no período

### Requirement: Passo 3, hábito da semana
O passo 3 MUST permitir, para cada meta, não usar hábito, vincular um hábito ativo existente ou criar um novo com título, forma de medir e dias da semana. Quando a meta tem alvo e o hábito é de métrica, MUST oferecer "Somar do hábito", já marcado se as unidades forem iguais e desmarcado se forem diferentes. Ao marcar, MUST informar que vale a unidade do hábito.

#### Scenario: Hábito existente
- **WHEN** o usuário escolhe o hábito "Ler" para a meta "Ler mais" e cria
- **THEN** a meta nasce vinculada a "Ler"

#### Scenario: Unidades iguais
- **GIVEN** a meta com alvo de 500 km
- **WHEN** o usuário cria um hábito por quantidade em "km"
- **THEN** "Somar do hábito" aparece marcado

#### Scenario: Unidades diferentes
- **GIVEN** a meta com alvo de 12 livros
- **WHEN** o usuário escolhe um hábito em páginas
- **THEN** "Somar do hábito" aparece desmarcado e o alvo continua à mão, em livros

#### Scenario: Hábito novo incompleto
- **WHEN** o usuário começa um hábito novo sem escolher dias e tenta criar
- **THEN** o campo de dias mostra erro e nenhuma requisição é enviada

#### Scenario: Falha ao carregar os hábitos
- **WHEN** a lista de hábitos não carrega
- **THEN** o passo mostra o alerta com "Tentar de novo" e ainda permite criar hábito novo ou seguir sem hábito

### Requirement: Nada se perde no caminho
Avançar, voltar e trocar de ano MUST manter o que foi preenchido em todos os passos. Se a criação falhar, os dados MUST continuar na tela, com a mensagem da API junto da meta que falhou. Sair com dados preenchidos MUST pedir confirmação.

#### Scenario: Voltar ao passo 1
- **GIVEN** períodos e hábitos definidos para duas metas
- **WHEN** o usuário volta ao passo 1, muda um nome e avança
- **THEN** os períodos e hábitos continuam nas mesmas metas

#### Scenario: Remover uma linha
- **GIVEN** três metas com períodos diferentes
- **WHEN** o usuário remove a segunda no passo 1
- **THEN** a terceira mantém o próprio período

#### Scenario: Erro em uma meta
- **WHEN** a API recusa a segunda meta porque o hábito já existe
- **THEN** a página abre o passo 3 com a mensagem na segunda meta
- **AND** todos os dados continuam preenchidos e nada foi criado

#### Scenario: Sem conexão
- **WHEN** a criação falha por erro de rede e o usuário tenta de novo
- **THEN** as metas são criadas uma única vez, mesmo que a primeira tentativa tenha sido gravada

#### Scenario: Mudar dados depois de perder a resposta
- **GIVEN** um envio que foi gravado, mas cuja resposta se perdeu
- **WHEN** o usuário muda nome, período, ano, hábito ou remove uma meta e tenta de novo
- **THEN** a página avisa que as metas já haviam sido gravadas com os dados anteriores e oferece ver a lista
- **AND** nada é reenviado nem duplicado

#### Scenario: Lote em conflito
- **WHEN** a API responde 409 "Lote em conflito"
- **THEN** a página explica que parte das metas já existe e que nada novo foi criado, e oferece ver a lista

#### Scenario: Sair com dados
- **WHEN** o usuário clica em outro item do menu com metas preenchidas
- **THEN** aparece a confirmação de descarte, e continuar mantém os dados
