# ui-pagina-detalhe Specification

## Purpose
Padronizar o cabeçalho das páginas de detalhe de projeto, objetivo e hábito, para que voltar, título, status e ações fiquem sempre no mesmo lugar.

## Requirements

### Requirement: Cabeçalho único de detalhe
As páginas de projeto, objetivo e hábito MUST usar o mesmo cabeçalho: link "Voltar" para a lista no topo, cartão de destaque com título, badge de status, a métrica-chave da entidade (projeto: tarefas abertas; objetivo: avanço do alvo ou, sem alvo, percentual cumprido; hábito: sequência atual e melhor) e as ações (uma principal e as demais no menu ⋯). O badge MUST ficar na mesma posição nas três páginas.

#### Scenario: Projeto
- **WHEN** a página do projeto abre
- **THEN** o cartão mostra título, badge, "N tarefas abertas" e a ação "Ver tarefas"

#### Scenario: Objetivo
- **WHEN** a página do objetivo abre
- **THEN** o cartão mostra título, badge, prazo e o avanço do alvo ("5 de 12 livros") ou, sem alvo, o percentual cumprido

#### Scenario: Hábito
- **WHEN** a página do hábito abre
- **THEN** o cartão mostra título, badge e "Sequência N · Melhor M"

#### Scenario: Entidade excluída ou arquivada
- **WHEN** a entidade está arquivada ou excluída
- **THEN** o badge mostra o estado e as ações destrutivas não aparecem

#### Scenario: Métrica indisponível
- **WHEN** a métrica da entidade não pôde ser calculada
- **THEN** o cartão omite a métrica e mantém título, badge e ações

#### Scenario: Erro ao carregar
- **WHEN** a entidade não carrega
- **THEN** a página mostra o alerta com "Tentar de novo" e o link "Voltar", sem o cartão
