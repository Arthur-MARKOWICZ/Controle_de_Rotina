# Design

## Context

Hoje o `deploy.yml` constrói `controle-rotina-{backend,frontend}:latest`, envia por `docker save | ssh docker load` e sobe com `compose up --force-recreate`. Os segredos chegam à VPS só como `export` via stdin (`COMPOSE_DISABLE_ENV_FILE=1`); não há arquivo de ambiente na VPS. O padrão de entregar scripts de `infra/backup/` por `tar | ssh` já existe. Ver proposal.md para a motivação.

## Goals / Non-Goals

**Goals:**
- Voltar à versão anterior com um comando executado na VPS, sem build, sem rede e sem GitHub Actions.
- Scripts testáveis sem Docker real (`docker` simulado, como em `infra/backup/test.sh`).

**Non-Goals:**
- Rollback de schema; rollback automático em falha de deploy; registry externo.

## Decisions

1. **Versão = `${GITHUB_SHA:0:12}`**, passada como `APP_VERSION`. `compose.yaml` usa `${APP_VERSION:-latest}`: a validação do compose no CI e o uso local continuam sem variável. Alternativa (tag de data/run number) descartada: o SHA liga a imagem ao commit diretamente.
2. **Só a tag versionada viaja para a VPS** (`docker image save …:$APP_VERSION`). O build local continua marcando `latest` também, mas a VPS deixa de recebê-la. Evita `latest` ambíguo e dispensa decidir quem “é” o latest.
3. **Registro em `.current`/`.previous`** (um SHA por arquivo, em `/srv/controle-rotina`), escrito por `registrar-versao.sh <sha>` só depois dos health checks. É idempotente (mesmo SHA não sobrescreve `.previous`) e grava via arquivo temporário + `mv`. Alternativa (derivar do `docker ps`) descartada: não distingue “anterior” de “qualquer imagem velha”.
4. **Retenção no mesmo script**: depois de registrar, lista as tags `controle-rotina-{backend,frontend}:<12 hex>` por data de criação, mantém as 3 mais novas mais `.current` e `.previous`, remove o resto com `docker image rm`. Nunca toca `latest` nem outras imagens.
5. **`runtime.env` (0600) na VPS** com os mesmos `export` que o deploy já gera, escrito atomicamente a cada deploy. O rollback precisa recriar o backend, que exige todos os segredos na interpolação do compose. Alternativas: (a) rollback via workflow do GitHub, que reaproveita os secrets mas depende do GitHub no incidente e não é “um comando na VPS”; (b) reconstruir o ambiente a partir de `docker inspect`, frágil porque o compose renomeia variáveis (`POSTGRES_PASSWORD` → `SPRING_DATASOURCE_PASSWORD`). O custo de (c) arquivo em repouso é baixo: o usuário `deploy` (grupo docker) já lê os mesmos valores via `docker inspect`.
6. **`rollback.sh [sha]`**: valida o argumento (`^[0-9a-f]{12}$`), descobre a versão realmente em execução pela tag da imagem do container backend (`compose ps -q` + `docker inspect`; um deploy que falhou no health check deixa `.current` desatualizado), resolve o alvo (`.previous` se omitido; `.current` se a versão em execução divergir dele, com aviso) e usa a versão em execução na guarda "já em uso" e para virar `.previous`, exige as duas imagens locais, imprime o aviso Flyway, carrega `runtime.env`, roda o mesmo `compose up --no-deps --no-build --pull never --force-recreate --wait` do deploy para backend e frontend com `APP_VERSION=<alvo>`, repete os `curl` de health e só então troca `.current`/`.previous`. Rodar duas vezes alterna entre as duas versões (roll-forward gratuito).
7. **Entrega dos scripts** em passo fatal novo do `deploy.yml`, antes de enviar imagens, para `/srv/controle-rotina/` (`rollback.sh`, `registrar-versao.sh`). Diferente do backup, falha aqui aborta o deploy: sem esses scripts não há rollback.

## Risks / Trade-offs

- [Rollback com migration já aplicada pode derrubar o backend antigo] → aviso no script e no runbook; health check falho não troca o registro; migrations devem seguir expand/contract.
- [Segredos em repouso em `runtime.env`] → modo 0600, dono `deploy`, escrita atômica; documentado no runbook.
- [Primeiro deploy após esta change não tem `.previous`] → `rollback.sh` falha com mensagem clara; o rollback só vale a partir do segundo deploy versionado.
- [Imagem anterior removida manualmente ou por `docker system prune`] → `rollback.sh` verifica a existência antes de tocar nos containers.
- [Janela de ~1 min fora do ar durante o recreate] → mesma do deploy normal; aceito.
