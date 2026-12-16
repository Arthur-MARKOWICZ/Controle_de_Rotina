# Spec Delta

## ADDED Requirements

### Requirement: Recuperação de senha é limitada por IP
`POST /auth/senha/esqueci` e `POST /auth/senha/redefinir` SHALL ser contados por IP real do cliente, com o mesmo critério de login e cadastro: o Nginx tolera a rajada de 10 além da taxa base e responde `429` após exceder; o backend permite ao menos 20 requisições por minuto por IP, para que o Nginx responda primeiro.

#### Scenario: Excesso de pedidos no Nginx
- **WHEN** um IP faz 15 `POST /auth/senha/esqueci` seguidos
- **THEN** as 11 primeiras passam e a 12ª recebe `429`

#### Scenario: Backend limita acima de 20 por minuto
- **WHEN** um IP faz a 21ª requisição a `/auth/senha/esqueci` ou `/auth/senha/redefinir` no mesmo minuto direto no backend
- **THEN** a resposta é `429` com o título "Muitas tentativas"

#### Scenario: IP diferente não é afetado
- **GIVEN** o IP A esgotou o limite em `/auth/senha/esqueci`
- **WHEN** o IP B faz `POST /auth/senha/esqueci`
- **THEN** a requisição de B é processada normalmente

## MODIFIED Requirements

### Requirement: Outros caminhos não são limitados
Refresh, logout e requisições que não sejam `POST /auth/login`, `POST /usuarios`, `POST /auth/senha/esqueci` ou `POST /auth/senha/redefinir` SHALL NOT ser contadas no limite.

#### Scenario: Refresh após esgotar login
- **GIVEN** um IP esgotou o limite de login
- **WHEN** o mesmo IP chama `POST /auth/refresh`
- **THEN** a requisição não recebe 429 por causa do limite
