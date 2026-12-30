## MODIFIED Requirements

### Requirement: Outros caminhos não são limitados
Refresh, logout e requisições que não sejam `POST /auth/login`, `POST /usuarios`, `POST /auth/senha/esqueci`, `POST /auth/senha/redefinir`, `POST /auth/email/confirmar` ou as do fluxo de dispositivo SHALL NOT ser contadas no limite por IP.

#### Scenario: Refresh após esgotar login
- **GIVEN** um IP esgotou o limite de login
- **WHEN** o mesmo IP chama `POST /auth/refresh`
- **THEN** a requisição não recebe 429 por causa do limite

## ADDED Requirements

### Requirement: Confirmação de e-mail é limitada por IP
`POST /auth/email/confirmar` SHALL seguir o mesmo critério de login e cadastro: o Nginx tolera a rajada de 10 além da taxa base e o backend permite ao menos 20 por minuto por IP.

#### Scenario: Excesso no Nginx
- **WHEN** um IP faz 15 confirmações seguidas
- **THEN** as 11 primeiras passam e a 12ª recebe `429`

#### Scenario: Excesso no backend
- **WHEN** um IP faz a 21ª requisição no mesmo minuto direto no backend
- **THEN** recebe `429` com o título "Muitas tentativas"
