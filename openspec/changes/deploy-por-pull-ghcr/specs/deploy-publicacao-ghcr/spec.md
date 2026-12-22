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
O workflow de deploy (`deploy.yml`) MUST NOT abrir conexão SSH com a VPS nem conter `ssh`, `scp`, `docker image save`/`load`, a chave `DEPLOY_SSH_PRIVATE_KEY` ou o marcador `.deploy-ssh-ativo`, e MUST NOT referenciar secrets de produção da aplicação (apenas o `GITHUB_TOKEN`). Os únicos usos de SSH permitidos são os workflows manuais `sincronizar-env.yml` (env de produção) e `instalar-backup.yml` (scripts e units do backup diário).

#### Scenario: Deploy normal
- **WHEN** o workflow de deploy roda na `main`
- **THEN** ele termina depois de publicar, sem executar `ssh`, `scp` ou `docker load` contra a VPS

#### Scenario: Secrets de deploy ausentes
- **WHEN** os secrets `DEPLOY_*` não existem no repositório
- **THEN** o deploy normal continua funcionando

#### Scenario: Backup instalado sob demanda
- **WHEN** o `instalar-backup.yml` é disparado manualmente na `main`
- **THEN** entrega os scripts e units do backup, repete o SSH só quando ele sai com 255 e não altera `/srv/backups/.rclone.conf`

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

### Requirement: Publicação fatal
O passo de publicação no GHCR MUST NOT ser `continue-on-error` nem ter `if` próprio (roda só com os passos anteriores bem-sucedidos): se a publicação falha, o job falha, pois o puxador da VPS só implanta o que foi publicado. Ao falhar, `publicar-ghcr.sh` MUST emitir `::error::` dizendo que a publicação falhou, que o puxador NÃO receberá a versão e, quando for o caso, que `:main` não mudou.

#### Scenario: GHCR fora do ar
- **WHEN** a publicação falha
- **THEN** o job termina vermelho com o `::error::` explícito e `:main` não muda

#### Scenario: Build ou validação do pacote falha
- **WHEN** o build das imagens ou a validação do pacote falha
- **THEN** o passo de publicação é pulado e nada é enviado ao GHCR

### Requirement: Pacotes vinculados ao repositório e credenciais mínimas
Os Dockerfiles das imagens e do pacote MUST declarar `LABEL org.opencontainers.image.source` com a URL do repositório; o dono do GHCR MUST ser derivado de `${GITHUB_REPOSITORY_OWNER,,}`; o login MUST ser desfeito (`docker logout`) mesmo em falha; a documentação MUST registrar as configurações manuais do GitHub (pacotes só com este repositório em `Write` e privados, environment `production` limitado à `main`, branch protection).

#### Scenario: Pacote criado pela primeira vez
- **WHEN** o pacote é publicado
- **THEN** herda do repositório o vínculo pela label `source`

#### Scenario: Falha no meio da publicação
- **WHEN** o script falha depois do login
- **THEN** `docker logout ghcr.io` é executado

### Requirement: Publicação e workflows de SSH só na main
O job `deploy` (publicação, único com `packages: write`) do `deploy.yml`, o `sincronizar-env.yml` e o `instalar-backup.yml` MUST executar somente em `refs/heads/main`; o `sincronizar-env.yml` e o `instalar-backup.yml` MUST usar grupo de concorrência próprio.

#### Scenario: workflow_dispatch em outra branch
- **WHEN** o workflow é disparado manualmente em uma branch que não é a `main`
- **THEN** o job de deploy (ou de sincronização/backup) não executa

#### Scenario: Sincronização durante um deploy
- **WHEN** o `sincronizar-env` é acionado com um deploy pendente
- **THEN** o deploy não é cancelado
