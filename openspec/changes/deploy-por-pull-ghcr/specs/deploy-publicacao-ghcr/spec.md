## Purpose
Fazer o CI publicar as imagens e o pacote de deploy de cada projeto no GHCR, para a VPS buscá-los sem o GitHub abrir conexão de entrada.

## ADDED Requirements

### Requirement: Publicação das imagens no GHCR
Depois de os testes passarem na `main`, o workflow MUST publicar no GHCR cada imagem do projeto com a tag do SHA curto (12 caracteres) do commit e atualizar a tag móvel `main` para esse mesmo conteúdo.

#### Scenario: Merge na main com testes verdes
- **WHEN** o commit `abc123def456…` entra na `main` e os testes passam
- **THEN** cada imagem existe no GHCR como `:abc123def456` e `:main` aponta para ela

#### Scenario: Testes falham
- **WHEN** os testes do commit falham
- **THEN** nenhuma imagem é publicada e `:main` não muda

#### Scenario: Reexecução do mesmo commit
- **WHEN** o workflow do mesmo commit roda de novo com sucesso
- **THEN** as tags continuam apontando para o mesmo commit e nada é duplicado

### Requirement: Pacote de deploy versionado
O workflow MUST publicar, junto das imagens, um pacote de deploy com a mesma tag do commit, contendo o `compose.yaml` e os scripts do projeto daquela versão, de modo que a configuração de execução e a imagem sejam sempre da mesma versão.

#### Scenario: Compose alterado no commit
- **WHEN** o commit altera o `compose.yaml`
- **THEN** o pacote de deploy desse commit traz o compose novo e o do commit anterior continua disponível na sua tag

#### Scenario: Pacote inválido
- **WHEN** o `compose.yaml` do commit não passa na validação (`config --quiet`)
- **THEN** o workflow falha antes de publicar e `:main` não muda

### Requirement: Sem SSH de entrada para implantar
Depois da migração, o workflow de deploy MUST NOT abrir conexão SSH com a VPS para implantar versão; o único uso de SSH permitido é o workflow manual de sincronização do env de produção.

#### Scenario: Deploy normal
- **WHEN** o workflow de deploy roda na `main`
- **THEN** ele termina depois de publicar, sem executar `ssh`, `scp` ou `docker load` contra a VPS

#### Scenario: Secrets de deploy ausentes
- **WHEN** os secrets `DEPLOY_*` não existem no repositório
- **THEN** o deploy normal continua funcionando

### Requirement: Conteúdo e integridade do pacote
O pacote de deploy MUST conter exatamente `compose.yaml`, `VERSION` (sha12), `VERSION_FULL` (`GITHUB_SHA`, 40 hex), `IMAGENS.lock`, `registrar-versao.sh`, `rollback.sh` e `deploy-hook.sh`. O `IMAGENS.lock` MUST ter uma linha `<serviço>=<repo-ghcr>@sha256:<64hex>` por serviço e MUST ser gerado depois do push das imagens, com o digest efetivamente publicado.

#### Scenario: Pacote completo
- **WHEN** o pacote de um commit é publicado
- **THEN** traz os 7 arquivos e cada digest do `IMAGENS.lock` é o das imagens `:<sha12>` publicadas

#### Scenario: Digest indisponível
- **WHEN** o digest de uma imagem não pode ser obtido depois do push
- **THEN** o pacote não é montado nem publicado e `:main` não muda

### Requirement: Tag do pacote imutável
A tag `:<sha12>` do pacote MUST NOT ser sobrescrita com outro digest. O workflow MUST distinguir "manifest unknown" (o pacote não existe: publicar) de qualquer outro erro do `imagetools inspect` (rede, permissão: abortar o passo sem reconstruir, sem reenviar e sem mover tags).

#### Scenario: Pacote já publicado
- **WHEN** o commit é reexecutado e o pacote `:<sha12>` já existe
- **THEN** nada é reconstruído nem reenviado e o digest da tag não muda

#### Scenario: Erro de rede ao consultar
- **WHEN** o `imagetools inspect` falha por motivo diferente de "manifest unknown"
- **THEN** o passo aborta com a causa, sem build, push nem alteração de `:main`

### Requirement: A tag main não anda para trás
A tag `:main` (imagens e pacote) MUST avançar somente quando `GITHUB_SHA` for o topo atual de `origin/main` (`git ls-remote origin refs/heads/main`); caso contrário o workflow MUST publicar apenas `:<sha12>` e emitir aviso. Se o topo não puder ser obtido, `:main` MUST NOT ser movida.

#### Scenario: Rerun de commit antigo
- **GIVEN** a `main` já avançou para um commit mais novo
- **WHEN** o workflow do commit antigo é reexecutado
- **THEN** `:main` continua no commit mais novo e o log traz `::warning::`

#### Scenario: Topo da main
- **WHEN** o commit é o topo atual de `origin/main`
- **THEN** `:main` aponta para ele, pacote por último

### Requirement: Publicação não derruba o deploy durante a convivência
Enquanto o deploy por SSH for o mecanismo de produção, os passos de publicação MUST ser `continue-on-error: true` e emitir `::warning::produção atualizada pelo SSH; publicação no GHCR falhou`; MUST rodar depois do deploy por SSH e MUST tornar-se fatais na virada.

#### Scenario: GHCR fora do ar
- **WHEN** a publicação falha depois de a produção ser atualizada pelo SSH
- **THEN** o job termina verde com o aviso explícito

#### Scenario: Depois da virada
- **WHEN** o SSH de deploy foi removido
- **THEN** a falha de publicação falha o job

### Requirement: Pacotes vinculados ao repositório e credenciais mínimas
Os Dockerfiles das imagens e do pacote MUST declarar `LABEL org.opencontainers.image.source` com a URL do repositório; o dono do GHCR MUST ser derivado de `${GITHUB_REPOSITORY_OWNER,,}`; o login MUST ser desfeito (`docker logout`) mesmo em falha; a documentação MUST registrar as configurações manuais do GitHub (pacotes só com este repositório em `Write` e privados, environment `production` limitado à `main`, branch protection).

#### Scenario: Pacote criado pela primeira vez
- **WHEN** o pacote é publicado
- **THEN** herda do repositório o vínculo pela label `source`

#### Scenario: Falha no meio da publicação
- **WHEN** o script falha depois do login
- **THEN** `docker logout ghcr.io` é executado

### Requirement: Workflows de SSH e de env só na main
O job que usa SSH ou secrets de produção (`deploy.yml`) e o `sincronizar-env.yml` MUST executar somente em `refs/heads/main`; o `sincronizar-env.yml` MUST usar grupo de concorrência próprio.

#### Scenario: workflow_dispatch em outra branch
- **WHEN** o workflow é disparado manualmente em uma branch que não é a `main`
- **THEN** o job de deploy (ou de sincronização) não executa

#### Scenario: Sincronização durante um deploy
- **WHEN** o `sincronizar-env` é acionado com um deploy pendente
- **THEN** o deploy não é cancelado

### Requirement: Publicação independe do resultado do deploy por SSH
Na fase de convivência, o passo de publicação MUST rodar mesmo quando um passo anterior do deploy por SSH falhou, desde que o build das imagens e a validação do pacote tenham sucesso e o ref seja `refs/heads/main`. O passo MUST usar apenas as imagens locais construídas e o conteúdo do repositório, e o job MUST continuar vermelho quando o SSH falha.

#### Scenario: SSH falha mas as imagens são publicadas
- **WHEN** o deploy por SSH falha (por exemplo, timeout de conexão) depois de build e validação bem-sucedidos na `main`
- **THEN** as imagens e o pacote são publicados no GHCR, o job termina vermelho e o backup diário do Postgres é pulado

#### Scenario: Build falha e nada é publicado
- **WHEN** o build das imagens ou a validação do pacote falha
- **THEN** o passo de publicação é pulado e nada é enviado ao GHCR

#### Scenario: Fora da main não publica
- **WHEN** o workflow roda em um ref diferente de `refs/heads/main`
- **THEN** o passo de publicação não executa
