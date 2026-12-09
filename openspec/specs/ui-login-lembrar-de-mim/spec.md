# ui-login-lembrar-de-mim Specification

## Purpose
Define o controle "Lembrar de mim" na tela de login web e como a escolha do usuário é enviada ao fazer login.

## Requirements

### Requirement: Checkbox "Lembrar de mim" no login
A tela de login MUST exibir, entre o campo de senha e o botão Entrar, um checkbox rotulado "Lembrar de mim", desmarcado por padrão e acessível pelo rótulo e pelo teclado. O estado marcado MUST ser enviado como `lembrar` ao fazer login; desmarcado, MUST ser enviado `lembrar = false`.

#### Scenario: Checkbox desmarcado por padrão
- **WHEN** o usuário abre a tela de login
- **THEN** vê o checkbox "Lembrar de mim" desmarcado, entre a senha e o botão Entrar

#### Scenario: Login com o checkbox marcado
- **GIVEN** email e senha preenchidos e "Lembrar de mim" marcado
- **WHEN** o usuário envia o formulário
- **THEN** a requisição de login leva `lembrar = true`

#### Scenario: Login com o checkbox desmarcado
- **GIVEN** email e senha preenchidos e "Lembrar de mim" desmarcado
- **WHEN** o usuário envia o formulário
- **THEN** a requisição de login leva `lembrar = false`

#### Scenario: Clicar no rótulo alterna o checkbox
- **WHEN** o usuário clica no texto "Lembrar de mim"
- **THEN** o checkbox muda de estado

### Requirement: Erro de login não perde a escolha
Quando o login falha (validação ou credenciais inválidas), o checkbox MUST manter o estado que o usuário escolheu, e os alertas de erro existentes MUST permanecer iguais.

#### Scenario: Senha errada com o checkbox marcado
- **GIVEN** "Lembrar de mim" marcado
- **WHEN** o login responde `401`
- **THEN** a mensagem de erro de credenciais aparece e o checkbox continua marcado

#### Scenario: Validação local impede o envio
- **GIVEN** o email vazio e "Lembrar de mim" marcado
- **WHEN** o usuário envia o formulário
- **THEN** nenhuma requisição é feita, o erro do campo aparece e o checkbox continua marcado
