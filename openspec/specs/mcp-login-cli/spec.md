# mcp-login-cli Specification

## Purpose

Definir como o CLI `controle-rotina-login` obtém a sessão local do MCP: por código aprovado no app (padrão) ou, por escolha explícita, por e-mail e senha no terminal, sem nunca ecoar senha ou tokens.

## Requirements

### Requirement: Login por código é o padrão
O CLI SHALL, sem flags, pedir um código à API, imprimir o `userCode` e a URL de autorização (`<base da API>/mcp/autorizar?codigo=<userCode>`), consultar o endpoint de token no intervalo informado pela API e, ao receber a sessão, gravá-la no arquivo de sessão local com modo `0600`. O CLI MUST NOT pedir senha nesse modo.

#### Scenario: Fluxo aprovado
- **GIVEN** a API emite o código `WDJB-MJHT` e o usuário o aprova
- **WHEN** o usuário roda o CLI sem flags
- **THEN** o CLI imprime o código e a URL, espera a aprovação e grava a sessão
- **AND** termina com código de saída 0 e a mensagem de sessão salva
- **AND** nenhuma senha foi solicitada

#### Scenario: Rótulo do agente
- **WHEN** o CLI pede o código
- **THEN** envia um `rotulo` com o sistema operacional e o host MCP quando conhecido, por exemplo "Linux, Cursor"

### Requirement: Esperas e falhas do login por código
O CLI SHALL respeitar o `intervaloSegundos` da API entre consultas e MUST encerrar com código de saída diferente de 0 e mensagem clara quando o código for negado, expirar ou a API ficar inalcançável. O CLI MUST NOT gravar sessão em nenhum desses casos.

#### Scenario: Aguardando aprovação
- **GIVEN** a API responde `202` nas duas primeiras consultas
- **WHEN** o usuário aprova depois
- **THEN** o CLI continua consultando no intervalo e grava a sessão ao receber `200`

#### Scenario: Negado
- **GIVEN** o usuário negou o código
- **WHEN** o CLI consulta
- **THEN** imprime "Autorização negada" e sai com código diferente de 0
- **AND** o arquivo de sessão não é criado nem alterado

#### Scenario: Expirado
- **GIVEN** a API responde `410`
- **WHEN** o CLI consulta
- **THEN** imprime que o código expirou e orienta rodar de novo, e sai com código diferente de 0

#### Scenario: Pedir devagar após 429
- **GIVEN** a API responde `429` a uma consulta
- **WHEN** o CLI recebe a resposta
- **THEN** aumenta a espera antes da próxima consulta em vez de repetir no mesmo ritmo

#### Scenario: API inalcançável ou resposta inválida
- **WHEN** a API não responde ou devolve HTML em vez de JSON
- **THEN** o CLI imprime a falha de conexão sem expor o corpo da resposta e sai com código diferente de 0

### Requirement: Login por senha é opção explícita
O CLI SHALL oferecer `--senha` para o fluxo atual de e-mail e senha no terminal, com a senha lida sem eco. A tool `login` do host MCP MUST continuar disponível como alternativa.

#### Scenario: Flag --senha
- **WHEN** o usuário roda o CLI com `--senha` e credenciais válidas
- **THEN** a sessão é gravada e a senha não aparece na saída

#### Scenario: Credenciais inválidas com --senha
- **WHEN** a API responde `401`
- **THEN** o CLI imprime "Falha no login (HTTP 401)" sem ecoar e-mail ou senha e sai com código diferente de 0

### Requirement: Intervalo mínimo de polling
O CLI SHALL consultar o endpoint de token no máximo uma vez por segundo, mesmo que a API informe `intervaloSegundos` menor que 1 ou inválido.

#### Scenario: Intervalo zero informado
- **GIVEN** a API responde `intervaloSegundos` 0
- **WHEN** o CLI consulta
- **THEN** espera ao menos 1 segundo entre consultas
