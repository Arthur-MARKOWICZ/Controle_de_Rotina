# Publicação no GHCR, puxador da VPS e sincronização do env

Change OpenSpec: `deploy-por-pull-ghcr`. Na **fase de convivência** o deploy por SSH segue como era e é ele que atualiza a produção; o CI **só acrescenta** a publicação. O puxador (repositório `vps-infra`) só passa a agir na virada (tasks 2.4/2.5).

## O que o CI publica (push na `main`, depois dos testes)

Job `deploy` de `.github/workflows/deploy.yml` (único com `packages: write`), executado por `infra/deploy/publicar-ghcr.sh` **depois** do deploy por SSH, com o `GITHUB_TOKEN`. O job só roda em `refs/heads/main` (um `workflow_dispatch` de outra ref é ignorado). O dono do GHCR vem de `${GITHUB_REPOSITORY_OWNER,,}`.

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

- **Independe do SSH.** O passo usa `if: !cancelled() && github.ref == refs/heads/main && steps.build-imagens.outcome == success && steps.validar-pacote.outcome == success`: roda mesmo se o SSH falhou (timeout de conexão, por exemplo), pois só usa as imagens locais e o repositório. O job fica vermelho pelo SSH, mas as imagens são publicadas; o backup diário (depende do SSH) continua pulado.
- **Falha não derruba o deploy (convivência).** O passo é `continue-on-error: true` e emite `::warning::produção atualizada pelo SSH; publicação no GHCR falhou`. Ele vira fatal (remover o `continue-on-error`) na virada, task 2.4.
- **`:main` não anda para trás.** Só avança se `GITHUB_SHA` for o topo atual de `origin/main` (`git ls-remote`). Em rerun de commit antigo ("não é o topo") publica só `:<sha12>`, emite `::warning::` e sai com 0. Se a **consulta** ao `ls-remote` falhar (3 tentativas com pausa), o script **falha** (exit 1, mensagem clara) e `:main` não se move; o passo fica com aviso visível no job (o `continue-on-error` da convivência impede que o deploy fique vermelho).
- **A tag `:<sha12>` do pacote nunca é sobrescrita.** `imagetools inspect` distingue "não encontrado" (`manifest unknown|MANIFEST_UNKNOWN|name unknown|NAME_UNKNOWN|: not found|no such manifest`; publica: sobe as imagens, gera o `IMAGENS.lock`, monta e sobe o pacote) de qualquer outro erro (`denied|unauthorized|forbidden|timeout|connection` e o que não for reconhecido): neste caso aborta sem reconstruir nem mover tag. Se o pacote já existe, nada é reenviado; só o `:main` é reapontado (`imagetools create`), pacote por último.
- `docker logout ghcr.io` roda em `trap`, também em falha.
- Os 3 Dockerfiles têm `LABEL org.opencontainers.image.source=https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina`, que vincula os pacotes ao repositório (herdam as permissões dele).

Extrair o pacote à mão: `id=$(docker create ghcr.io/<dono>/controle-rotina-deploy:main) && docker cp "$id:/compose.yaml" . && docker rm "$id"`.

## Configurações manuais no GitHub

Não dá para versionar; faça uma vez e confira depois de cada pacote novo.

1. **Pacotes no GHCR** (Profile → Packages → `controle-rotina-backend`, `controle-rotina-frontend`, `controle-rotina-deploy` → Package settings):
   - *Manage Actions access*: adicione **só** o repositório `Controle_de_Rotina` com papel **Write**.
   - *Danger Zone → visibilidade*: **Private**. A VPS lê com o token `read:packages` já existente no usuário `deploy`.
2. **Environment `production`** (Settings → Environments): *Deployment branches and tags* = **Selected branches** → `main`. Os secrets `DEPLOY_*` e do app ficam no environment; assim nenhuma outra ref os lê.
3. **Branch protection da `main`**: exigir PR e os checks do `deploy.yml` (job `validate`); sem push direto nem force-push. É o que garante que "topo da `main`" é código revisado.

## Marcador `.deploy-ssh-ativo` (convivência)

O deploy por SSH cria `/srv/controle-rotina/.deploy-ssh-ativo` enquanto a fase de convivência durar. **O puxador recusa agir se o marcador existir**, evitando dois mecanismos mexendo nos containers. A virada (2.4) o remove (`rm /srv/controle-rotina/.deploy-ssh-ativo`) junto com os passos de SSH do `deploy.yml`.

- **Retry e reruns.** `docker login`, `docker push` e `ls-remote` repetem 3 vezes com pausa. Em rerun do mesmo commit com o pacote ausente, `backend:<sha12>`/`frontend:<sha12>` que já existem não são re-empurrados (baixa-se o digest remoto). O passo tem `timeout-minutes: 10`. O aviso "produção atualizada pelo SSH; publicação falhou" só aparece para falhas da fase de publicação; SHA/dono/token inválidos dão aviso distinto ("não iniciada").
- **A confirmar no primeiro run real:** o texto exato do "não encontrado" do GHCR. Mensagem não reconhecida cai em erro e aborta (seguro), então um texto novo aparece como falha, não como publicação indevida.

## Requisitos da VPS e tokens

- `docker compose` v2 e `python3` instalados na VPS (usados pelo puxador).
- Token do GitHub do puxador: **fino**, com `Deployments: write` **e** `Contents: read` (o `Contents: read` é obrigatório para a checagem de downgrade em `agir`, via API de compare).
- `REPO_GITHUB=Arthur-MARKOWICZ/Controle_de_Rotina` na configuração do projeto.

## Puxador (`vps-infra`): operação

O puxador roda por timer (60 s) no usuário `deploy`. Por projeto, `MODO` = `observar` (só registra o que faria) ou `agir`.

**Ordem de configuração para ligar:**

1. Puxador em `observar`; confira no `journalctl --user -u puxar-deploys` que ele detecta cada versão publicada.
2. **Desligue o deploy por SSH** (remova os passos de SSH do `deploy.yml` e o marcador `.deploy-ssh-ativo`) **antes** de trocar para `agir`.
3. Troque o `MODO` para `agir`.

Disparo manual (sem esperar o timer): `systemctl --user start puxar-deploys.service`.

Estado em `/srv/controle-rotina`: `.current`, `.previous`, `.current_full`, `.digest` e `compose.yaml.prev` (guardado para o rollback).

- **Versão marcada como falha** (`.falhou-<sha12>`): o puxador não tenta o mesmo SHA de novo. Para forçar nova tentativa sem commit novo: `rm /srv/controle-rotina/.falhou-<sha12>` e dispare o serviço.
- **Digest marcado como falho** (`.digest-falhou`): idem para o digest do pacote; `rm /srv/controle-rotina/.digest-falhou`.
- Falha transitória (GHCR/rede fora) **não** marca o SHA como falho; é tentada de novo no próximo ciclo.
- O puxador valida o `runtime.env` antes de agir: arquivo regular, `0600`, dono `deploy`, termina com `# fim` e variáveis de `ENV_OBRIGATORIAS` não vazias.
- Pull é por digest, conforme o `IMAGENS.lock`; downgrade é recusado comparando `VERSION_FULL` com `.current_full` pela API de compare do GitHub.

## Hook `deploy-hook.sh pre-up <sha12>`

Chamado pelo puxador depois do `pull` e antes do `compose up` do app, com `BASE_DIR`, `PROJETO` e as variáveis do `runtime.env` no ambiente. Valida `POSTGRES_*`, confere as imagens locais, sobe o postgres e ajusta a senha do role (`ALTER ROLE ... \gexec`, senha só via ambiente do container). Saída diferente de 0 aborta o deploy.

## Sincronizar o `runtime.env` (disparo manual)

Actions → **Sincronizar runtime.env na VPS** → *Run workflow* (ou `gh workflow run sincronizar-env.yml`). Só roda na `main`. Rode quando um secret/variável de produção mudar.

- `infra/deploy/montar-env.sh` valida (as mesmas regras do deploy) e gera o arquivo, que termina com a linha sentinela `# fim`.
- `infra/deploy/enviar-env.sh` grava no remoto: `rm -f` do `.new`, `0600`, confere a sentinela no remoto **antes** do `mv` atômico; se o fluxo chegar cortado, o `runtime.env` anterior fica intacto.
- O SSH só é repetido (até 5x) quando sai com 255 (sem conexão); qualquer outra falha aparece com a causa real e não é repetida.
- Grupo de concorrência próprio (`sincronizar-env-controle-rotina`): não cancela nem espera um deploy.

## Rollback

`/srv/controle-rotina/rollback.sh [sha12]`: ver `docs/deploy/rollback.md`. O **rollback automático do puxador é próprio** (volta para `.current`, usando `compose.yaml.prev`, e marca o SHA como falho); o `rollback.sh` do pacote continua sendo o rollback **manual**.

## Evolução futura

Assinar as imagens (cosign) e anexar attestation de proveniência ao pacote, para o puxador verificar a origem antes de executar o hook. Fora do escopo desta change; hoje a confiança vem do `GITHUB_TOKEN` restrito, do environment `production` limitado à `main` e do digest do `IMAGENS.lock`.

## Pendente (depende do puxador na VPS)

Virar a chave (tasks 2.4/2.5): remover os passos de SSH do `deploy.yml`, remover o marcador `.deploy-ssh-ativo`, tornar a publicação fatal e colocar o puxador em `agir`.
