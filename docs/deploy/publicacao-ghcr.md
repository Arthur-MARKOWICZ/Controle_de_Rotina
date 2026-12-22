# Deploy por pull: publicação no GHCR, puxador da VPS e sincronização do env

Change OpenSpec: `deploy-por-pull-ghcr`. **O CI constrói e publica; o puxador na VPS (repositório `vps-infra`) implanta.** O `deploy.yml` não abre SSH nem envia imagens: os únicos usos de SSH são os workflows **manuais** `sincronizar-env.yml` e `instalar-backup.yml`.

```
push na main -> validate -> deploy.yml (build + publica no GHCR) -> puxador (timer 60 s) -> compose up + health -> Deployment no GitHub
```

## O que o CI publica (push na `main`, depois dos testes)

Job `deploy` de `.github/workflows/deploy.yml` (único com `packages: write`): constrói as imagens, valida o pacote e o Compose e executa `infra/deploy/publicar-ghcr.sh` com o `GITHUB_TOKEN` (o `deploy.yml` não usa nenhum outro secret). O job só roda em `refs/heads/main` (um `workflow_dispatch` de outra ref é ignorado). O dono do GHCR vem de `${GITHUB_REPOSITORY_OWNER,,}`.

| Imagem | Tags |
|---|---|
| `ghcr.io/<dono>/controle-rotina-backend` | `<sha12>`, `main` |
| `ghcr.io/<dono>/controle-rotina-frontend` | `<sha12>`, `main` |
| `ghcr.io/<dono>/controle-rotina-deploy` (pacote) | `<sha12>`, `main` |

Pacote (`infra/deploy/pacote/Dockerfile`, `FROM scratch`), exatamente estes arquivos:

| Arquivo | Conteúdo |
|---|---|
| `compose.yaml` | compose do commit (validado com `config --quiet` antes de publicar) |
| `VERSION` | `sha12` |
| `VERSION_FULL` | `GITHUB_SHA` com 40 hex (o puxador compara com `.current_full` e recusa downgrade) |
| `IMAGENS.lock` | uma linha por serviço, `<serviço>=<repo-ghcr>@sha256:<64hex>`; gerado **depois** do push das imagens |
| `registrar-versao.sh`, `rollback.sh`, `deploy-hook.sh` | scripts do projeto |

Regras da publicação:

- **Fatal.** O passo não tem `continue-on-error` nem `if` próprio: se a publicação falha, o job `deploy` fica vermelho, porque o puxador só implanta o que foi publicado. O script emite `::error::publicação no GHCR falhou: o puxador NÃO receberá esta versão e a produção não será atualizada` (com `; :main não mudou` quando a tag ainda não tinha começado a andar). Reexecutar o job publica de novo.
- **`:main` não anda para trás.** Só avança se `GITHUB_SHA` for o topo atual de `origin/main` (`git ls-remote`). Em rerun de commit antigo ("não é o topo") publica só `:<sha12>`, emite `::warning::` e sai com 0. Se a **consulta** ao `ls-remote` falhar (3 tentativas com pausa), o script **falha** (exit 1, mensagem clara) e `:main` não se move; o job fica vermelho.
- **A tag `:<sha12>` do pacote nunca é sobrescrita.** `imagetools inspect` distingue "não encontrado" (`manifest unknown|MANIFEST_UNKNOWN|name unknown|NAME_UNKNOWN|: not found|no such manifest`; publica: sobe as imagens, gera o `IMAGENS.lock`, monta e sobe o pacote) de qualquer outro erro (`denied|unauthorized|forbidden|timeout|connection` e o que não for reconhecido): neste caso aborta sem reconstruir nem mover tag. Se o pacote já existe, nada é reenviado; só o `:main` é reapontado (`imagetools create`), pacote por último.
- `docker logout ghcr.io` roda em `trap`, também em falha.
- Os 3 Dockerfiles têm `LABEL org.opencontainers.image.source=https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina`, que vincula os pacotes ao repositório (herdam as permissões dele).

Extrair o pacote à mão: `id=$(docker create ghcr.io/<dono>/controle-rotina-deploy:main) && docker cp "$id:/compose.yaml" . && docker rm "$id"`.

## Configurações manuais no GitHub

Não dá para versionar; faça uma vez e confira depois de cada pacote novo.

1. **Pacotes no GHCR** (Profile → Packages → `controle-rotina-backend`, `controle-rotina-frontend`, `controle-rotina-deploy` → Package settings):
   - *Manage Actions access*: adicione **só** o repositório `Controle_de_Rotina` com papel **Write**.
   - *Danger Zone → visibilidade*: **Private**. A VPS lê com o token `read:packages` já existente no usuário `deploy`.
2. **Environment `production`** (Settings → Environments): *Deployment branches and tags* = **Selected branches** → `main`. Os secrets `DEPLOY_*` e do app ficam no environment e só são lidos pelos workflows manuais `sincronizar-env` e `instalar-backup`; assim nenhuma outra ref os lê.
3. **Branch protection da `main`**: exigir PR e os checks do `deploy.yml` (job `validate`); sem push direto nem force-push. É o que garante que "topo da `main`" é código revisado.

## Retry e confirmações

- **Retry e reruns.** `docker login`, `docker push` e `ls-remote` repetem 3 vezes com pausa. Em rerun do mesmo commit com o pacote ausente, `backend:<sha12>`/`frontend:<sha12>` que já existem não são re-empurrados (baixa-se o digest remoto). O passo tem `timeout-minutes: 10`. O `::error::` "publicação no GHCR falhou" aparece para falhas da fase de publicação; SHA/dono/token inválidos dão um `::error::` distinto ("não iniciada").
- **A confirmar no primeiro run real:** o texto exato do "não encontrado" do GHCR. Mensagem não reconhecida cai em erro e aborta (seguro), então um texto novo aparece como falha, não como publicação indevida.

## Requisitos da VPS e tokens

- `docker compose` v2 e `python3` instalados na VPS (usados pelo puxador).
- Token do GitHub do puxador: **fino**, com `Deployments: write` **e** `Contents: read` (o `Contents: read` é obrigatório para a checagem de downgrade em `agir`, via API de compare).
- `REPO_GITHUB=Arthur-MARKOWICZ/Controle_de_Rotina` na configuração do projeto.

## Puxador (`vps-infra`): operação

O puxador roda por timer (60 s) no usuário `deploy`. Por projeto, `MODO` = `observar` (só registra o que faria) ou `agir`.

**Ordem para ligar o `agir` (virada, task 2.4):**

1. O `deploy.yml` já sem SSH está na `main` (este PR).
2. Na VPS, remova o marcador deixado pelo último deploy por SSH: `rm -f /srv/controle-rotina/.deploy-ssh-ativo` (o puxador recusa agir enquanto ele existir).
3. Troque o `MODO` do Rotina para `agir`, dispare o serviço e confira o log.

Para voltar atrás: `MODO=observar` e, se preciso, reativar os passos de SSH do `deploy.yml` (estão no histórico do git).

## Acompanhar e operar na VPS (usuário `deploy`)

- Log: `journalctl --user -u puxar-deploys -f`.
- Disparo manual: `systemctl --user start puxar-deploys.service`.
- Resultado: Deployment do commit no GitHub (aba *Environments*) e alerta no Alertmanager em falha.
- Rollback **automático**: se o health falha depois da troca, o puxador volta para `.current` (com `compose.yaml.prev`), marca o SHA como `.falhou-<sha12>`, o Deployment fica `failure` e o SHA não é repetido.
- Rollback **manual**: `/srv/controle-rotina/rollback.sh [sha12]` (ver `docs/deploy/rollback.md`).
- Limpar `.falhou-<sha12>` (forçar nova tentativa do mesmo SHA): `rm /srv/controle-rotina/.falhou-<sha12>` e disparar o serviço. Vale o mesmo para `.digest-falhou`.

Disparo manual (sem esperar o timer): `systemctl --user start puxar-deploys.service`.

Estado em `/srv/controle-rotina`: `.current`, `.previous`, `.current_full`, `.digest` e `compose.yaml.prev` (guardado para o rollback).

- **Versão marcada como falha** (`.falhou-<sha12>`): o puxador não tenta o mesmo SHA de novo. Para forçar nova tentativa sem commit novo: `rm /srv/controle-rotina/.falhou-<sha12>` e dispare o serviço.
- **Digest marcado como falho** (`.digest-falhou`): idem para o digest do pacote; `rm /srv/controle-rotina/.digest-falhou`.
- Falha transitória (GHCR/rede fora) **não** marca o SHA como falho; é tentada de novo no próximo ciclo.
- O puxador valida o `runtime.env` antes de agir: arquivo regular, `0600`, dono `deploy`, termina com `# fim` e variáveis de `ENV_OBRIGATORIAS` não vazias.
- Pull é por digest, conforme o `IMAGENS.lock`; downgrade é recusado comparando `VERSION_FULL` com `.current_full` pela API de compare do GitHub.

## Hook `deploy-hook.sh pre-up <sha12>`

Chamado pelo puxador depois do `pull` e antes do `compose up` do app, com `BASE_DIR`, `PROJETO` e as variáveis do `runtime.env` no ambiente. Valida `POSTGRES_*`, confere as imagens locais, sobe o postgres e ajusta a senha do role (`ALTER ROLE ... \gexec`, senha só via ambiente do container). Saída diferente de 0 aborta o deploy.

## Sincronizar o `runtime.env` (disparo manual, único SSH junto com o backup)

Actions → **Sincronizar runtime.env na VPS** → *Run workflow* (ou `gh workflow run sincronizar-env.yml`). Só roda na `main`. Rode quando um secret/variável de produção mudar.

- `infra/deploy/montar-env.sh` valida (as mesmas regras do deploy) e gera o arquivo, que termina com a linha sentinela `# fim`.
- `infra/deploy/enviar-env.sh` grava no remoto: `rm -f` do `.new`, `0600`, confere a sentinela no remoto **antes** do `mv` atômico; se o fluxo chegar cortado, o `runtime.env` anterior fica intacto.
- O SSH só é repetido (até 5x) quando sai com 255 (sem conexão); qualquer outra falha aparece com a causa real e não é repetida.
- Grupo de concorrência próprio (`sincronizar-env-controle-rotina`): não cancela nem espera um deploy.

## Rollback

`/srv/controle-rotina/rollback.sh [sha12]`: ver `docs/deploy/rollback.md`. O **rollback automático do puxador é próprio** (volta para `.current`, usando `compose.yaml.prev`, e marca o SHA como falho); o `rollback.sh` do pacote continua sendo o rollback **manual**.

## Evolução futura

Assinar as imagens (cosign) e anexar attestation de proveniência ao pacote, para o puxador verificar a origem antes de executar o hook. Fora do escopo desta change; hoje a confiança vem do `GITHUB_TOKEN` restrito, do environment `production` limitado à `main` e do digest do `IMAGENS.lock`.

## Backup diário (disparo manual)

Actions → **Instalar backup diário na VPS** → *Run workflow* (ou `gh workflow run instalar-backup.yml`). Só na `main`, `environment: production`, grupo de concorrência próprio. `infra/deploy/instalar-backup.sh` entrega `infra/backup` (scripts e units) por `tar | ssh`, é idempotente, não toca em `/srv/backups/.rclone.conf` nem ativa o timer (ver `docs/deploy/backup-restore.md`), e só repete o SSH (até 5x) quando ele sai com 255. Falha de `systemctl --user daemon-reload` só avisa. Como o deploy não instala mais o backup, rode-o quando `infra/backup` mudar.

## Pendente

Task 2.5 (teste de falha com health quebrado), 3.3 (configurações manuais acima) e o primeiro deploy real pelo puxador em `agir`.
