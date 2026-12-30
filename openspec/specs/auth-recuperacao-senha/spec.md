# auth-recuperacao-senha Specification

## Purpose

Permite que quem esqueceu a senha volte a acessar a conta por um link enviado ao e-mail cadastrado, com token de uso único e curta duração, sem revelar se um e-mail tem conta e sem manter sessões antigas ativas.

## Requirements

### Requirement: Pedido de redefinição responde sempre 202
`POST /auth/senha/esqueci` com `email` MUST responder `202` sem corpo, exista ou não conta para o e-mail, e o tempo de resposta MUST NOT depender dessa existência. Com e-mail ausente ou em formato inválido MUST responder `400`.

#### Scenario: E-mail com conta
- **GIVEN** existe um usuário com o e-mail informado
- **WHEN** chama `POST /auth/senha/esqueci`
- **THEN** recebe `202` sem corpo
- **AND** um e-mail com o link de redefinição é enviado a esse endereço

#### Scenario: E-mail sem conta
- **GIVEN** nenhum usuário tem o e-mail informado
- **WHEN** chama `POST /auth/senha/esqueci`
- **THEN** recebe `202` sem corpo
- **AND** nenhum e-mail é enviado e nenhum token é criado

#### Scenario: E-mail com maiúsculas e espaços
- **GIVEN** existe o usuário `ana@x.com`
- **WHEN** chama `POST /auth/senha/esqueci` com `  Ana@X.com `
- **THEN** recebe `202` e o e-mail é enviado a `ana@x.com`

#### Scenario: E-mail em formato inválido
- **WHEN** chama `POST /auth/senha/esqueci` com `email = "abc"` ou sem o campo
- **THEN** recebe `400` com o ProblemDetail de validação
- **AND** nenhum e-mail é enviado

### Requirement: Falha no envio não é visível ao cliente
Se o envio do e-mail falhar, `POST /auth/senha/esqueci` MUST continuar respondendo `202`, e a falha MUST ser registrada em log sem o token nem o corpo do e-mail.

#### Scenario: Provedor de e-mail indisponível
- **GIVEN** existe conta para o e-mail e o provedor de e-mail falha
- **WHEN** chama `POST /auth/senha/esqueci`
- **THEN** recebe `202`
- **AND** a falha é registrada em log sem conter o token

### Requirement: Sem provedor de e-mail o token não vai para o log
Sem `RESEND_API_KEY`, o link de redefinição MUST ser logado apenas nos perfis `local` e `test`; nos demais perfis MUST NOT aparecer token no log e o e-mail não é enviado.

#### Scenario: Perfil de produção sem chave
- **GIVEN** perfil `prod` sem `RESEND_API_KEY`
- **WHEN** `POST /auth/senha/esqueci` é chamado para uma conta existente
- **THEN** recebe `202` e o log não contém o token

#### Scenario: Perfil local sem chave
- **GIVEN** perfil `local` sem `RESEND_API_KEY`
- **WHEN** `POST /auth/senha/esqueci` é chamado para uma conta existente
- **THEN** o link com o token é logado

### Requirement: Token de redefinição de uso único e curta duração
O token MUST ser aleatório e imprevisível, ter validade de 30 minutos, ser guardado no banco apenas como hash e valer uma única vez. Um novo pedido do mesmo usuário MUST invalidar os tokens pendentes anteriores.

#### Scenario: Token novo vale 30 minutos
- **GIVEN** um pedido feito às 10:00
- **WHEN** o token é usado às 10:29
- **THEN** a redefinição é aceita

#### Scenario: Token expirado
- **GIVEN** um pedido feito às 10:00
- **WHEN** o token é usado às 10:31
- **THEN** recebe `400` e a senha não muda

#### Scenario: Reuso do token
- **GIVEN** um token já usado para redefinir a senha
- **WHEN** o mesmo token é enviado de novo com outra senha
- **THEN** recebe `400` e a senha continua a da primeira redefinição

#### Scenario: Segundo pedido invalida o primeiro
- **GIVEN** o usuário pediu a redefinição duas vezes e recebeu os tokens A e B
- **WHEN** tenta redefinir com o token A
- **THEN** recebe `400`
- **AND** redefinir com o token B funciona

#### Scenario: Banco não guarda o token em claro
- **WHEN** um token é criado
- **THEN** o valor enviado por e-mail não aparece em nenhuma coluna do banco

### Requirement: Redefinição troca a senha e derruba as sessões
`POST /auth/senha/redefinir` com `token` e `novaSenha` válidos MUST trocar a senha, marcar o token como usado, revogar todos os refresh tokens do usuário e responder `204` sem emitir sessão. A senha nova MUST seguir as mesmas regras do cadastro.

#### Scenario: Redefinição bem-sucedida
- **GIVEN** um token válido de um usuário com duas sessões abertas
- **WHEN** chama `POST /auth/senha/redefinir` com uma senha nova válida
- **THEN** recebe `204` sem corpo
- **AND** login com a senha nova funciona e com a antiga recebe `401`

#### Scenario: Sessões antigas caem
- **GIVEN** um refresh token emitido antes da redefinição
- **WHEN** a redefinição é concluída e o cliente chama `POST /auth/refresh` com esse token
- **THEN** recebe `401`

#### Scenario: Senha nova fraca
- **GIVEN** um token válido
- **WHEN** chama `POST /auth/senha/redefinir` com uma senha que não atende às regras do cadastro
- **THEN** recebe `400` com a propriedade `novaSenha` no ProblemDetail
- **AND** o token continua válido e a senha não muda

### Requirement: Token inválido tem um único erro
Token inexistente, expirado, já usado ou invalidado MUST receber a mesma resposta `400`, com o mesmo título e sem indicar o motivo.

#### Scenario: Mesmo erro para todos os casos
- **WHEN** chama `POST /auth/senha/redefinir` com um token inexistente, um expirado e um já usado
- **THEN** as três respostas têm `400` e o mesmo `$.title`

#### Scenario: Token ausente
- **WHEN** chama `POST /auth/senha/redefinir` sem `token` ou com `token` vazio
- **THEN** recebe `400` e nenhuma senha muda

### Requirement: Intervalo mínimo entre pedidos por e-mail
Para o mesmo e-mail, `POST /auth/senha/esqueci` MUST enviar no máximo um e-mail a cada 60 segundos; pedidos dentro do intervalo MUST responder `202` sem enviar e sem criar token.

#### Scenario: Segundo pedido em 10 segundos
- **GIVEN** um pedido para `ana@x.com` às 10:00:00 que enviou e-mail
- **WHEN** chega outro pedido para o mesmo e-mail às 10:00:10
- **THEN** recebe `202`, nenhum segundo e-mail é enviado e o token anterior continua válido

#### Scenario: Pedido após o intervalo
- **GIVEN** um pedido às 10:00:00
- **WHEN** chega outro às 10:01:01
- **THEN** um novo e-mail é enviado e o token anterior deixa de valer

### Requirement: Troca de senha no perfil derruba as sessões
`PUT /me` com troca de senha bem-sucedida MUST revogar todos os refresh tokens do usuário. Alterar só nome ou e-mail MUST NOT revogá-los.

#### Scenario: Trocar a senha
- **GIVEN** o usuário tem refresh tokens ativos
- **WHEN** chama `PUT /me` com `senhaAtual` correta e `novaSenha`
- **THEN** os refresh tokens anteriores passam a receber `401` em `POST /auth/refresh`

#### Scenario: Trocar só o nome
- **WHEN** chama `PUT /me` alterando apenas o nome
- **THEN** os refresh tokens continuam válidos

#### Scenario: Senha atual errada
- **WHEN** chama `PUT /me` com `senhaAtual` incorreta
- **THEN** recebe o erro de credenciais e os refresh tokens continuam válidos

### Requirement: Link do e-mail aponta para a tela web
O e-mail MUST conter um link para a tela web de redefinição com o token no fragmento (`#token=`), nunca em path nem query string, e MUST NOT conter a senha nem dados da conta além do nome.

#### Scenario: Formato do link
- **WHEN** o e-mail de redefinição é montado
- **THEN** o link tem a forma `<base>/redefinir-senha#token=<token>`
- **AND** o token não aparece em nenhum outro ponto da URL

### Requirement: Redefinição confirma o e-mail
Redefinir a senha pelo link MUST marcar o e-mail da conta como confirmado, pois o link prova o acesso ao endereço.

#### Scenario: Conta não confirmada redefine
- **WHEN** conclui a redefinição
- **THEN** a conta passa a confirmada

#### Scenario: Redefinição recusada
- **WHEN** o token é inválido ou a senha é fraca
- **THEN** o estado de confirmação não muda

#### Scenario: Link antigo após troca de e-mail
- **GIVEN** um pedido de redefinição enviado ao endereço anterior
- **WHEN** o e-mail é trocado e o link antigo é usado
- **THEN** a redefinição é recusada com `400` e o endereço novo continua não confirmado
