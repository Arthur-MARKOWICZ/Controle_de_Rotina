# auth-rate-limit Specification

## Purpose

Protege login e cadastro contra abuso por tentativas repetidas, limitando por IP real do cliente sem que um usuário bloqueie os demais nem que erros normais de digitação gerem 429.

## Requirements

### Requirement: Limite é por IP real do cliente
O limite de tentativas em `POST /auth/login` e `POST /usuarios` SHALL ser contado por IP real do cliente, não pelo IP do proxy ou gateway intermediário.

#### Scenario: Clientes diferentes não compartilham o limite
- **GIVEN** um cliente com IP A esgotou o limite em `/auth/login`
- **WHEN** um cliente com IP B faz `POST /auth/login`
- **THEN** a requisição de B é processada normalmente, sem 429

#### Scenario: Mesmo cliente é limitado
- **WHEN** o mesmo IP excede o limite em `/usuarios`
- **THEN** a resposta é 429 com o título "Muitas tentativas"

### Requirement: Rajada curta é tolerada no Nginx
O Nginx SHALL aceitar uma rajada de até 10 requisições além da taxa base de 5 por minuto em `/auth/login` e `/usuarios`, sem atraso, e responder 429 apenas após exceder a rajada.

#### Scenario: Uso normal passa
- **WHEN** um IP faz 3 logins em sequência
- **THEN** nenhuma das requisições recebe 429

#### Scenario: Excesso de rajada
- **WHEN** um IP faz 15 `POST /auth/login` seguidos
- **THEN** as 11 primeiras (1 da taxa base + 10 de rajada) passam e a 12ª recebe 429

### Requirement: Backend não bloqueia antes do Nginx
O limite do backend SHALL permitir ao menos 20 requisições por minuto por IP em login e cadastro, para que o Nginx seja a primeira camada a responder 429.

#### Scenario: Backend aceita até o limite
- **WHEN** um IP faz 20 `POST /auth/login` em um minuto direto no backend
- **THEN** nenhuma recebe 429

#### Scenario: Backend bloqueia acima do limite
- **WHEN** um IP faz a 21ª requisição no mesmo minuto
- **THEN** a resposta é 429 com o título "Muitas tentativas"

### Requirement: Recuperação de senha é limitada por IP
`POST /auth/senha/esqueci` e `POST /auth/senha/redefinir` SHALL ser contados por IP real do cliente, com o mesmo critério de login e cadastro: o Nginx tolera a rajada de 10 além da taxa base e responde `429` após exceder; o backend permite ao menos 20 requisições por minuto por IP, para que o Nginx responda primeiro.

#### Scenario: Excesso de pedidos no Nginx
- **WHEN** um IP faz 15 `POST /auth/senha/esqueci` seguidos
- **THEN** as 11 primeiras passam e a 12ª recebe `429`

#### Scenario: Backend limita acima de 20 por minuto
- **WHEN** um IP faz a 21ª requisição a `/auth/senha/esqueci` ou `/auth/senha/redefinir` no mesmo minuto direto no backend
- **THEN** a resposta é `429` com o título "Muitas tentativas"

#### Scenario: IP diferente não é afetado
- **GIVEN** o IP A esgotou o limite em `/auth/senha/esqueci`
- **WHEN** o IP B faz `POST /auth/senha/esqueci`
- **THEN** a requisição de B é processada normalmente

### Requirement: Outros caminhos não são limitados
Refresh, logout e requisições que não sejam `POST /auth/login`, `POST /usuarios`, `POST /auth/senha/esqueci`, `POST /auth/senha/redefinir`, `POST /auth/email/confirmar` ou as do fluxo de dispositivo SHALL NOT ser contadas no limite por IP.

#### Scenario: Refresh após esgotar login
- **GIVEN** um IP esgotou o limite de login
- **WHEN** o mesmo IP chama `POST /auth/refresh`
- **THEN** a requisição não recebe 429 por causa do limite

### Requirement: Estado do limite não cresce sem limite
O backend SHALL descartar o estado de um IP cuja janela de limite já venceu, de modo que a memória do limite seja proporcional aos IPs com requisição no último minuto, e não a todos os IPs já vistos. O descarte SHALL NOT alterar o estado de IPs com janela ativa.

#### Scenario: Janelas vencidas são descartadas
- **GIVEN** 1000 IPs distintos fizeram uma requisição limitada
- **WHEN** a janela de um minuto passa e o limite continua recebendo requisições
- **THEN** o estado guardado deixa de incluir os IPs sem requisição na janela atual

#### Scenario: Descarte não zera um limite ativo
- **GIVEN** um IP esgotou o limite na janela atual
- **WHEN** o descarte de janelas vencidas roda
- **THEN** a próxima requisição desse IP ainda recebe `429`

#### Scenario: IP descartado volta a ser aceito
- **GIVEN** a janela de um IP venceu e foi descartada
- **WHEN** o mesmo IP faz uma requisição
- **THEN** a requisição é aceita e abre uma nova janela

#### Scenario: Janela renovada não é descartada
- **GIVEN** a janela de um IP venceu e ele fez uma nova requisição antes do descarte
- **WHEN** o descarte roda
- **THEN** o IP mantém a contagem da nova janela

### Requirement: Chave do limite é controlada pelo servidor
A chave do limite SHALL ser derivada de dados que o cliente não consegue forjar: `X-Real-IP` (definido pelo Nginx do projeto) apenas quando a conexão vem de um proxy confiável (loopback ou redes de `app.rate-limit.trusted-proxies`, padrão `172.16.0.0/12`) e o valor é um IP literal válido; caso contrário, o endereço da conexão. `X-Forwarded-For` SHALL NOT ser usado. A chave SHALL ser canônica (sem zona IPv6, IPv6 por /64).

#### Scenario: X-Forwarded-For forjado não escapa do limite
- **GIVEN** um cliente esgotou o limite em `/auth/login`
- **WHEN** ele repete `POST /auth/login` com outro valor de `X-Forwarded-For` a cada requisição
- **THEN** as requisições recebem `429` com o título "Muitas tentativas"

#### Scenario: X-Real-IP de proxy local identifica o cliente
- **GIVEN** a conexão vem de um proxy local e envia `X-Real-IP` com o IP do cliente A
- **WHEN** A esgota o limite e outra requisição chega com `X-Real-IP` do cliente B
- **THEN** a de B é aceita e a de A recebe `429`

#### Scenario: X-Real-IP de conexão pública é ignorado
- **GIVEN** a conexão vem de um endereço público e envia `X-Real-IP` com valores diferentes a cada requisição
- **WHEN** o limite é excedido
- **THEN** as requisições recebem `429`, pois a chave é o endereço da conexão

#### Scenario: X-Real-IP que não é IP é ignorado
- **GIVEN** a conexão vem de um proxy local e esgotou o limite
- **WHEN** chegam requisições com `X-Real-IP` com texto arbitrário diferente a cada vez
- **THEN** as requisições recebem `429`, pois a chave é o endereço da conexão

#### Scenario: Proxy configurado é reconhecido
- **GIVEN** `app.rate-limit.trusted-proxies` inclui a rede do proxy (por exemplo IPv6 `fd00::/8` ou IPv4 `100.64.0.0/10`)
- **WHEN** a conexão vem dessa rede com `X-Real-IP` de clientes diferentes
- **THEN** cada cliente é contado separadamente

#### Scenario: Peer privado não configurado não é confiável
- **GIVEN** a conexão vem de um endereço privado fora de `trusted-proxies` (por exemplo `192.168.1.2`)
- **WHEN** a requisição traz `X-Real-IP` diferente a cada tentativa
- **THEN** as requisições recebem `429` após o limite, pois a chave é o endereço da conexão

#### Scenario: IPv6 do mesmo /64 compartilha o limite
- **GIVEN** um cliente esgotou o limite com um endereço IPv6
- **WHEN** outro endereço do mesmo /64 faz `POST /auth/login`
- **THEN** a resposta é `429`

#### Scenario: Lista de proxies vazia usa o padrão
- **GIVEN** `app.rate-limit.trusted-proxies` está ausente ou vazia
- **WHEN** a conexão vem de `172.18.0.5` com `X-Real-IP` de clientes diferentes
- **THEN** cada cliente é contado separadamente

#### Scenario: Proxy confiável inválido impede a inicialização
- **GIVEN** `app.rate-limit.trusted-proxies` contém um valor que não é CIDR com 4 octetos IPv4 ou IPv6 válido, ou o prefixo `/0`
- **WHEN** o limite está habilitado e a aplicação inicia
- **THEN** a inicialização falha com mensagem citando `trusted-proxies`

### Requirement: Fluxo de dispositivo é limitado por IP
`POST /auth/dispositivo/codigo` e `POST /auth/dispositivo/token` SHALL ser contados por IP real do cliente. Em `/codigo`, o Nginx MUST tolerar a rajada de 10 além da taxa base de 5 por minuto e responder `429` após exceder, e o backend MUST permitir ao menos 20 por minuto por IP, para que o Nginx responda primeiro. Em `/token` o limite MUST comportar o polling normal de um agente (uma consulta a cada 5 segundos) sem `429`.

#### Scenario: Excesso de pedidos de código
- **WHEN** um IP faz 15 `POST /auth/dispositivo/codigo` seguidos
- **THEN** as 11 primeiras passam e a 12ª recebe `429`

#### Scenario: Polling normal passa
- **WHEN** um agente consulta `/auth/dispositivo/token` a cada 5 segundos durante 10 minutos
- **THEN** nenhuma consulta recebe `429`

#### Scenario: Backend limita acima de 20 por minuto
- **WHEN** um IP faz a 21ª requisição de `/codigo` no mesmo minuto direto no backend
- **THEN** a resposta é `429` com o título "Muitas tentativas"

### Requirement: Limites próprios para token e para consulta e decisão do código
`POST /auth/dispositivo/token` SHALL ter limitador por IP próprio, de ao menos 30 por minuto (comporta dois agentes atrás do mesmo NAT), que MUST NOT dividir balde com `/auth/login` nem com `/auth/dispositivo/codigo`. `GET /auth/dispositivo/autorizacoes/{userCode}`, `POST .../aprovar` e `POST .../negar` (casados por padrão de caminho com `{userCode}`) SHALL ter outro limitador por IP, também de ao menos 30 por minuto, separado do de login e suficiente para uso humano. Excedido o limite, a resposta MUST ser `429` com título "Muitas tentativas". O Nginx MUST aceitar ao menos o mesmo ritmo de `/token`.

#### Scenario: Token comporta dois agentes no mesmo IP
- **WHEN** um IP faz 30 `POST /auth/dispositivo/token` no mesmo minuto
- **THEN** nenhuma recebe `429`, e a 31ª recebe `429` com o título "Muitas tentativas"

#### Scenario: Token não divide balde com login
- **GIVEN** um IP que esgotou o limite de `/auth/login`
- **WHEN** esse IP chama `/auth/dispositivo/token`
- **THEN** a chamada não recebe `429`

#### Scenario: Consulta, aprovar e negar são limitados
- **WHEN** um IP faz 30 requisições somadas de consulta, aprovar e negar com `userCode` diferentes no mesmo minuto
- **THEN** a 31ª recebe `429` com o título "Muitas tentativas"
- **AND** esse excesso não bloqueia `/auth/login` do mesmo IP

#### Scenario: Uso humano normal
- **WHEN** o usuário consulta e aprova 2 códigos em um minuto
- **THEN** nenhuma requisição recebe `429`

### Requirement: Confirmação de e-mail é limitada por IP
`POST /auth/email/confirmar` SHALL seguir o mesmo critério de login e cadastro: o Nginx tolera a rajada de 10 além da taxa base e o backend permite ao menos 20 por minuto por IP.

#### Scenario: Excesso no Nginx
- **WHEN** um IP faz 15 confirmações seguidas
- **THEN** as 11 primeiras passam e a 12ª recebe `429`

#### Scenario: Excesso no backend
- **WHEN** um IP faz a 21ª requisição no mesmo minuto direto no backend
- **THEN** recebe `429` com o título "Muitas tentativas"
