# integracao-slack Specification

## Purpose

Entrega o resumo do plano do dia no Slack do usuário, por mensagem direta ou em um canal, enquanto a conta estiver conectada.

## Requirements

### Requirement: Conexão com o Slack
O sistema SHALL conectar a conta do usuário a um workspace do Slack por OAuth, com no máximo uma conexão por usuário e destino inicial por mensagem direta. A credencial MUST ser guardada cifrada e MUST NOT aparecer em respostas, logs ou exportação.

#### Scenario: Conexão concluída
- **WHEN** o usuário confirma o retorno do Slack com código e `state` válidos
- **THEN** a conexão é criada com destino por mensagem direta

#### Scenario: State inválido
- **WHEN** o `state` está ausente, expirado ou foi emitido para outro usuário ou provedor
- **THEN** a confirmação é rejeitada e nenhuma conexão é gravada

#### Scenario: Já conectado
- **WHEN** o usuário com conexão ativa confirma outra conexão, inclusive em requisições simultâneas
- **THEN** a resposta é 409 e a conexão existente não muda

#### Scenario: Slack recusa o código ou não identifica o usuário
- **WHEN** a troca do código falha ou a resposta não traz workspace, usuário ou credencial
- **THEN** a resposta é um erro de integração e nada é gravado

### Requirement: Integração opcional no servidor
Sem as variáveis do Slack o servidor SHALL subir normalmente e informar a integração como indisponível; configuração parcial ou chave de cifra inválida MUST impedir a partida.

#### Scenario: Servidor sem configuração
- **WHEN** um usuário sem conexão consulta o status ou tenta conectar
- **THEN** o status informa indisponível e a tentativa de conectar é recusada

### Requirement: Escolha do destino
O usuário SHALL poder escolher entre mensagem direta e um canal informado por nome ou ID. O sistema MUST aceitar apenas destinos que sejam canais; um identificador de pessoa MUST NOT ser usado como destino.

#### Scenario: Canal válido
- **WHEN** o usuário salva um canal em que o bot está
- **THEN** uma mensagem de teste chega ao canal e o destino passa a ser o canal

#### Scenario: Nome com maiúsculas
- **WHEN** o usuário salva um nome de canal com letras maiúsculas
- **THEN** o destino é o canal de mesmo nome em minúsculas

#### Scenario: Bot fora do canal ou canal inexistente ou arquivado
- **WHEN** a mensagem de teste falha
- **THEN** a resposta identifica o motivo e o destino anterior é mantido

#### Scenario: Voltar para mensagem direta
- **WHEN** o usuário salva o destino como mensagem direta
- **THEN** uma mensagem de teste chega por mensagem direta e o destino é atualizado

#### Scenario: Destino malformado ou de pessoa
- **WHEN** o valor informado está vazio, contém espaços ou `@`, ou é um identificador de usuário
- **THEN** a resposta é 400, nada é enviado e o destino não muda

#### Scenario: Sem conexão
- **WHEN** um usuário sem conexão tenta salvar um destino
- **THEN** a resposta informa que o Slack não está conectado

#### Scenario: Mensagem de teste sem dados pessoais
- **WHEN** uma mensagem de teste é enviada
- **THEN** ela não contém título de tarefa ou hábito

### Requirement: Envio diário do resumo
O sistema SHALL enviar às 07:00 (America/Sao_Paulo), a cada usuário conectado, o resumo do plano corrente do dia, no máximo uma vez por dia civil. O resumo traz a data e os blocos em ordem, com título e duração.

#### Scenario: Plano aprovado
- **WHEN** o horário chega e o plano de hoje está aprovado
- **THEN** o destino recebe os blocos na ordem do plano

#### Scenario: Plano aguardando aprovação
- **WHEN** o plano de hoje ainda não foi aprovado
- **THEN** o resumo informa que o plano aguarda aprovação

#### Scenario: Dia sem blocos
- **WHEN** não há plano corrente hoje ou ele não tem blocos
- **THEN** nada é enviado

#### Scenario: Rodada repetida
- **WHEN** o envio é executado de novo no mesmo dia ou em duas instâncias ao mesmo tempo
- **THEN** o usuário não recebe uma segunda mensagem

#### Scenario: Título com marcação do Slack
- **WHEN** um título contém `<!channel>`, `<`, `>` ou `&`
- **THEN** o texto aparece literalmente e ninguém é mencionado

#### Scenario: Falha de um usuário
- **WHEN** o envio de um usuário falha
- **THEN** os demais continuam recebendo

### Requirement: Falhas de envio visíveis
O sistema SHALL registrar a falha do último envio para que o usuário a veja no status, e MUST marcar a conexão como revogada quando o Slack deixar de reconhecer o acesso, sem novas tentativas até a reconexão.

#### Scenario: Canal deixou de aceitar mensagens
- **WHEN** o envio diário falha porque o bot saiu do canal ou o canal foi arquivado
- **THEN** o status aponta o problema do destino e o destino não muda sozinho

#### Scenario: Outra falha no envio
- **WHEN** o envio diário falha por indisponibilidade, limite de taxa ou outra recusa do Slack
- **THEN** o status aponta a falha do último envio e a mensagem não é reenviada

#### Scenario: Acesso revogado
- **WHEN** o Slack recusa a credencial
- **THEN** a conexão fica revogada e não recebe novos envios

#### Scenario: Reconexão
- **WHEN** o usuário reconecta uma conexão revogada no mesmo workspace
- **THEN** ela volta a ficar ativa e mantém o destino escolhido

#### Scenario: Reconexão em outro workspace
- **WHEN** o usuário reconecta uma conexão revogada em um workspace diferente
- **THEN** ela volta a ficar ativa com destino por mensagem direta

### Requirement: Desconexão
Desconectar SHALL apagar a conexão e a credencial guardada e parar os envios. Excluir a conta MUST ter o mesmo efeito.

#### Scenario: Desconectar
- **WHEN** o usuário desconecta
- **THEN** o próximo envio não o inclui

#### Scenario: Desconectar sem conexão
- **WHEN** não há conexão
- **THEN** a resposta informa que o Slack não está conectado

#### Scenario: Colega do mesmo workspace
- **WHEN** um usuário desconecta e outro do mesmo workspace continua conectado
- **THEN** o outro continua recebendo

### Requirement: Exportação dos dados do Slack
A exportação de dados da conta SHALL incluir a situação, o destino e a data da conexão com o Slack, sem a credencial.

#### Scenario: Exportar com conexão
- **WHEN** um usuário conectado exporta os dados
- **THEN** o arquivo traz situação, destino e data, e nenhuma credencial
