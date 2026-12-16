# Tasks

## 1. Scripts da VPS

- [x] 1.1 Criar `infra/deploy/registrar-versao.sh <sha>`: valida o SHA (12 hex), grava `.current`/`.previous` de forma atômica e idempotente e remove imagens além das 3 últimas preservando atual e anterior; verificar com `infra/deploy/test.sh` (docker simulado) cobrindo os cenários de registro e retenção do spec
- [x] 1.2 Criar `infra/deploy/rollback.sh [sha]`: validação do argumento, alvo `.previous`, checagem das imagens, aviso Flyway, `compose up` com `APP_VERSION`, health check e troca dos arquivos só em sucesso; verificar com `infra/deploy/test.sh` cobrindo todos os cenários de rollback do spec (feliz, versão informada, sem anterior, imagem ausente, formato inválido, health falho, aviso antes de agir)
- [x] 1.3 Garantir em `infra/deploy/test.sh` a regra 1+3+3 (≥1 feliz, ≥3 anomalias, ≥3 erros esperados com código de saída e mensagem) e rodá-lo: `bash infra/deploy/test.sh` termina com exit 0

## 2. Compose e pipeline

- [x] 2.1 Em `compose.yaml`, trocar `image` de backend e frontend para `…:${APP_VERSION:-latest}`; verificar com `docker compose -f compose.yaml config --quiet` sem `APP_VERSION` e com `APP_VERSION=abc123def456`
- [x] 2.2 Em `deploy.yml`, definir `APP_VERSION=${GITHUB_SHA:0:12}`, construir com tag versionada (mantendo `latest` local) e enviar apenas a tag versionada por `docker image save`; verificar lendo o diff e com `actionlint`/`yaml` válido
- [x] 2.3 Em `deploy.yml`, adicionar passo fatal antes do envio de imagens que entrega `rollback.sh` e `registrar-versao.sh` para `/srv/controle-rotina/`; verificar pelo diff e pelo YAML válido
- [x] 2.4 No script remoto do deploy: exportar `APP_VERSION`, inspecionar as imagens versionadas, gravar `runtime.env` (0600, atômico) com os `export` existentes, e chamar `registrar-versao.sh "$APP_VERSION"` somente após os `wait_for_http`; verificar pelo diff que o registro vem depois dos health checks e que nenhum segredo vai para o log (`set +x` mantido)

## 3. Documentação

- [x] 3.1 Criar `docs/deploy/rollback.md` com comando, como ver a versão em execução (`docker ps`/`.current`), aviso Flyway/quando não usar, limitação do primeiro deploy, `runtime.env` e espaço para o registro do teste em produção; verificar que cada comando citado existe nos scripts
- [x] 3.2 Referenciar o runbook de rollback em `docs/deploy/https-producao.md` (ou onde o deploy é descrito) e atualizar `AGENTS.md` se houver menção a deploy; verificar com `grep -rn "rollback" docs AGENTS.md`

## Workflow follow-up

- Após o deploy desta change na VPS: fazer um segundo deploy, executar `rollback.sh` uma vez em produção, conferir a versão em execução e registrar data e resultado em `docs/deploy/rollback.md` (critério de aceite da issue #148; exige acesso à VPS).
- Arquivar a change depois do review e confirmar o CI/deploy.
