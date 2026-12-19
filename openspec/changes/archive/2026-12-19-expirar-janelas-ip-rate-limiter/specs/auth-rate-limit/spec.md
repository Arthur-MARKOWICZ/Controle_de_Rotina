## ADDED Requirements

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

