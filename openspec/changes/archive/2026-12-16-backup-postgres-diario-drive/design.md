# Design

## Context

Postgres 16 roda no serviço `postgres` do `compose.yaml` (projeto `controle-rotina`, `/srv/controle-rotina`, volume `postgres-data`). `POSTGRES_USER`/`POSTGRES_DB` são injetados pelo deploy e não existem em arquivo na VPS, mas existem dentro do container. O usuário `deploy` já roda `docker compose` por SSH e tem sudo NOPASSWD só para criar `/srv/controle-rotina`. O schema é gerido pelo Flyway, então um dump `-Fc` basta para restaurar. Motivação em proposal.md.

## Goals / Non-Goals

**Goals:**
- Backup diário sem intervenção, sem expor segredos novos na VPS além do token do Drive.
- Scripts versionados e entregues pelo deploy.
- Falha de backup nunca passa despercebida no estado do serviço.

**Non-Goals:**
- Alerta ativo (e-mail/Telegram): issue #149.
- Criptografia do lado do cliente e `rclone crypt`.
- Testar restore automaticamente de forma periódica.

## Decisions

- **systemd timer em modo usuário** (`~/.config/systemd/user`, `loginctl enable-linger deploy`, `OnCalendar=*-*-* 03:00:00 America/Sao_Paulo`, `Persistent=true`). Evita ampliar o sudo do `deploy` (units de sistema exigiriam root a cada deploy). Alternativa: cron, descartada por não recuperar execução perdida. Alternativa: unit de sistema, descartada pelo sudo.
- **Credenciais lidas dentro do container**: `docker compose --project-name controle-rotina -f /srv/controle-rotina/compose.yaml exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc'`. Evita `.env` na VPS.
- **Atomicidade**: `set -Eeuo pipefail`, saída para `AAAA-MM-DD.dump.tmp`, `pg_restore --list` para validar o arquivo e só então `mv` para o nome final; o `.tmp` leva o PID (`AAAA-MM-DD.dump.<pid>.tmp`) e o `trap` remove só o próprio. `flock -n` em `.backup.lock` no diretório de backup: segunda execução simultânea sai com `exit 1` e mensagem (não 0, para o timer/systemd não mascarar sobreposição).
- **Retenção local**: após o `mv` com sucesso, `ls -1 *.dump | sort -r | tail -n +16 | xargs -r rm --` (ordena pelo nome AAAA-MM-DD, não por mtime, que muda em cópia/restore). Só roda depois de dump válido, então falha não consome histórico.
- **Off-site no Drive via rclone**: remoto `gdrive` com `client_id`/`client_secret` próprios, `scope = drive.file`, pasta `controle-rotina-backups`. App OAuth publicado em "In production" (em "Testing" o refresh token morre em 7 dias). `rclone copyto` do dump, depois `rclone delete --min-age 15d --drive-use-trash=false` na pasta (o Drive guarda os dumps dos últimos 15 dias; após pausa nos backups pode haver menos de 15). Conta de serviço descartada: Gmail pessoal não tem cota para ela. `rclone.conf` fica em `/srv/backups/.rclone.conf`, modo 600, fora do repo; token autorizado uma vez com `rclone authorize drive` no PC do usuário.
- **Verificação final**: `rclone lsf` confirma que `AAAA-MM-DD.dump` existe no Drive; senão `exit 1`, o serviço fica `failed` (consultável com `systemctl --user status` e `journalctl`). O dump local é preservado mesmo se o Drive falhar.
- **Entrega**: `deploy.yml` copia os scripts e units de `infra/backup/` (exceto `test.sh`) para `/srv/controle-rotina/backup/` e reinstala/recarrega as units de usuário (idempotente). Não instala nem toca no `rclone.conf`. Extrai para nome temporário e `mv -f` (atômico). O passo usa `continue-on-error: true` e emite `::warning::` se falhar: a entrega do backup não pode deixar o deploy vermelho depois de o app já estar no ar.
- **Restore**: `restore.sh <arquivo.dump>` sobe `postgres:16-alpine` descartável (`docker run --rm`, porta/volume próprios), roda `pg_restore --clean --if-exists --no-owner`, confere contagem de linhas de tabelas centrais (`usuario`, `tarefa`) e remove o container com `docker rm -fv` (a imagem declara VOLUME; sem `-v` sobra volume anônimo com dados pessoais). Readiness via `pg_isready -h 127.0.0.1`: o servidor temporário do init só escuta em socket, o final é o único com TCP. Nunca recebe credenciais da produção.

## Risks / Trade-offs

- [Token OAuth expira ou é revogado] → o serviço falha na verificação final; dump local continua; documentar reautorização.
- [Dump com dados pessoais em Drive pessoal] → pasta privada com escopo `drive.file`; criptografia fica como evolução.
- [Backup na mesma VPS não protege contra perda dela] → cópia off-site é parte do desenho.
- [Perda de até 24 h entre dumps] → aceito para o tamanho atual; PITR fora de escopo.
- [Linger/systemd de usuário indisponível na VPS] → validar na primeira instalação; fallback documentado: cron do usuário `deploy`.
- [Nomes de tabela do restore podem divergir] → conferir contra o schema Flyway ao implementar.

## Migration Plan

1. Criar o app OAuth e autorizar o `rclone` (manual, uma vez); gravar `.rclone.conf` na VPS.
2. Merge + deploy copia `infra/backup/`; habilitar o timer.
3. Rodar o serviço manualmente uma vez, validar o dump local e no Drive.
4. Executar `restore.sh` com esse dump.
Rollback: `systemctl --user disable --now` do timer; nada de produção é alterado.
