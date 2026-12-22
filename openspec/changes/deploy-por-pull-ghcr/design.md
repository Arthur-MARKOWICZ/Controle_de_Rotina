## Context

Ver `proposal.md` para a motivação. Hoje, nos dois projetos, o job de deploy constrói as imagens no runner, abre vários `ssh`/`scp` para a VPS, envia as imagens por `docker image save | gzip | ssh docker load` e executa um script remoto com a lógica do deploy: valida e grava o `runtime.env` a partir dos secrets, ajusta a senha do role do Postgres, `docker compose up --no-build --pull never --wait`, health checks, e (só no Rotina) `registrar-versao.sh` e `rollback.sh`. O Rotina usa tags por SHA e mantém `.current`/`.previous` e as 3 últimas imagens; o Gastos usa só `latest`, sem rollback.

A VPS (Hostinger KVM 2, Ubuntu 26.04) hospeda 7 projetos Compose, já usa systemd de usuário para o backup do Rotina, já baixa imagens do GHCR para outros projetos (Caminho_de_Fe, game-tracker, Controle-horas), e roda Prometheus, Alertmanager e node exporter (repositório `vps-infra`). O `sshd` e o firewall não bloqueiam: a perda é no caminho runner → VPS.

## Goals / Non-Goals

**Goals:**
- Eliminar a dependência de conexão de entrada para implantar Rotina e Gastos.
- Preservar o que o deploy atual garante: health check, registro de versão, rollback, validação de variáveis, retenção de imagens.
- Um mecanismo único na VPS para os dois projetos, com isolamento entre eles.
- Resultado do deploy visível fora da VPS.

**Non-Goals:**
- Migrar Caminho_de_Fe, game-tracker, Controle-horas e vps-infra.
- Mudar o que o deploy executa (compose, migrations, backup, nginx) além do necessário para o pull.
- Assinatura de imagens (cosign) e attestation de proveniência, múltiplos ambientes, deploy canário. Ver "Evolução futura" nos Riscos.

## Decisions

1. **Registro: GHCR**, com as imagens `ghcr.io/arthur-markowicz/<projeto>-<serviço>` e a tag do SHA de 12 caracteres, mais a tag móvel `main`. A VPS já faz login no GHCR para outros projetos; reaproveita-se a credencial de leitura (`read:packages`). Alternativa descartada: registry próprio na VPS (mais uma peça para operar).
2. **Pacote de deploy como imagem à parte** (`<projeto>-deploy:<sha12>`, `FROM scratch`, só arquivos): traz o `compose.yaml` e os scripts daquela versão e é a tag consultada pelo puxador. Mantém compose e imagens sempre da mesma versão, sem repositório clonado na VPS e sem enviar arquivos por SSH. A VPS extrai com `docker create` + `docker cp`. Alternativas descartadas: manter o compose no `vps-infra` (acopla mudança de app à de infra) e clonar o repositório na VPS (chave de deploy e `git` a mais).
3. **Puxador em `vps-infra/deploy-pull/`**: um script Bash, um arquivo de configuração por projeto (nome do projeto Compose, imagens, health URLs, diretório base) e units do systemd de usuário (service + timer a cada 60 s com `RandomizedDelaySec`). A lógica comum (consulta, trava, health, registro, rollback, retenção) é única; o que é específico do projeto (por exemplo, o ajuste de senha do Postgres do Rotina) fica num hook `deploy-hook.sh` dentro do pacote de deploy do projeto.
4. **Detecção por digest**: o puxador faz uma consulta leve ao GHCR pelo digest da tag `main` do pacote e compara com o último digest implantado (guardado em `.digest`). Só então baixa imagens. Evita baixar nada quando não há mudança.
5. **Serialização**: `flock` global por execução e limite de tempo por projeto (10 min). Cada projeto roda em subshell; falha de um é registrada e o laço segue.
6. **Rollback automático sem laço**: se o health falha depois da troca, o puxador restaura `.current` (lógica de `rollback.sh`, que passa a ser reaproveitada) e grava `.falhou-<sha>`; só tenta de novo com um SHA diferente. Hoje o rollback é manual; o manual continua existindo.
7. **Env na VPS**: `runtime.env` permanece em `/srv/<projeto>/runtime.env` (já existe pelo último deploy) e só muda pelo workflow manual `sincronizar-env`, que reaproveita as validações do deploy atual e envia por SSH com `ConnectTimeout` e repetição. Esse é o único uso de SSH que sobra, raro e curto.
8. **Resultado**: o puxador chama a API de Deployments do GitHub (`POST /repos/{r}/deployments` e `/statuses`) com um token fino (`Deployments: write` e `Contents: read`; este último é obrigatório para a checagem de downgrade em `agir`) guardado só na VPS, e escreve num arquivo `.prom` para o textfile collector do node exporter (`deploy_ultima_falha_timestamp`, `deploy_sha_info`). Uma regra em `vps-infra/observabilidade/prometheus/alerts.yml` dispara no Alertmanager já existente.
9. **Gastos ganha versionamento**: passa a construir com tag por SHA, publicar no GHCR e adotar `.current/.previous`, retenção e rollback do mesmo puxador. Sem isso o puxador não teria para onde voltar.
10. **Migração em fases** (ver Migration Plan), com Rotina como piloto.

## Contrato entre as partes (vps-infra, Rotina, Gastos)

Fixado para as três partes serem implementadas em paralelo sem divergir.

- **Imagens no GHCR** (owner minúsculo): `ghcr.io/arthur-markowicz/<projeto>-<serviço>:<sha12>` e `:main`. Projeto `controle-rotina`: serviços `backend`, `frontend`. Projeto `controle-gastos`: serviços `backend`, `web`. O `<sha12>` é `GITHUB_SHA[:12]`.
- **Nomes locais na VPS**: depois do `docker pull`, o puxador faz `docker tag` para o nome local `<projeto>-<serviço>:<sha12>`, o mesmo que o compose e o `registrar-versao.sh`/`rollback.sh` já usam. Assim o compose atual (`image: controle-rotina-backend:${APP_VERSION}`) não muda. O Gastos passa a usar `${APP_VERSION}` no lugar de `latest`.
- **Pacote de deploy** (contrato v2): imagem `ghcr.io/<dono>/<projeto>-deploy:<sha12>` e `:main`, `FROM scratch`, com na raiz **exatamente**: `compose.yaml`, `VERSION` (sha12), `VERSION_FULL` (`GITHUB_SHA`, 40 hex), `IMAGENS.lock`, `registrar-versao.sh`, `rollback.sh` e `deploy-hook.sh`. O `IMAGENS.lock` tem uma linha por serviço, `<serviço>=<repo-ghcr>@sha256:<64hex>`, e é gerado **depois** do push das imagens (o digest vem do push). O puxador extrai com `docker create` + `docker cp` para um diretório temporário, valida o compose e copia para `BASE_DIR` **só essa lista de arquivos**. O dono do GHCR é `${GITHUB_REPOSITORY_OWNER,,}`, não fixo.
- **Pull por digest e downgrade**: o puxador baixa cada imagem pelo digest do `IMAGENS.lock` (nunca pela tag móvel) e recusa downgrade comparando `VERSION_FULL` com `.current_full` pela API de compare do GitHub. Falhas transitórias (rede, GHCR/GitHub fora) não marcam o SHA como falho; há timeout com kill; antes de trocar o compose guarda `compose.yaml.prev` para o rollback automático; publica heartbeat e alertas no arquivo `.prom`.
- **`runtime.env`**: o puxador exige arquivo regular, `0600`, dono `deploy`, última linha `# fim` (sentinela) e as variáveis de `ENV_OBRIGATORIAS` não vazias.
- **Publicação (Rotina)**: `infra/deploy/publicar-ghcr.sh`. A publicação é **fatal** (sem `continue-on-error`) e, ao falhar, emite `::error::` dizendo que o puxador não receberá a versão. `:main` (imagens e pacote) só avança se `GITHUB_SHA` == topo de `origin/main` (`git ls-remote origin refs/heads/main`); senão publica só `:<sha12>` e avisa. `imagetools inspect` distingue "manifest unknown" (reconstrói) de qualquer outro erro (aborta sem reconstruir nem mover tags). A tag `:<sha12>` do pacote nunca é sobrescrita com outro digest: se já existe, nada é reenviado e só `:main` é reapontada.
- **Publicação e workflows de SSH só em `refs/heads/main`** (`deploy.yml` job `deploy`, `sincronizar-env.yml` e `instalar-backup.yml`, estes com grupo de concorrência próprio). O `sincronizar-env` só repete o ssh quando ele sai com 255 e grava com verificação da sentinela antes do `mv`.
- **Marcador de convivência** (histórico): o deploy por SSH criava `BASE_DIR/.deploy-ssh-ativo` e o puxador recusa agir se ele existir. O `deploy.yml` não o cria mais; na VPS ele precisa ser removido à mão antes de `agir` (um resto da última execução do SSH).
- **Hook**: `deploy-hook.sh pre-up <sha12>` é executado pelo puxador depois do `pull` e antes do `compose up`, com `BASE_DIR`, `PROJETO` e as variáveis de `runtime.env` no ambiente. Código de saída diferente de 0 aborta o deploy sem tocar nos containers. O Rotina usa o hook para o ajuste de senha do role do Postgres.
- **Configuração por projeto** em `vps-infra/deploy-pull/projetos.d/<projeto>.conf` (arquivo `KEY=VALUE` de shell): `PROJETO`, `BASE_DIR`, `REPO_GITHUB` (`Arthur-MARKOWICZ/Controle_de_Rotina`), `IMAGEM_PACOTE`, `IMAGENS` (lista `serviço=imagem-ghcr`), `HEALTH` (lista `nome=url`), `HEALTH_TENTATIVAS`, `MODO` (`observar` ou `agir`), `ENV_FILE` (padrão `runtime.env`).
- **Estado na VPS** em `BASE_DIR`: `.current`, `.previous`, `.current_full` (commit de 40 hex implantado), `.digest` (digest do pacote implantado), `compose.yaml.prev`, `.falhou-<sha12>`, `.digest-falhou` e o marcador `.deploy-ssh-ativo` (só na convivência).
- **Variáveis de ambiente do puxador**: `DOCKER`, `CURL`, `BASE_DIR` e `GHCR_API` sobrescrevíveis para testes; token do GitHub em `~/.config/puxar-deploys/github-token` (`0600`); login do GHCR já existente no usuário `deploy`.

## Risks / Trade-offs

- [Deploy deixa de ser instantâneo] → timer de 60 s; documentar `systemctl --user start puxar-deploys.service` para disparo manual.
- [Dependências da VPS] `docker compose` v2 e `python3` instalados (ver `docs/deploy/publicacao-ghcr.md`).
- [Publicação] `ls-remote` com falha é erro (não "não é o topo"); o texto do "não encontrado" do GHCR deve ser confirmado no primeiro run real.
- [Resultado some da aba Actions] → Deployments + alerta; sem isso um deploy quebrado passaria despercebido, então é requisito (não opcional).
- [Código do pacote de deploy roda na VPS] → mesma confiança de hoje (o CI já executa script remoto); o puxador só executa hooks do pacote cujo digest veio da tag `main` do repositório e roda como usuário `deploy`, sem root. Mitigações: environment `production` limitado à `main`, branch protection, pacotes privados com só este repositório em `Write`, pull por digest, recusa de downgrade e `:main` que não anda para trás.
- [GHCR fora do ar no merge] → a publicação é fatal: o job fica vermelho, `:main` não muda e a produção segue na versão anterior; reexecutar o job publica.
- [Rerun de commit antigo regride `:main` ou sobrescreve o pacote] → `:main` só avança no topo de `origin/main` e a tag `:<sha12>` do pacote é imutável.
- [Erro de rede lido como "pacote inexistente"] → só "manifest unknown" autoriza reconstruir; qualquer outro erro aborta.
- [`workflow_dispatch` em outra ref lendo secrets de produção] → `if: github.ref == 'refs/heads/main'` nos jobs com SSH/env e environment `production` com "Deployment branches = main".
- [`runtime.env` truncado ou com permissão frouxa] → sentinela `# fim` conferida no remoto antes do `mv` e revalidada pelo puxador (0600, dono, variáveis obrigatórias).
- [Evolução futura] assinatura das imagens (cosign) e attestation de proveniência do pacote, verificadas pelo puxador antes de executar o hook, ficam fora desta change; hoje a cadeia de confiança é token restrito + branch protegida + digest.
- [Token de leitura do GHCR e token do GitHub na VPS] → permissões mínimas, arquivo `0600`, nunca em log; rotacionáveis.
- [Concorrência com os outros projetos que usam Docker] → trava global só entre os deploys deste mecanismo; a VPS tem folga (CPU ~14%, 2,5 de 8 GB) e o build segue no runner.
- [Migrations Flyway não são revertidas pelo rollback] → o aviso do `rollback.sh` atual permanece; o puxador não reverte schema.
- [Dois mecanismos ao mesmo tempo na migração] → fases explícitas, o puxador em modo "só registra" antes de agir e o marcador `.deploy-ssh-ativo`, que o faz recusar agir enquanto o SSH de deploy existir. Ordem para ligar: SSH desligado e marcador removido **antes** de `agir`.

## Migration Plan

1. **vps-infra**: instalar o puxador com o modo `observar` (consulta e registra o que faria, sem alterar containers) para o Rotina.
2. **Rotina, publicar**: o workflow passa a publicar imagens e pacote no GHCR *além* do deploy por SSH atual (depois dele, `continue-on-error`, com o marcador `.deploy-ssh-ativo` criado pelo SSH). Conferir nos logs do puxador que ele detecta cada versão.
3. **Rotina, virar a chave** (2.4, **concluída no `deploy.yml`**; falta ligar o `agir` na VPS): remover do workflow os passos de SSH e envio de imagens, remover o marcador `.deploy-ssh-ativo`, tornar a publicação fatal e só então ligar o puxador em `agir`; o workflow `sincronizar-env` já existe e o backup diário passou para o `instalar-backup.yml` (manual). Acompanhar alguns deploys.
4. **Gastos** (mesmos passos 2 e 3), só depois de o Rotina estar estável por alguns deploys.
5. **Limpeza**: remover os secrets `DEPLOY_*` dos dois repositórios que não forem mais usados pelo `sincronizar-env`.

**Rollback da migração:** reativar os passos de SSH no `deploy.yml` (estão no histórico do git) e desligar o timer. As imagens e `.current/.previous` na VPS seguem válidos.

## Open Questions

- Intervalo do timer (60 s é o padrão proposto) e se vale um disparo por `repository_dispatch`/webhook depois que o pull estiver estável.
- Nome e visibilidade dos pacotes no GHCR para o Rotina (repositório público): manter privados, lendo com token, é o padrão assumido.
- Se o `deploy.yml` do Gastos tem etapas específicas (`compose.yaml.next`, nginx HTTPS) que precisam virar hooks do pacote de deploy; decidir ao detalhar o change do Gastos.
