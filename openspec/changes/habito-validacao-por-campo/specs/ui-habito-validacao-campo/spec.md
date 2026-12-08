# Spec Delta

## Purpose
Definir como o formulário web de hábito mostra, anuncia e limpa os erros de validação por campo, separando-os dos erros que vêm do servidor.

## ADDED Requirements

### Requirement: Mensagem de erro junto de cada campo
Ao salvar com dados inválidos, o formulário de hábito (criar e editar) MUST mostrar, abaixo de cada campo inválido, a mensagem desse campo, e MUST marcar o campo com `aria-invalid="true"` e `aria-describedby` apontando para a mensagem. Campos válidos MUST NOT mostrar mensagem nem `aria-invalid`. A API MUST NOT ser chamada enquanto houver erro.

#### Scenario: Vários erros ao mesmo tempo
- **GIVEN** título vazio, duração 20 e nenhum dia marcado
- **WHEN** o usuário salva
- **THEN** o título mostra "Informe o título.", a duração mostra a mensagem de múltiplo de 15, os dias mostram "Selecione pelo menos um dia da semana." e a API não é chamada

#### Scenario: Salvar válido
- **GIVEN** todos os campos válidos
- **WHEN** o usuário salva
- **THEN** nenhuma mensagem de campo aparece e a API é chamada

#### Scenario: Tipo muda quais campos validam
- **GIVEN** o tipo "Por quantidade" com unidade e meta vazias
- **WHEN** o usuário salva
- **THEN** unidade e meta mostram erro e a duração não é validada

### Requirement: Resumo de erros no topo do drawer
Quando houver erro de validação, o drawer MUST mostrar no topo, fixo ao rolar, um resumo com o texto "N campos precisam de atenção" (singular para um) e um item por campo inválido, na ordem do formulário. Acionar um item MUST levar o foco ao campo correspondente. O resumo MUST ter `role="alert"`; a mensagem de cada campo MUST NOT repetir o anúncio.

#### Scenario: Resumo lista os erros
- **GIVEN** título vazio e nenhum dia
- **WHEN** o usuário salva
- **THEN** o topo mostra "2 campos precisam de atenção" com os itens "Título" e "Dias da semana"

#### Scenario: Acionar um item do resumo
- **GIVEN** o resumo visível com o item "Dias da semana"
- **WHEN** o usuário aciona o item
- **THEN** o foco vai para o primeiro controle de dias

#### Scenario: Resumo some com o último erro
- **GIVEN** o resumo com um único item
- **WHEN** o usuário corrige esse campo
- **THEN** o resumo desaparece

### Requirement: Foco no primeiro campo inválido
No salvamento inválido o foco MUST ir ao primeiro campo com erro, na ordem do formulário, e esse campo MUST ficar visível.

#### Scenario: Título vazio e nenhum dia
- **WHEN** o usuário salva
- **THEN** o foco está no título

### Requirement: Erro some ao corrigir o campo
A mensagem, o `aria-invalid` e o item do resumo de um campo MUST ser removidos assim que o usuário o edita; os demais erros MUST permanecer.

#### Scenario: Corrigir um só
- **GIVEN** erros em título e duração
- **WHEN** o usuário digita um título
- **THEN** o erro do título e seu item no resumo somem e o da duração continua

### Requirement: Alerta final só para erro do servidor
O alerta no fim do drawer MUST mostrar apenas falhas de servidor ou de rede, e MUST NOT mostrar erro de validação de campo. Erro de servidor MUST NOT marcar nenhum campo.

#### Scenario: Servidor devolve 409
- **GIVEN** formulário válido
- **WHEN** a API responde 409
- **THEN** o alerta do fim mostra a mensagem do servidor e nenhum campo fica com erro
