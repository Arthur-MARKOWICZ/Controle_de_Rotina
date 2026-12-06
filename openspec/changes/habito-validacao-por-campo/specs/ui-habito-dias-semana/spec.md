# Spec Delta

## MODIFIED Requirements

### Requirement: Pelo menos um dia na validação
Em criação o formulário MUST começar sem dias. Salvar sem nenhum dia MUST mostrar, junto do campo de dias (acima dos atalhos), uma mensagem que começa com "Selecione pelo menos um dia da semana." e indica os atalhos, e MUST NOT chamar a API. O erro MUST sumir quando o usuário marcar um dia ou usar um atalho.

#### Scenario: Salvar sem dias
- **GIVEN** formulário de novo hábito sem dias, ou após "Limpar"
- **WHEN** o usuário salva
- **THEN** a mensagem aparece junto dos dias e nenhuma chamada à API é feita

#### Scenario: Atalho corrige o erro
- **GIVEN** a mensagem de dias visível
- **WHEN** o usuário clica em "Dias úteis"
- **THEN** a mensagem de dias some
