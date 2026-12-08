# ui-habito-dias-semana Specification

## Purpose

Definir como o formulário web de hábito deixa o usuário escolher os dias da semana, com atalhos para os conjuntos comuns além dos chips individuais.

## Requirements

### Requirement: Atalhos de conjunto de dias
O formulário de hábito (criar e editar) MUST mostrar, acima dos chips, os botões "Todos os dias" (Seg–Dom), "Dias úteis" (Seg–Sex) e "Fins de semana" (Sáb, Dom), cada um com o intervalo escrito, e o botão "Limpar". Cada atalho MUST substituir os dias selecionados pelo seu conjunto.

#### Scenario: Todos os dias
- **WHEN** o usuário clica em "Todos os dias"
- **THEN** os 7 chips ficam marcados e salvar envia os 7 dias

#### Scenario: Atalho substitui, não soma
- **GIVEN** "Fins de semana" ativo
- **WHEN** o usuário clica em "Dias úteis"
- **THEN** ficam marcados apenas Seg a Sex

#### Scenario: Clicar no atalho ativo não desmarca
- **GIVEN** "Todos os dias" ativo
- **WHEN** o usuário clica de novo em "Todos os dias"
- **THEN** os 7 dias continuam marcados

#### Scenario: Limpar
- **GIVEN** dias selecionados
- **WHEN** o usuário clica em "Limpar"
- **THEN** nenhum dia fica marcado

### Requirement: Estado ativo do atalho
Cada atalho MUST expor `aria-pressed` verdadeiro somente quando o conjunto selecionado for exatamente o dele, refletindo também mudanças feitas nos chips.

#### Scenario: Desmarcar um chip desativa o atalho
- **GIVEN** "Todos os dias" ativo
- **WHEN** o usuário desmarca Sáb
- **THEN** "Todos os dias" deixa de estar ativo e nenhum outro atalho fica ativo

#### Scenario: Marcar à mão o conjunto exato
- **WHEN** o usuário marca à mão Seg, Ter, Qua, Qui e Sex
- **THEN** "Dias úteis" aparece ativo

### Requirement: Atalhos bloqueados em hábito excluído
Em hábito excluído os atalhos e o Limpar MUST ficar desabilitados e os dias MUST permanecer como estavam.

#### Scenario: Hábito excluído
- **GIVEN** um hábito excluído aberto
- **WHEN** o usuário tenta usar um atalho
- **THEN** o botão está desabilitado e os dias não mudam

### Requirement: Pelo menos um dia na validação
Em criação o formulário MUST começar sem dias. Salvar sem nenhum dia MUST mostrar uma mensagem que começa com "Selecione pelo menos um dia da semana." e indica os atalhos, e MUST NOT chamar a API.

#### Scenario: Salvar sem dias
- **GIVEN** formulário de novo hábito sem dias, ou após "Limpar"
- **WHEN** o usuário salva
- **THEN** a mensagem aparece e nenhuma chamada à API é feita
