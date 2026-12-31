# auth-verificacao-email Specification

## Purpose

Permite saber se o e-mail da conta pertence a quem a usa, por um link de confirmação de uso único e que expira, sem bloquear contas não confirmadas.

## Requirements

### Requirement: Cadastro envia a confirmação sem bloquear a conta
`POST /usuarios` bem-sucedido MUST criar a conta como não confirmada e enviar um link de confirmação ao e-mail informado. Falha no envio MUST NOT alterar a resposta do cadastro. Conta não confirmada MUST poder fazer login e usar a API.

#### Scenario: Cadastro novo
- **WHEN** um cadastro válido é concluído
- **THEN** recebe `201` com `emailVerificado = false`
- **AND** um e-mail com o link de confirmação é enviado ao endereço

#### Scenario: Provedor de e-mail indisponível
- **GIVEN** o provedor de e-mail falha
- **WHEN** um cadastro válido é concluído
- **THEN** recebe `201` e a falha é registrada em log sem o token

#### Scenario: Conta não confirmada usa o sistema
- **GIVEN** uma conta não confirmada
- **WHEN** faz login e chama a API
- **THEN** as respostas são as mesmas de uma conta confirmada

#### Scenario: Cadastro recusado
- **WHEN** o cadastro falha por validação (`400`) ou e-mail já cadastrado (`409`)
- **THEN** nenhum e-mail é enviado e nenhum token é criado

### Requirement: Token de confirmação de uso único que expira
O token MUST ser aleatório e imprevisível, valer 24 horas, ser guardado apenas como hash, servir uma única vez e valer somente para o endereço ao qual foi enviado. Um novo envio MUST invalidar os tokens pendentes anteriores.

#### Scenario: Dentro da validade
- **GIVEN** um token criado às 10:00 de um dia
- **WHEN** é usado às 09:59 do dia seguinte
- **THEN** a confirmação é aceita

#### Scenario: Expirado
- **WHEN** o token é usado 24 horas ou mais depois de criado
- **THEN** recebe `400` e a conta continua não confirmada

#### Scenario: Reuso
- **GIVEN** um token já usado
- **WHEN** é enviado de novo
- **THEN** recebe `400`

#### Scenario: Token superado por novo envio
- **GIVEN** dois envios geraram os tokens A e B
- **WHEN** A é usado
- **THEN** recebe `400`, e B continua funcionando

#### Scenario: Token do endereço antigo
- **GIVEN** um token enviado a um endereço que depois foi trocado
- **WHEN** é usado
- **THEN** recebe `400` e o endereço novo continua não confirmado

### Requirement: Confirmação pública
`POST /auth/email/confirmar` com `token` válido MUST marcar o e-mail como confirmado e responder `204`, sem exigir login e sem emitir sessão. Token inexistente, expirado, usado ou invalidado MUST receber a mesma resposta `400` com título "Link inválido ou expirado".

#### Scenario: Confirmação sem sessão
- **WHEN** um token válido é enviado sem autenticação
- **THEN** recebe `204` sem corpo nem cookie, e a conta passa a confirmada

#### Scenario: Um único erro
- **WHEN** são enviados um token inexistente, um expirado e um usado
- **THEN** as três respostas têm `400` e o mesmo título

#### Scenario: Token ausente
- **WHEN** `token` falta ou é vazio
- **THEN** recebe `400` e nada muda

### Requirement: Reenvio pelo dono da conta
`POST /me/email/verificacao` autenticado MUST enviar um novo link ao e-mail atual da conta e responder `202`. Se o e-mail já está confirmado, MUST responder `202` sem enviar.

#### Scenario: Reenvio
- **GIVEN** uma conta não confirmada, sem envio no último minuto
- **WHEN** pede o reenvio
- **THEN** recebe `202` e um novo link é enviado

#### Scenario: Já confirmada
- **WHEN** uma conta confirmada pede o reenvio
- **THEN** recebe `202` e nada é enviado

#### Scenario: Sem autenticação ou sessão de agente
- **WHEN** o pedido chega sem login, ou de um agente MCP
- **THEN** recebe `401` ou `403` e nada é enviado

#### Scenario: Conta existente antes da verificação
- **GIVEN** uma conta criada antes desta funcionalidade
- **WHEN** pede o reenvio e usa o link
- **THEN** passa a confirmada

### Requirement: Limites de envio por conta
O sistema MUST enviar no máximo 5 confirmações por conta em 24 horas, somando cadastro, troca de e-mail e reenvio. O reenvio MUST ainda respeitar 60 segundos desde o último envio. Reenvio além de qualquer limite MUST responder `429` sem enviar e sem invalidar o link pendente. A troca de e-mail além do teto MUST ser salva sem envio.

#### Scenario: Reenvio antes de 60 segundos
- **WHEN** o reenvio é pedido 10 segundos após um envio
- **THEN** recebe `429` e o link anterior continua válido

#### Scenario: Teto diário
- **GIVEN** 5 envios nas últimas 24 horas
- **WHEN** pede reenvio
- **THEN** recebe `429`

#### Scenario: Correção imediata do e-mail
- **GIVEN** um cadastro feito há 10 segundos com o endereço errado
- **WHEN** o usuário troca o e-mail
- **THEN** o link é enviado ao endereço novo

#### Scenario: Troca de e-mail acima do teto
- **GIVEN** 5 envios nas últimas 24 horas
- **WHEN** o usuário troca o e-mail
- **THEN** a troca é salva, a conta fica não confirmada e nada é enviado

### Requirement: Troca de e-mail exige nova confirmação
Trocar o e-mail da conta MUST marcá-la como não confirmada, invalidar os links pendentes e enviar um link ao endereço novo. Alterar nome ou senha MUST NOT mudar o estado.

#### Scenario: E-mail alterado
- **GIVEN** uma conta confirmada
- **WHEN** salva um e-mail diferente
- **THEN** `emailVerificado = false` e um link é enviado ao novo endereço

#### Scenario: Mesmo e-mail com outra caixa
- **WHEN** salva o mesmo e-mail com maiúsculas ou espaços
- **THEN** o estado não muda e nada é enviado

#### Scenario: Troca recusada
- **WHEN** a troca falha (senha atual errada ou e-mail já em uso)
- **THEN** o estado não muda e nada é enviado

### Requirement: Link de confirmação e privacidade
O link MUST ter a forma `<base>/confirmar-email#token=<token>`, e o e-mail MUST orientar quem não criou a conta a ignorá-lo. Sem provedor de e-mail, o link MUST ser logado apenas nos perfis `local` e `test`. A exportação de dados da conta MUST informar quando o e-mail foi confirmado.

#### Scenario: Formato
- **WHEN** o e-mail é montado
- **THEN** o token aparece só no fragmento, e o nome é tratado como texto, não como HTML

#### Scenario: Produção sem provedor
- **WHEN** há um envio em perfil `prod` sem chave
- **THEN** o log não contém o token

#### Scenario: Exportar
- **WHEN** o usuário exporta os dados
- **THEN** os dados da conta trazem a data de confirmação, ou nulo
