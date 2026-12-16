# Proposal

## Why

Se um deploy quebra a produção, a imagem anterior vira dangling (`deploy.yml` só usa `:latest` e `docker image load` sobrescreve a tag) e não existe comando para voltar: a única saída é reverter o commit e esperar ~15–20 min de pipeline. Achado PRD-004 da auditoria de produção (issue #148, severidade alta).

## What Changes

- As duas imagens (backend e frontend) passam a ser construídas e enviadas com tag do SHA curto do commit; o `compose.yaml` referencia `…:${APP_VERSION}` (padrão `latest` para dev/validação).
- O deploy grava a versão em uso (`.current`) e a anterior (`.previous`) em `/srv/controle-rotina`, só depois do health check passar, e remove as imagens além das 3 últimas (nunca a atual nem a anterior).
- Novo `rollback.sh` na VPS: um comando recria backend e frontend na versão anterior (ou numa versão informada) em menos de 2 min e troca `.current`/`.previous`.
- O deploy passa a gravar o ambiente de runtime em arquivo `0600` na VPS (`runtime.env`), necessário para o rollback recriar o backend sem o GitHub Actions.
- Seção de rollback no runbook de deploy, com o aviso de que migration Flyway não volta sozinha.

Fora de escopo: rollback automático quando o deploy falha, rollback de schema/migrations, rollback pelo GitHub Actions, registry de imagens, rollback do Postgres.

## Capabilities

### New Capabilities
- `deploy-rollback`: versionamento das imagens de produção por commit, registro da versão atual/anterior, retenção das 3 últimas e retorno à versão anterior por um comando.

### Modified Capabilities

## Impact

- `.github/workflows/deploy.yml`: tag por SHA, `docker save`/`load` da tag versionada, entrega de scripts, `APP_VERSION` no `compose up`, registro da versão e limpeza.
- `compose.yaml`: `image: …:${APP_VERSION:-latest}` em backend e frontend.
- Novo `infra/deploy/` (`rollback.sh`, `registrar-versao.sh`, `test.sh`) entregue em `/srv/controle-rotina/`.
- Novo `docs/deploy/rollback.md`.
- VPS: arquivos `.current`, `.previous`, `runtime.env` (segredos em repouso, modo 0600, mesmo usuário que já lê esses valores via `docker inspect`).
- Primeiro deploy após a mudança não tem versão anterior; o rollback só existe a partir do segundo.
