# Proposal

## Why

Hoje não existe backup do Postgres de produção. O único recurso é o snapshot semanal da VM inteira (perda de até 7 dias) e o restore volta a VPS toda, incluindo `controle-gastos` e `vps-infra`. Um `DELETE` errado ou uma migration ruim não tem volta seletiva. Bloqueador de go-live (issue #146, achado PRD-002 da auditoria de produção).

## What Changes

- Dump lógico diário (`pg_dump -Fc`) do banco `controle-rotina` às 03:00 BRT, agendado na VPS, gravado de forma atômica (sem deixar arquivo truncado como "último bom").
- Retenção de 15 dumps na VPS e dumps dos últimos 15 dias no Google Drive (cópia off-site via `rclone`), sem lotar o armazenamento.
- Verificação de falha: se o dump do dia não existir no Drive, o serviço termina com erro visível (alerta definitivo fica na issue #149).
- `restore.sh` que restaura um dump em Postgres descartável e confere contagens, provando que o backup é recuperável.
- Scripts versionados em `infra/backup/` e entregues à VPS pelo `deploy.yml`; procedimento em `docs/deploy/backup-restore.md`.

Fora de escopo: PITR/WAL archiving, restore automatizado periódico, backup do `controle-gastos`, criptografia do lado do cliente (`rclone crypt`).

## Capabilities

### New Capabilities
- `backup-banco-dados`: rotina diária de backup lógico do Postgres com retenção local e off-site, detecção de falha e restore verificável.

### Modified Capabilities

## Impact

- Novo `infra/backup/` (script de backup, script de restore, units systemd).
- `.github/workflows/deploy.yml`: passo que copia os scripts e units de `infra/backup/` para a VPS.
- Novo `docs/deploy/backup-restore.md`.
- VPS: pasta `/srv/backups/controle-rotina`, `rclone` instalado, `rclone.conf` com token OAuth (fora do repo, modo 600), timer systemd do usuário `deploy` com linger.
- Fora do código: criar app OAuth no Google Cloud (publicado em produção, escopo `drive.file`) e autorizar o `rclone` uma vez a partir do PC do usuário.
- Risco: o dump contém dados pessoais (LGPD) e fica em Drive pessoal; token OAuth pode expirar/ser revogado e quebrar a cópia off-site (mitigado pela checagem de falha).
