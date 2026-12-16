# auth-rate-limit Specification

## Purpose

Protege login e cadastro contra abuso por tentativas repetidas, limitando por IP real do cliente sem que um usuário bloqueie os demais nem que erros normais de digitação gerem 429.

## Requirements

### Requirement: Limite é por IP real do cliente
O limite de tentativas em `POST /auth/login` e `POST /usuarios` SHALL ser contado por IP real do cliente, não pelo IP do proxy ou gateway intermediário.

#### Scenario: Clientes diferentes não compartilham o limite
- **GIVEN** um cliente com IP A esgotou o limite em `/auth/login`
- **WHEN** um cliente com IP B faz `POST /auth/login`
- **THEN** a requisição de B é processada normalmente, sem 429

#### Scenario: Mesmo cliente é limitado
- **WHEN** o mesmo IP excede o limite em `/usuarios`
- **THEN** a resposta é 429 com o título "Muitas tentativas"

### Requirement: Rajada curta é tolerada no Nginx
O Nginx SHALL aceitar uma rajada de até 10 requisições além da taxa base de 5 por minuto em `/auth/login` e `/usuarios`, sem atraso, e responder 429 apenas após exceder a rajada.

#### Scenario: Uso normal passa
- **WHEN** um IP faz 3 logins em sequência
- **THEN** nenhuma das requisições recebe 429

#### Scenario: Excesso de rajada
- **WHEN** um IP faz 15 `POST /auth/login` seguidos
- **THEN** as 11 primeiras (1 da taxa base + 10 de rajada) passam e a 12ª recebe 429

### Requirement: Backend não bloqueia antes do Nginx
O limite do backend SHALL permitir ao menos 20 requisições por minuto por IP em login e cadastro, para que o Nginx seja a primeira camada a responder 429.

#### Scenario: Backend aceita até o limite
- **WHEN** um IP faz 20 `POST /auth/login` em um minuto direto no backend
- **THEN** nenhuma recebe 429

#### Scenario: Backend bloqueia acima do limite
- **WHEN** um IP faz a 21ª requisição no mesmo minuto
- **THEN** a resposta é 429 com o título "Muitas tentativas"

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

### Requirement: Outros caminhos não são limitados
Refresh, logout e requisições que não sejam `POST /auth/login`, `POST /usuarios`, `POST /auth/senha/esqueci` ou `POST /auth/senha/redefinir` SHALL NOT ser contadas no limite.

#### Scenario: Refresh após esgotar login
- **GIVEN** um IP esgotou o limite de login
- **WHEN** o mesmo IP chama `POST /auth/refresh`
- **THEN** a requisição não recebe 429 por causa do limite
