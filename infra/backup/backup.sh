#!/usr/bin/env bash
# Backup diário do Postgres: dump atômico, retenção local e cópia off-site no Google Drive.
# Segredos: nenhum aqui. As credenciais do banco são lidas dentro do container;
# o token do Drive fica em $RCLONE_CONFIG (fora do repo, modo 600).
set -Eeuo pipefail
umask 077 # dump e .tmp só legíveis pelo dono

BACKUP_DIR=${BACKUP_DIR:-/srv/backups/controle-rotina}
COMPOSE_FILE=${COMPOSE_FILE:-/srv/controle-rotina/compose.yaml}
export RCLONE_CONFIG=${RCLONE_CONFIG:-/srv/backups/.rclone.conf}
DRIVE_DESTINO=${DRIVE_DESTINO:-gdrive:controle-rotina-backups}
RETENCAO=${RETENCAO:-15}
DATA=${BACKUP_DATA:-$(TZ=America/Sao_Paulo date +%F)}

dump="$BACKUP_DIR/$DATA.dump"
tmp="$dump.$$.tmp" # único por execução: o trap só remove o próprio

pg() { docker compose --project-name controle-rotina -f "$COMPOSE_FILE" exec -T postgres "$@"; }

mkdir -p "$BACKUP_DIR"
# exit 1 (não 0): o timer não deve mascarar sobreposição de execuções.
exec 9>"$BACKUP_DIR/.backup.lock"
flock -n 9 || { echo "ERRO: já há um backup em andamento ($BACKUP_DIR/.backup.lock)." >&2; exit 1; }
trap 'rm -f -- "$tmp"' EXIT

echo ">>> Gerando dump $DATA..."
pg sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$tmp"

# Valida o arquivo antes de promovê-lo a "último bom".
test -s "$tmp"
pg pg_restore --list < "$tmp" > /dev/null
mv -f -- "$tmp" "$dump"
echo ">>> Dump local ok: $dump"

# Retenção local: só roda após dump válido, então falha não consome histórico.
# Ordena pelo nome (AAAA-MM-DD), não por mtime. shortcut: nomes sem espaços, ls é seguro aqui.
(cd "$BACKUP_DIR" && ls -1 -- *.dump | sort -r | tail -n +"$((RETENCAO + 1))" | xargs -r rm --)

echo ">>> Copiando para o Drive..."
rclone copyto "$dump" "$DRIVE_DESTINO/$DATA.dump"
rclone delete --min-age "${RETENCAO}d" --drive-use-trash=false "$DRIVE_DESTINO"

if ! rclone lsf "$DRIVE_DESTINO" | grep -Fxq "$DATA.dump"; then
  echo "ERRO: $DATA.dump não encontrado no Drive ($DRIVE_DESTINO)." >&2
  exit 1
fi
echo ">>> Backup concluído."
