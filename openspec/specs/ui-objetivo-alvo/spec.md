# ui-objetivo-alvo Specification

## Purpose

Mostra nas telas de metas o alvo, o avanço e o ritmo, e permite lançar, corrigir e remover avanços com clareza de onde vem o número.

## Requirements

### Requirement: Alvo no formulário da meta
O formulário de criar e editar meta MUST oferecer um alvo opcional com valor e fonte: "Lançar à mão", com unidade, ou "Somar de um hábito", com a escolha entre os hábitos de métrica do usuário. Com hábito, a unidade MUST aparecer como texto, vinda dele. Dados inválidos MUST ser apontados no campo, sem chamar a API. Remover o alvo MUST avisar que os lançamentos ficam guardados.

#### Scenario: Alvo à mão
- **WHEN** o usuário informa 12 e "livros" e salva
- **THEN** a meta aparece com "0 de 12 livros"

#### Scenario: Valor sem unidade
- **WHEN** o usuário informa 12, deixa a unidade vazia e salva
- **THEN** o formulário mostra erro na unidade e nenhuma requisição é enviada

#### Scenario: Valor não inteiro ou zero
- **WHEN** o usuário informa 0 ou 1,5 e salva
- **THEN** o formulário mostra erro no valor e nenhuma requisição é enviada

#### Scenario: Sem hábito de métrica
- **GIVEN** o usuário só tem hábitos de tempo
- **WHEN** escolhe "Somar de um hábito"
- **THEN** o formulário informa que não há hábito por quantidade e oferece um link para criar um

### Requirement: Avanço no lugar dos minutos
Com alvo, o card e o detalhe MUST mostrar o avanço no formato "5 de 12 livros", com barra de progresso no percentual do alvo, no lugar do progresso em minutos. A barra MUST ser anunciada com o mesmo texto e o título da meta. O avanço acima do alvo MUST aparecer sem corte, com a barra cheia.

#### Scenario: Card com alvo
- **GIVEN** uma meta com avanço 5 de 12 livros
- **WHEN** a lista é renderizada
- **THEN** o card mostra "5 de 12 livros" e a barra em 41%
- **AND** não mostra o progresso em minutos

#### Scenario: Acima do alvo
- **GIVEN** uma meta com avanço 13 de 12 livros
- **WHEN** a lista é renderizada
- **THEN** o card mostra "13 de 12 livros" com a barra em 100%, e a meta continua em Ativas

#### Scenario: Sem avanço
- **GIVEN** uma meta com alvo e nenhum avanço
- **WHEN** o detalhe abre
- **THEN** mostra "0 de 12 livros" com a barra vazia, e não o convite para vincular itens

### Requirement: Ritmo em texto
Quando a API devolver o ritmo, o card e o detalhe de meta ativa MUST mostrar o esperado até hoje e a situação em texto: "No ritmo" ou "Atrasada". A situação MUST NOT depender só de cor. Sem ritmo, MUST NOT aparecer nenhum texto sobre ele.

#### Scenario: Atrasada
- **GIVEN** uma meta com avanço 5, esperado 6 e situação atrasada
- **WHEN** o card é renderizado
- **THEN** mostra "Atrasada" e "esperado até hoje: 6 livros"

#### Scenario: No ritmo
- **GIVEN** uma meta com avanço 5, esperado 5 e situação no ritmo
- **WHEN** o detalhe abre
- **THEN** mostra "No ritmo" e "esperado até hoje: 5 livros"

#### Scenario: Sem início
- **GIVEN** uma meta com alvo e prazo, sem início
- **WHEN** o card é renderizado
- **THEN** mostra o avanço e não mostra "No ritmo" nem "Atrasada"

#### Scenario: Meta encerrada
- **GIVEN** uma meta concluída com avanço 10 de 12
- **WHEN** a visão Encerradas é renderizada
- **THEN** o card mostra "10 de 12 livros" sem texto de ritmo

### Requirement: Lançar avanço no detalhe
O detalhe de meta ativa com alvo à mão MUST permitir lançar um avanço com valor e data, com hoje como padrão. Após sucesso, avanço, ritmo, evolução e lista MUST refletir o lançamento, e um toast MUST confirmar "Avanço lançado". Enquanto envia, um segundo acionamento MUST NOT gerar outro lançamento. Tentar de novo após falha MUST reenviar o mesmo lançamento.

#### Scenario: Lançar
- **GIVEN** uma meta em "4 de 12 livros"
- **WHEN** o usuário lança 1 com a data de hoje
- **THEN** a página mostra "5 de 12 livros" e o toast "Avanço lançado"

#### Scenario: Clique duplo
- **WHEN** o usuário aciona Lançar duas vezes seguidas
- **THEN** só um lançamento é criado

#### Scenario: Falha de rede e nova tentativa
- **GIVEN** o lançamento foi gravado, mas a resposta se perdeu
- **WHEN** o usuário tenta de novo com os mesmos dados
- **THEN** o avanço sobe uma única vez

#### Scenario: Data fora do período
- **GIVEN** uma meta com início em 01/02
- **WHEN** o usuário informa 31/01
- **THEN** a página mostra erro na data, mantém o valor preenchido e nada é enviado

### Requirement: Corrigir e remover no detalhe
O detalhe MUST listar os lançamentos, do mais recente ao mais antigo, com data e valor, e permitir corrigir e remover cada um em meta ativa. Remover MUST pedir confirmação. Lançamento fora do período MUST ter esse aviso em texto. Falha MUST mostrar a mensagem da API sem alterar a lista.

#### Scenario: Corrigir
- **WHEN** o usuário corrige um lançamento de 2 para 1
- **THEN** a lista mostra 1 e o avanço diminui 1

#### Scenario: Cancelar remoção
- **WHEN** o usuário aciona Remover e cancela
- **THEN** nenhuma requisição é enviada

#### Scenario: Meta encerrada
- **GIVEN** uma meta concluída com lançamentos
- **WHEN** o usuário abre o detalhe
- **THEN** vê a lista sem as ações de lançar, corrigir e remover

#### Scenario: Encerrada em outra aba
- **WHEN** o usuário lança e a API responde 409 "Meta não está ativa"
- **THEN** a página mostra a mensagem em alerta, recarrega a meta e o avanço não muda

### Requirement: Origem do avanço por hábito
Com fonte em hábito, o detalhe MUST mostrar "Somado do hábito" com o título e o link dele, e MUST NOT oferecer lançamento manual.

#### Scenario: Meta somada de hábito
- **GIVEN** a meta "Correr 500 km" somada do hábito "Correr"
- **WHEN** o usuário abre o detalhe
- **THEN** vê "Somado do hábito Correr", com link, e nenhum formulário de lançamento

#### Scenario: Hábito excluído
- **GIVEN** o hábito fonte foi excluído
- **WHEN** o usuário abre o detalhe
- **THEN** vê o avanço e o título do hábito, sem link

### Requirement: Evolução na unidade do alvo na tela
Com alvo, a seção Evolução MUST mostrar o acumulado na unidade do alvo, no gráfico, no total em texto e na tabela para leitor de tela, no lugar dos minutos. Sem pontos, a seção MUST NOT aparecer.

#### Scenario: Gráfico em livros
- **GIVEN** uma meta de 12 livros com acumulado 1 em 10/01 e 3 em 20/01
- **WHEN** o usuário abre o detalhe
- **THEN** o total em texto é "3 livros" e o gráfico sobe em 10/01 e 20/01

#### Scenario: Leitor de tela
- **WHEN** o mesmo detalhe é lido por leitor de tela
- **THEN** há uma tabela com duas linhas, com data, valor no dia e acumulado em livros
