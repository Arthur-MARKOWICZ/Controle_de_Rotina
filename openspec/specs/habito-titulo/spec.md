# habito-titulo Specification

## Purpose

Define que o título de um hábito pode ser alterado livremente pelo usuário, desde que não repita o título de outro hábito dele.

## Requirements


### Requirement: Título do hábito é editável
O sistema MUST permitir alterar o `titulo` de um hábito do usuário a qualquer momento (ativo ou pausado, por tempo ou por quantidade), mantendo os demais dados do hábito inalterados.

#### Scenario: Renomear para título livre
- **GIVEN** um hábito "Ler" do usuário e nenhum outro com o título "Ler 20 páginas"
- **WHEN** o usuário atualiza o título para "Ler 20 páginas"
- **THEN** o hábito passa a expor o novo título
- **AND** duração, dias, histórico e vínculos permanecem os mesmos

#### Scenario: Reenviar o próprio título
- **GIVEN** um hábito "Ler"
- **WHEN** o usuário atualiza o título para "Ler" ou "  ler "
- **THEN** a operação é aceita e o hábito não conflita consigo mesmo

### Requirement: Título único por usuário
O sistema MUST rejeitar com 409 criar ou atualizar um hábito para um título igual (sem diferenciar maiúsculas/minúsculas, ignorando espaços nas pontas) ao de outro hábito não excluído do mesmo usuário. A resposta MUST trazer `title` "Hábito já existe" e a propriedade `titulo`; o estado do hábito MUST NOT mudar.

#### Scenario: Renomear para título de outro hábito
- **GIVEN** os hábitos "Ler" e "Correr" do usuário
- **WHEN** ele atualiza "Correr" para "ler"
- **THEN** a API responde 409 com `titulo` "ler"
- **AND** "Correr" continua com o título anterior

#### Scenario: Criar com título já usado
- **GIVEN** o hábito "Ler" do usuário
- **WHEN** ele cria outro hábito com título "LER"
- **THEN** a API responde 409 e nenhum hábito é criado

#### Scenario: Hábito pausado conta
- **GIVEN** o hábito "Ler" pausado
- **WHEN** o usuário renomeia outro hábito para "Ler"
- **THEN** a API responde 409

#### Scenario: Hábito excluído não conta
- **GIVEN** o hábito "Ler" excluído (soft delete)
- **WHEN** o usuário cria ou renomeia outro hábito para "Ler"
- **THEN** a operação é aceita

#### Scenario: Título de outro usuário não conta
- **GIVEN** o usuário B com um hábito "Ler"
- **WHEN** o usuário A cria ou renomeia um hábito para "Ler"
- **THEN** a operação é aceita

#### Scenario: Atualização sem título
- **GIVEN** um hábito com título repetido por dado antigo
- **WHEN** o usuário atualiza só a descrição (sem enviar `titulo`)
- **THEN** a operação é aceita

### Requirement: Erro de título duplicado na tela
A página do hábito (seção "Como medir") e o formulário de criação MUST mostrar a mensagem do 409, manter o formulário aberto com o valor digitado e MUST NOT alterar o título exibido do hábito.

#### Scenario: Salvar título duplicado na página
- **GIVEN** a seção "Como medir" em edição com o título trocado para o de outro hábito
- **WHEN** o usuário salva e a API responde 409
- **THEN** a mensagem de erro aparece, a seção continua aberta com o texto digitado
- **AND** o cabeçalho da página continua com o título anterior
