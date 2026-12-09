# sessao-lembrar-de-mim Specification

## Purpose
Define por quanto tempo a sessão do usuário sobrevive sem novo login e como a escolha "lembrar de mim" feita no login é preservada enquanto a sessão for renovada.

## Requirements

### Requirement: Duração da sessão escolhida no login
`POST /auth/login` MUST aceitar o campo opcional `lembrar` (boolean). Sem `lembrar` ou com `lembrar = false`, o refresh token e o cookie `refresh_token` MUST durar 5 dias. Com `lembrar = true`, MUST durar 30 dias. O valor MUST ser booleano; qualquer outro tipo MUST resultar em `400`.

#### Scenario: Login sem o campo mantém 5 dias
- **WHEN** o usuário faz login com email e senha corretos, sem `lembrar`
- **THEN** recebe `200` e o cookie `refresh_token` com `Max-Age` de 5 dias
- **AND** o token guardado expira 5 dias depois do login

#### Scenario: Login com lembrar verdadeiro dura 30 dias
- **WHEN** o usuário faz login com `lembrar = true`
- **THEN** recebe `200` e o cookie `refresh_token` com `Max-Age` de 30 dias
- **AND** o token guardado expira 30 dias depois do login

#### Scenario: Login com lembrar falso dura 5 dias
- **WHEN** o usuário faz login com `lembrar = false`
- **THEN** o cookie `refresh_token` tem `Max-Age` de 5 dias

#### Scenario: Valor que não é booleano
- **WHEN** o login é enviado com `lembrar = "sim"`
- **THEN** recebe `400` e nenhum token é emitido

#### Scenario: Credenciais inválidas com lembrar
- **WHEN** o login é enviado com `lembrar = true` e senha errada
- **THEN** recebe `401`, sem cookie `refresh_token` e sem token persistido

### Requirement: A escolha persiste nas renovações
`POST /auth/refresh` MUST emitir o novo refresh token com a mesma duração do token que ele substitui (5 ou 30 dias, contada a partir da renovação), e o novo cookie MUST ter o `Max-Age` correspondente.

#### Scenario: Renovação de sessão lembrada
- **GIVEN** uma sessão iniciada com `lembrar = true`
- **WHEN** o cliente chama `POST /auth/refresh` com o cookie válido
- **THEN** recebe `200` e o novo cookie com `Max-Age` de 30 dias
- **AND** o novo token expira 30 dias depois da renovação

#### Scenario: Renovação de sessão não lembrada
- **GIVEN** uma sessão iniciada sem `lembrar`
- **WHEN** o cliente chama `POST /auth/refresh`
- **THEN** o novo cookie tem `Max-Age` de 5 dias

#### Scenario: Sessão lembrada sobrevive a várias renovações
- **GIVEN** uma sessão iniciada com `lembrar = true`
- **WHEN** ela é renovada duas vezes em sequência
- **THEN** o terceiro token ainda expira 30 dias depois da última renovação

#### Scenario: Token reutilizado continua sendo rejeitado
- **GIVEN** um refresh token de sessão lembrada já rotacionado
- **WHEN** ele é enviado de novo a `POST /auth/refresh`
- **THEN** recebe `401` e toda a família de tokens ativos do usuário é revogada

### Requirement: Sessões existentes e limpeza não são afetadas
Refresh tokens emitidos antes desta mudança MUST ser tratados como não lembrados (5 dias). A limpeza de tokens antigos MUST remover apenas tokens expirados ou revogados fora da janela de retenção, nunca um token de 30 dias ainda ativo.

#### Scenario: Token anterior à mudança
- **GIVEN** um refresh token ativo emitido antes da migração
- **WHEN** o cliente o renova
- **THEN** o novo token dura 5 dias

#### Scenario: Limpeza preserva token de 30 dias ativo
- **GIVEN** um token de sessão lembrada, criado há 20 dias e não revogado
- **WHEN** a limpeza de tokens antigos roda
- **THEN** o token continua no banco e pode ser renovado
