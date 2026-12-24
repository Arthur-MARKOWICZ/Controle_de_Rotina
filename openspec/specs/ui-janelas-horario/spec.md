# ui-janelas-horario Specification

## Purpose
Tela web para configurar as janelas e a exibição do horário dos blocos na web e no app Android.

## Requirements

### Requirement: Configurar janelas na web
A página de capacidade MUST permitir adicionar, editar, remover e salvar janelas por dia da semana, informando que sem janelas o plano não tem horários.

#### Scenario: Salvar
- **WHEN** o usuário adiciona 19:00–22:00 na segunda e salva
- **THEN** a janela aparece salva

#### Scenario: Janela inválida ou erro da API
- **WHEN** o fim não é depois do início, há sobreposição, ou a API responde 400 ou 500
- **THEN** a tela mostra a mensagem, mantém o que foi digitado e, no erro local, não chama a API

### Requirement: Mostrar o horário dos blocos
O plano do dia e o calendário na web e a tela Hoje do Android MUST mostrar o horário de início dos blocos que o têm, e o aviso "Não coube na janela", em texto, nos que ficaram fora.

#### Scenario: Com horário
- **GIVEN** um bloco às 19:00
- **THEN** as três telas mostram "19:00"

#### Scenario: Sem horário
- **GIVEN** um usuário sem janelas
- **THEN** as telas ficam como antes, sem horário nem aviso

### Requirement: Dividir pela web
No rascunho, bloco com `podeDividir` MUST oferecer o botão "Dividir".

#### Scenario: Divisão
- **WHEN** o usuário clica em "Dividir"
- **THEN** o plano mostra as partes com seus horários

#### Scenario: Falha
- **WHEN** a API responde 409 ou 500
- **THEN** a mensagem aparece e o plano mostrado não muda

### Requirement: Explicar a capacidade reduzida pelas janelas
Quando `minutosForaDasJanelas` for maior que zero, o plano do dia e o calendário MUST dizer, em texto, quanto da capacidade declarada ficou fora das janelas.

#### Scenario: Aviso
- **GIVEN** 4h declaradas e 3h de janela
- **THEN** a tela informa que 1h ficou fora das janelas
