# deploy-rollback Specification

## Purpose

Permite voltar a produção para a versão anterior da aplicação com um comando e sem novo build, mantendo imagens versionadas por commit e um registro de qual versão está no ar.

## Requirements

### Requirement: Imagens versionadas por commit
O deploy SHALL construir, enviar e executar as imagens de backend e frontend identificadas pelo SHA curto (12 caracteres) do commit implantado.

#### Scenario: Deploy de um commit
- **WHEN** o deploy do commit `abc123def456…` conclui
- **THEN** a VPS tem `controle-rotina-backend:abc123def456` e `controle-rotina-frontend:abc123def456`, e os containers em execução usam essas imagens

#### Scenario: Compose sem versão informada
- **WHEN** o `compose.yaml` é validado ou usado sem `APP_VERSION`
- **THEN** as imagens resolvem para a tag `latest`, sem erro

### Requirement: Registro da versão atual e anterior
O deploy SHALL registrar em `/srv/controle-rotina` a versão em uso (`.current`) e a imediatamente anterior (`.previous`), somente após os health checks do backend e do frontend passarem.

#### Scenario: Deploy bem-sucedido
- **GIVEN** `.current` contém `aaa` e o deploy de `bbb` passa nos health checks
- **THEN** `.previous` contém `aaa` e `.current` contém `bbb`

#### Scenario: Deploy falha no health check
- **GIVEN** `.current` contém `aaa`
- **WHEN** o deploy de `bbb` falha no health check
- **THEN** `.current` e `.previous` permanecem inalterados

#### Scenario: Mesmo commit reimplantado
- **GIVEN** `.current` e `.previous` contêm `bbb` e `aaa`
- **WHEN** o deploy de `bbb` roda de novo com sucesso
- **THEN** `.previous` continua `aaa`

#### Scenario: Primeiro deploy versionado
- **GIVEN** `.current` não existe
- **WHEN** o deploy de `bbb` conclui
- **THEN** `.current` contém `bbb` e `.previous` não existe

### Requirement: Retenção das 3 últimas imagens
O deploy SHALL manter na VPS apenas as 3 imagens versionadas mais recentes de cada serviço e MUST NOT remover a versão atual nem a anterior.

#### Scenario: Excedeu o limite
- **GIVEN** a VPS tem 3 versões de cada serviço
- **WHEN** um novo deploy conclui
- **THEN** a versão mais antiga é removida e restam 3, incluindo a nova

#### Scenario: Versão anterior é antiga
- **GIVEN** `.previous` aponta para uma versão que não está entre as 3 mais recentes
- **WHEN** a limpeza roda
- **THEN** essa versão é preservada

#### Scenario: Tag não versionada
- **WHEN** a limpeza roda
- **THEN** a tag `latest` e imagens de outros projetos não são removidas

### Requirement: Rollback por um comando
O sistema SHALL oferecer `rollback.sh` na VPS que recria backend e frontend na versão em `.previous` (ou na versão informada como argumento) em menos de 2 minutos, sem build, sem rede e sem o GitHub Actions.

#### Scenario: Rollback para a versão anterior
- **GIVEN** `.current` é `bbb` e `.previous` é `aaa`, e as imagens `aaa` existem
- **WHEN** `rollback.sh` roda sem argumento
- **THEN** backend e frontend executam `aaa`, os health checks passam, `.current` é `aaa` e `.previous` é `bbb`

#### Scenario: Deploy falhou no health check
- **GIVEN** `.current` é `aaa`, o deploy de `bbb` falhou no health check e os containers executam `bbb`
- **WHEN** `rollback.sh` roda sem argumento
- **THEN** o alvo é `aaa` (última versão boa registrada), o script avisa da divergência, e ao final `.current` é `aaa` e `.previous` é `bbb`

#### Scenario: Rollback para a versão registrada com outra em execução
- **GIVEN** `.current` é `aaa` mas os containers executam `bbb`
- **WHEN** `rollback.sh aaa` roda
- **THEN** o rollback é executado (a guarda "já em uso" considera a versão em execução, não só `.current`)

#### Scenario: Rollback para versão informada
- **GIVEN** a imagem `ccc` existe para backend e frontend
- **WHEN** `rollback.sh ccc` roda
- **THEN** backend e frontend executam `ccc` e `.previous` passa a ser a versão que estava em uso

#### Scenario: Sem versão anterior
- **GIVEN** `.previous` não existe e nenhum argumento é informado
- **WHEN** `rollback.sh` roda
- **THEN** termina com erro explicando que não há versão anterior, sem alterar containers nem arquivos de registro

#### Scenario: Imagem ausente
- **GIVEN** a imagem de backend ou de frontend da versão pedida não existe na VPS
- **WHEN** `rollback.sh` roda
- **THEN** termina com erro informando o que falta, sem tocar nos containers em execução

#### Scenario: Versão com formato inválido
- **WHEN** `rollback.sh` recebe um argumento que não é um SHA hexadecimal de 12 caracteres
- **THEN** termina com erro de uso, sem executar comandos Docker

#### Scenario: Health check falha após o rollback
- **WHEN** a versão restaurada não passa nos health checks
- **THEN** `rollback.sh` termina com erro e `.current` e `.previous` permanecem inalterados

### Requirement: Aviso sobre migrations no rollback
O `rollback.sh` SHALL avisar, antes de agir, que migrations Flyway já aplicadas não são revertidas e que a versão restaurada precisa ser compatível com o schema atual.

#### Scenario: Aviso exibido
- **WHEN** `rollback.sh` inicia com argumentos válidos
- **THEN** a saída contém o aviso sobre Flyway antes de qualquer alteração nos containers

### Requirement: Runbook de rollback
O repositório SHALL conter um runbook de rollback com o comando, a verificação pós-rollback, o aviso sobre Flyway e o registro do teste do rollback em produção.

#### Scenario: Consulta em incidente
- **WHEN** alguém abre `docs/deploy/rollback.md`
- **THEN** encontra o comando, como conferir a versão em execução e quando não usar rollback (migration incompatível)
