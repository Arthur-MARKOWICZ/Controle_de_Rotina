# ui-resumo-email Specification

## Purpose

Permite ao usuário ligar e desligar o resumo diário por e-mail na tela de conta do perfil.

## Requirements

### Requirement: Controle na tela de conta
A tela de conta SHALL mostrar um controle com o estado atual do resumo, dizendo para qual e-mail ele vai e quando. A alteração SHALL ser salva ao alternar, sem pedir a senha. Com o e-mail não confirmado e o resumo desligado, o controle SHALL ficar indisponível com a explicação de que é preciso confirmar o e-mail.

#### Scenario: Estado atual
- **WHEN** o usuário abre a tela
- **THEN** o controle reflete o valor salvo

#### Scenario: Alternar
- **WHEN** o usuário liga ou desliga
- **THEN** o novo valor é salvo e confirmado na tela

#### Scenario: Salvando
- **WHEN** a alteração está em andamento
- **THEN** o controle fica indisponível até a resposta

#### Scenario: Falha ao salvar
- **WHEN** o salvamento falha
- **THEN** a tela mostra o erro e o controle volta ao valor salvo

#### Scenario: E-mail alterado
- **WHEN** o usuário troca o e-mail com o resumo ligado
- **THEN** o controle passa a desligado sem recarregar a página

#### Scenario: Não confirmado e desligado
- **WHEN** a conta não está confirmada e o resumo está desligado
- **THEN** o controle está indisponível e a tela explica o motivo

#### Scenario: Não confirmado e já ligado
- **WHEN** a conta não está confirmada e o resumo está ligado
- **THEN** o usuário consegue desligá-lo
