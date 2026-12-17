# mobile-aviso-atualizacao Specification

## Purpose

Avisar quem usa o APK quando há versão mais nova no GitHub Releases, sem nunca atrapalhar o uso do app.

## ADDED Requirements

### Requirement: Checagem no máximo uma vez por dia
Ao abrir o app, o app MUST consultar `GET https://api.github.com/repos/Arthur-MARKOWICZ/Controle_de_Rotina/releases/latest` no máximo uma vez a cada 24 horas, guardando o instante da última tentativa em preferências locais. Falha também conta como tentativa. A consulta MUST NOT ser feita em build debug.

#### Scenario: Primeira abertura
- **GIVEN** nenhuma checagem anterior
- **WHEN** o app abre no release
- **THEN** a API do GitHub é consultada e o instante é gravado

#### Scenario: Segunda abertura no mesmo dia
- **GIVEN** uma checagem há menos de 24 horas
- **WHEN** o app abre de novo
- **THEN** nenhuma requisição é feita

#### Scenario: Passadas 24 horas
- **GIVEN** a última checagem há mais de 24 horas
- **WHEN** o app abre
- **THEN** a API é consultada de novo

### Requirement: Aviso quando há versão mais nova
Se `tag_name` (sem o prefixo `v`) for maior que o `versionName` instalado, comparando por partes numéricas (`0.10.0 > 0.9.0`), o app MUST mostrar "Nova versão disponível" com um botão que abre `https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina/releases/latest/download/rotina.apk`. Versão igual ou menor MUST NOT mostrar aviso. O aviso MUST ser dispensável: ao dispensar, ele some e só reaparece quando sair uma versão estritamente mais nova que a dispensada; a dispensa persiste entre aberturas do app.

#### Scenario: Release mais nova
- **GIVEN** instalado `0.1.0` e `tag_name` `v0.2.0`
- **WHEN** a checagem conclui
- **THEN** aparece "Nova versão disponível" e o botão abre o link de download

#### Scenario: Comparação numérica
- **GIVEN** instalado `0.9.0` e `tag_name` `v0.10.0`
- **WHEN** a checagem conclui
- **THEN** o aviso aparece

#### Scenario: Mesma versão ou mais antiga
- **GIVEN** instalado `0.2.0` e `tag_name` `v0.2.0` (ou `v0.1.0`)
- **WHEN** a checagem conclui
- **THEN** nenhum aviso aparece

#### Scenario: Dispensar
- **GIVEN** o aviso visível
- **WHEN** a pessoa o dispensa
- **THEN** ele some e só reaparece quando sair versão estritamente mais nova que a dispensada

#### Scenario: Reabrir após dispensar
- **GIVEN** o aviso da versão `0.2.0` foi dispensado e o app foi fechado
- **WHEN** o app abre de novo e a checagem acha `0.2.0` (mesma versão)
- **THEN** nenhum aviso aparece
- **WHEN** mais tarde a checagem acha `0.3.0`
- **THEN** o aviso aparece

### Requirement: Falhas são silenciosas
Sem rede, timeout, status diferente de 2xx (incluindo 403 de rate limit e 404), corpo vazio, JSON inválido, `tag_name` ausente ou não numérico MUST resultar em nenhum aviso, sem erro visível e sem afetar o restante do app.

#### Scenario: Sem rede
- **GIVEN** o aparelho sem conexão
- **WHEN** o app abre
- **THEN** nenhum aviso aparece e o app funciona normalmente

#### Scenario: Resposta inválida
- **GIVEN** a API devolve HTML, JSON malformado ou `{}`
- **WHEN** a checagem conclui
- **THEN** nenhum aviso aparece

#### Scenario: Rate limit
- **GIVEN** a API responde 403
- **WHEN** a checagem conclui
- **THEN** nenhum aviso aparece e a próxima tentativa só ocorre após 24 horas

#### Scenario: Tag fora do padrão
- **GIVEN** `tag_name` `nightly`
- **WHEN** a checagem conclui
- **THEN** nenhum aviso aparece
