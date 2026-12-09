# Spec Delta

## MODIFIED Requirements

### Requirement: Seção Histórico no detalhe do hábito
Na página do hábito (`/habitos/:id`), o sistema MUST exibir uma seção "Histórico" com os cumprimentos dos últimos 84 dias, do mais recente para o mais antigo. A seção MUST NOT aparecer no drawer de criação.

#### Scenario: Hábito com cumprimentos
- **GIVEN** um hábito com cumprimentos no período
- **WHEN** o usuário abre `/habitos/:id`
- **THEN** a seção Histórico lista uma linha por dia com a data, os minutos dedicados e a meta (ex.: `25 / 30 min`)

#### Scenario: Hábito sem cumprimentos
- **GIVEN** um hábito sem cumprimentos no período
- **WHEN** o usuário abre `/habitos/:id`
- **THEN** a seção mostra o estado vazio "Nenhum cumprimento nos últimos 84 dias."

#### Scenario: Modo criação
- **WHEN** o usuário abre `/habitos/nova`
- **THEN** a seção Histórico não é exibida e o histórico não é consultado

### Requirement: Erro ao carregar o histórico
Se a consulta do histórico falhar, a seção MUST exibir mensagem de erro com opção de tentar de novo, sem afetar as demais seções da página do hábito.

#### Scenario: Falha do servidor
- **GIVEN** a consulta do histórico responde 500
- **WHEN** o usuário abre `/habitos/:id`
- **THEN** a seção mostra "Não foi possível carregar o histórico." e o botão "Tentar de novo"
- **AND** as demais seções continuam utilizáveis

#### Scenario: Hábito não encontrado
- **GIVEN** a consulta do histórico responde 404
- **WHEN** a seção é carregada
- **THEN** a seção mostra a mensagem de erro do servidor "Hábito não encontrado"

#### Scenario: Resposta inválida do proxy
- **GIVEN** a consulta retorna HTML em vez de JSON
- **WHEN** a seção é carregada
- **THEN** a seção mostra a mensagem de erro e não quebra a página
