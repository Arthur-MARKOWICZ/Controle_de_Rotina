# teste-ponta-a-ponta Specification

## Purpose
Verificar no CI, com a stack real, o fluxo principal e o proxy da API.

## Requirements

### Requirement: Fluxo principal é verificado com a stack real
Em cada PR para a `main`, o CI SHALL subir a stack do compose e percorrer cadastrar, gerar plano, aprovar e concluir pelo navegador, em menos de 5 minutos.

#### Scenario: Fluxo completo
- **WHEN** um usuário novo se cadastra, cria uma tarefa, gera o plano, aprova e conclui um bloco
- **THEN** cada passo aparece concluído na tela e o job passa

#### Scenario: Backend não fica saudável
- **WHEN** a stack não fica pronta dentro do prazo
- **THEN** o job falha e publica os logs dos containers

### Requirement: Todo prefixo da API passa pelo proxy
O CI SHALL falhar quando um prefixo presente em `contract/openapi.json` não for encaminhado ao backend pelo Nginx do frontend.

#### Scenario: Prefixos cobertos
- **WHEN** cada prefixo do contrato é pedido com `Accept: application/json`
- **THEN** nenhuma resposta é HTML

#### Scenario: Prefixo ausente
- **WHEN** um prefixo do contrato não tem `location` no Nginx
- **THEN** o job falha citando o prefixo
