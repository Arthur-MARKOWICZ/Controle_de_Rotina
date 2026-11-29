# Spec Delta

## Purpose

Página do web onde o usuário vê e gerencia as integrações com serviços externos, um card por provedor. Começa com o GitHub (conectar, desconectar e o retorno da instalação) e foi pensada para receber outros provedores depois.

## ADDED Requirements

### Requirement: Acesso às integrações pelo perfil
A página `/perfil` MUST ter um botão "Integrações" que leva à página `/perfil/integracoes`. A página MUST exigir sessão, como as demais rotas autenticadas.

#### Scenario: Abrir integrações pelo perfil
- **GIVEN** o usuário logado em `/perfil`
- **WHEN** ele clica em "Integrações"
- **THEN** o navegador vai para `/perfil/integracoes` e a página mostra o card do GitHub

#### Scenario: Acesso direto sem sessão
- **WHEN** alguém sem sessão abre `/perfil/integracoes`
- **THEN** é levado ao login, como nas outras rotas autenticadas

### Requirement: Card do GitHub mostra o status
O card do GitHub MUST mostrar o estado de carregamento enquanto busca o status. Depois, conforme o status, MUST mostrar "Conectar" (sem conexão), a conta conectada com o botão "Desconectar", ou um aviso de indisponível sem nenhum botão.

#### Scenario: Usuário conectado
- **GIVEN** o status `conectado: true` com `conta` "fulano"
- **WHEN** a página carrega
- **THEN** o card mostra "fulano" e o botão "Desconectar"

#### Scenario: Integração indisponível
- **GIVEN** o status `disponivel: false`
- **WHEN** a página carrega
- **THEN** o card mostra que a integração não está disponível e não mostra "Conectar"

#### Scenario: Falha ao carregar o status
- **GIVEN** que `GET /integracoes/github` responde 500 ou devolve HTML do proxy
- **WHEN** a página carrega
- **THEN** o card mostra uma mensagem de erro com a opção de tentar de novo, e nenhum botão de conectar ou desconectar

### Requirement: Conectar leva à instalação no GitHub
"Conectar" MUST pedir a URL de instalação à API e levar o navegador até ela. Enquanto espera a resposta, o botão MUST ficar desabilitado para evitar pedido duplicado.

#### Scenario: Conectar
- **GIVEN** o usuário sem conexão
- **WHEN** ele clica em "Conectar"
- **THEN** o navegador vai para a `url` devolvida por `GET /integracoes/github/instalar`

#### Scenario: Clique duplo em conectar
- **WHEN** o usuário clica duas vezes seguidas em "Conectar"
- **THEN** só um `GET /integracoes/github/instalar` é feito

#### Scenario: Erro ao pedir a URL
- **GIVEN** que `GET /integracoes/github/instalar` responde 503
- **WHEN** o usuário clica em "Conectar"
- **THEN** o card mostra a mensagem do erro e continua na página

### Requirement: Retorno da instalação conclui a conexão
A rota `/perfil/integracoes/github/retorno` MUST enviar `installation_id` e `state` da URL para `POST /integracoes/github/instalacoes`. Em sucesso, MUST ir para `/perfil/integracoes` com aviso de conectado. Em erro, MUST mostrar uma mensagem conforme o status e um link para voltar às integrações.

#### Scenario: Retorno com sucesso
- **GIVEN** a URL `/perfil/integracoes/github/retorno?installation_id=123&setup_action=install&state=abc`
- **WHEN** a página abre
- **THEN** ela envia `installationId` 123 e `state` "abc"
- **AND** vai para `/perfil/integracoes` mostrando a conta conectada

#### Scenario: Retorno sem parâmetros
- **GIVEN** a URL de retorno sem `installation_id` ou sem `state`
- **WHEN** a página abre
- **THEN** ela não chama a API e mostra que a conexão não pôde ser concluída

#### Scenario: State expirado
- **GIVEN** que a API responde 400 "State inválido"
- **WHEN** a página de retorno processa a URL
- **THEN** ela mostra que o link expirou e oferece tentar conectar de novo

#### Scenario: Instalação já conectada a outra conta
- **GIVEN** que a API responde 409 "Instalação já conectada"
- **WHEN** a página de retorno processa a URL
- **THEN** ela mostra que essa instalação já está ligada a outro usuário

#### Scenario: Retorno não confirma duas vezes
- **WHEN** a página de retorno renderiza de novo (por exemplo, no modo estrito do React)
- **THEN** só um `POST /integracoes/github/instalacoes` é feito

### Requirement: Desconectar pede confirmação
"Desconectar" MUST pedir confirmação e avisar que o App será desinstalado do GitHub. Depois da confirmação, MUST chamar `DELETE /integracoes/github`. Em sucesso, o card volta a "Conectar". Em erro, a conexão continua aparecendo com a mensagem de erro.

#### Scenario: Desconectar confirmado
- **GIVEN** o usuário conectado
- **WHEN** ele clica em "Desconectar" e confirma
- **THEN** a API recebe `DELETE /integracoes/github` e o card passa a mostrar "Conectar"

#### Scenario: Desconectar cancelado
- **WHEN** o usuário clica em "Desconectar" e cancela
- **THEN** nenhuma chamada é feita e a conexão continua aparecendo

#### Scenario: GitHub indisponível ao desconectar
- **GIVEN** que `DELETE /integracoes/github` responde 502
- **WHEN** o usuário confirma a desconexão
- **THEN** o card continua mostrando a conta conectada com a mensagem "GitHub indisponível"
