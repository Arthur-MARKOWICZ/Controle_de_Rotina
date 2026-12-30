# mobile-sessoes-ativas Specification

## Purpose
Expor no app Android a lista de sessões da conta e o encerramento de uma ou de todas as outras, identificando o cliente com o cabeçalho informativo `X-Cliente`.

## ADDED Requirements

### Requirement: Cabeçalho X-Cliente
O app MUST enviar `X-Cliente: android/<versão>` pelo menos em `POST /auth/login` e `POST /auth/refresh`. Em debug a versão MUST ser um valor próprio não vazio. O cabeçalho MUST NOT ser usado para autorização.

#### Scenario: Login envia o cabeçalho
- **WHEN** o app faz login
- **THEN** a requisição inclui `X-Cliente` no formato `android/<versão>`

### Requirement: Tela de sessões no Perfil
O Perfil MUST ter o botão "Sessões ativas" acima de "Sair", abrindo tela própria com lista, encerrar uma e encerrar outras, com os mesmos textos da spec `ui-sessoes-ativas`. A confirmação de encerrar todas MUST informar que os agentes MCP são gerenciados na versão web, sem link.

#### Scenario: Abrir a tela
- **WHEN** o usuário toca em "Sessões ativas" no Perfil
- **THEN** vê a lista com "Este dispositivo" primeiro
