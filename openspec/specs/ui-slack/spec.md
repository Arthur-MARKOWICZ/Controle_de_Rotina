# ui-slack Specification

## Purpose

Permite conectar o Slack, escolher onde receber o resumo do dia e ver o que será enviado, pela tela de Integrações.

## Requirements

### Requirement: Card do Slack
A tela de Integrações SHALL mostrar um card do Slack com o status da conexão, os controles ao lado de um exemplo da mensagem (empilhados em tela estreita) e o aviso de que títulos e durações do plano são enviados ao Slack.

#### Scenario: Desconectado
- **WHEN** o usuário não está conectado e a integração está disponível
- **THEN** o card oferece conectar e mostra o exemplo

#### Scenario: Indisponível
- **WHEN** o servidor não tem a integração configurada
- **THEN** o card informa a indisponibilidade sem botão de conectar

#### Scenario: Falha ao carregar
- **WHEN** a consulta de status falha
- **THEN** o card mostra o erro e oferece tentar de novo

#### Scenario: Tela estreita
- **WHEN** a largura é de um celular
- **THEN** o exemplo fica abaixo dos controles, sem rolagem horizontal

### Requirement: Destino no card
Conectado, o card SHALL oferecer mensagem direta ou canal e um botão que salva e envia o teste, e MUST refletir o destino salvo mesmo após uma falha.

#### Scenario: Canal escolhido
- **WHEN** o usuário escolhe canal
- **THEN** o campo do canal aparece com a instrução de convidar o bot

#### Scenario: Salvo com sucesso
- **WHEN** o teste é enviado
- **THEN** o card confirma o envio

#### Scenario: Falha no teste
- **WHEN** salvar falha
- **THEN** o erro aparece junto dos controles, o texto digitado é preservado e o destino salvo não muda

#### Scenario: Envio em andamento
- **WHEN** o botão é acionado duas vezes seguidas
- **THEN** apenas uma requisição é feita

#### Scenario: Problema no último envio ou acesso revogado
- **WHEN** o status indica falha de destino ou conexão revogada
- **THEN** o card explica o problema e como resolver

### Requirement: Desconectar pelo card
O card SHALL pedir confirmação antes de desconectar e voltar ao estado desconectado em caso de sucesso.

#### Scenario: Cancelar
- **WHEN** o usuário cancela a confirmação
- **THEN** a conexão permanece

### Requirement: Retorno do Slack
A página de retorno SHALL confirmar a conexão uma única vez e voltar às Integrações.

#### Scenario: Autorização recusada ou parâmetros ausentes
- **WHEN** o retorno traz erro ou não traz código e `state`
- **THEN** a página explica a falha, sem chamar a confirmação, e oferece voltar
