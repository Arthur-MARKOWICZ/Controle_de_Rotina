# Tasks

## 1. Script de backup

- [x] 1.1 Criar `infra/backup/backup.sh` (dump em `.tmp`, `pg_restore --list`, `mv` atômico, retenção de 15 local, `trap` de limpeza) e verificar com um teste shell (bats ou script `assert`) cobrindo: sucesso, `pg_dump` falhando sem criar `.dump`, dump anterior preservado e retenção 15 sem apagar em falha.
- [x] 1.2 Adicionar ao script a cópia para o Drive (`rclone copyto`), retenção `--min-age 15d --drive-use-trash=false` e a checagem final com `rclone lsf`; verificar com o mesmo teste usando `rclone` simulado (falha de auth e dia sem dump devem dar exit 1 mantendo o dump local).

## 2. Agendamento e entrega

- [x] 2.1 Criar `infra/backup/controle-rotina-backup.service` e `.timer` (usuário, `OnCalendar=*-*-* 03:00:00 America/Sao_Paulo`, `Persistent=true`) e verificar com `systemd-analyze verify` e `systemd-analyze calendar`.
- [x] 2.2 Alterar `.github/workflows/deploy.yml` para copiar os scripts e units de `infra/backup/` (exceto `test.sh`) para `/srv/controle-rotina/backup/` e recarregar as units de usuário de forma idempotente; verificar com `actionlint` (ou o lint do CI) e revisão do diff do passo (idempotente, sem tocar `.rclone.conf`).

## 3. Restore

- [x] 3.1 Criar `infra/backup/restore.sh` (Postgres descartável, `pg_restore --clean --if-exists --no-owner`, contagem de linhas, limpeza do container) e verificar restaurando um dump real de teste: contagens exibidas e exit 0; com arquivo corrompido, exit 1.

## 4. Documentação

- [x] 4.1 Escrever `docs/deploy/backup-restore.md` (app OAuth em produção e `drive.file`, `rclone authorize` no PC, `.rclone.conf` 600, `loginctl enable-linger`, ativar timer, backup manual, restore, reautorização do token) e verificar por revisão que cada comando do documento existe nos scripts (a execução na VPS fica no follow-up de produção).

## Workflow follow-up

- Em produção (manual, fora do ship): criar o app OAuth e autorizar o `rclone`, fazer o deploy, rodar o serviço uma vez, conferir o dump local e no Drive, executar `restore.sh` com ele e, na madrugada seguinte, confirmar que o timer disparou e que restam 15 dumps em cada destino; seguir `docs/deploy/backup-restore.md` do começo ao fim como primeira verificação do documento; comentar o resultado na issue #146.
- Alerta ativo da falha de backup: issue #149.
