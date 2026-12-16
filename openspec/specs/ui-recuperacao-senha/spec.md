# ui-recuperacao-senha Specification

## Purpose

Define as telas web de pedido e de redefinição de senha e o ponto de entrada "Esqueci a senha" no login web e no mobile, que leva o usuário à página web.

## Requirements

### Requirement: Entrada "Esqueci a senha" no login web
A tela de login web MUST exibir o link "Esqueci a senha" que leva a `/esqueci-senha`, sem alterar o comportamento nem os alertas de erro do formulário de login.

#### Scenario: Link visível e navegável
- **WHEN** o usuário abre a tela de login
- **THEN** vê o link "Esqueci a senha", acessível pelo teclado
- **AND** ao ativá-lo vai para `/esqueci-senha`

### Requirement: Tela de pedido de redefinição
A página `/esqueci-senha` MUST pedir o e-mail e, ao enviar, mostrar sempre a mesma confirmação ("Se o e-mail tiver conta, enviamos um link"), tenha ou não conta. Erros de rede e `429` MUST aparecer como alerta, e o botão MUST ficar desabilitado enquanto envia.

#### Scenario: Pedido enviado
- **GIVEN** um e-mail válido digitado
- **WHEN** o usuário envia o formulário e a API responde `202`
- **THEN** vê a confirmação neutra e o formulário não é reenviado por duplo clique

#### Scenario: E-mail em formato inválido
- **WHEN** o usuário envia um e-mail mal formado
- **THEN** vê o erro no campo e nenhuma requisição é feita

#### Scenario: Muitas tentativas
- **WHEN** a API responde `429`
- **THEN** vê o alerta "Muitas tentativas" e pode tentar de novo depois

#### Scenario: Falha de rede
- **WHEN** a requisição falha por rede ou a resposta não é JSON válido
- **THEN** vê uma mensagem de erro genérica e o formulário continua editável

### Requirement: Tela de redefinição lê o token do fragmento
A página `/redefinir-senha` MUST ler o token do fragmento `#token=`, removê-lo da barra de endereço após lê-lo e pedir a nova senha com confirmação, usando o checklist de senha forte do cadastro. Sem token no fragmento MUST mostrar o aviso de link inválido com ação para pedir um novo.

#### Scenario: Redefinição concluída
- **GIVEN** a página aberta com `#token=` válido
- **WHEN** o usuário informa senha nova forte e igual à confirmação e envia
- **THEN** a API é chamada com o token e a nova senha
- **AND** o usuário é levado ao login com a mensagem "Senha redefinida. Entre com a nova senha."

#### Scenario: Token sai da URL
- **WHEN** a página carrega com `#token=abc`
- **THEN** o endereço exibido deixa de conter `abc`, sem recarregar a página

#### Scenario: Link sem token
- **WHEN** o usuário abre `/redefinir-senha` sem fragmento
- **THEN** vê o aviso de link inválido e o botão "Pedir novo link" que leva a `/esqueci-senha`
- **AND** nenhuma requisição é feita

#### Scenario: Token expirado ou usado
- **GIVEN** a API responde `400` ao redefinir
- **WHEN** o envio termina
- **THEN** vê o aviso de link inválido ou expirado com "Pedir novo link"

#### Scenario: Falha de rede ao redefinir
- **WHEN** a requisição falha por rede
- **THEN** vê uma mensagem de erro genérica, o token continua em memória e o formulário continua editável para nova tentativa

#### Scenario: Confirmação diferente
- **WHEN** a confirmação não bate com a senha nova
- **THEN** vê o erro no campo de confirmação e nenhuma requisição é feita

### Requirement: Aviso de sessões encerradas ao trocar a senha no perfil
Após trocar a senha com sucesso em /perfil/seguranca, a tela MUST informar que as sessões em outros dispositivos foram encerradas e que, neste aparelho, será preciso entrar de novo em até 15 minutos. Alterar apenas nome ou e-mail MUST NOT exibir o aviso.

#### Scenario: Troca de senha bem-sucedida
- **WHEN** o usuário salva a nova senha em Segurança e a API responde com sucesso
- **THEN** vê o aviso de sessões encerradas e de novo login em até 15 minutos

#### Scenario: Troca de senha com erro
- **WHEN** a API recusa a troca (senha atual incorreta)
- **THEN** vê o erro e nenhum aviso de sessões encerradas

#### Scenario: Só o nome muda
- **WHEN** o usuário salva apenas o nome em Dados
- **THEN** não vê o aviso de sessões encerradas

### Requirement: Mobile abre a redefinição na web
A tela de login do mobile MUST exibir "Esqueci a senha", que abre a página web `/esqueci-senha` no navegador do dispositivo, sem fluxo nativo de redefinição e sem alterar o login.

#### Scenario: Toque no link
- **WHEN** o usuário toca "Esqueci a senha" no login mobile
- **THEN** o navegador abre `<origem web>/esqueci-senha`
- **AND** o app não envia nenhuma requisição à API por esse toque
