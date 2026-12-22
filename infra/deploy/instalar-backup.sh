#!/usr/bin/env bash
# Entrega à VPS os scripts e units do backup diário (infra/backup), uso do instalar-backup.yml. Idempotente.
# Não toca em /srv/backups/.rclone.conf (token do Drive, criado à mão) nem ativa o timer: ver docs/deploy/backup-restore.md.
# Ambiente: DEPLOY_HOST, DEPLOY_PORT, DEPLOY_USER (=deploy); SSH_BIN, TENTATIVAS, ESPERA; ORIGEM (padrão: infra/backup).
# Repete só quando o ssh sai com 255 (sem conexão); qualquer outra falha é da VPS e aparece como veio.
set -Eeuo pipefail
set +x

SSH_BIN=${SSH_BIN:-ssh}
TENTATIVAS=${TENTATIVAS:-5}
ESPERA=${ESPERA:-20}
ORIGEM=${ORIGEM:-$(cd "$(dirname "${BASH_SOURCE[0]}")/../backup" && pwd)}
erro() { echo "$1" >&2; exit 1; }

for v in DEPLOY_HOST DEPLOY_PORT DEPLOY_USER; do [ -n "${!v:-}" ] || erro "$v é obrigatória"; done
[ "$DEPLOY_USER" = deploy ] || erro "DEPLOY_USER deve ser deploy"
[[ $DEPLOY_PORT =~ ^[0-9]+$ ]] || erro "DEPLOY_PORT inválida"
ARQS=(backup.sh restore.sh controle-rotina-backup.service controle-rotina-backup.timer)
for f in "${ARQS[@]}"; do [ -f "$ORIGEM/$f" ] || erro "$ORIGEM/$f ausente"; done

pacote=$(mktemp); trap 'rm -f "$pacote"' EXIT
tar -C "$ORIGEM" -cf "$pacote" "${ARQS[@]}"

REMOTO='
set -eu
install -d -m 0750 /srv/controle-rotina/backup
d=/srv/controle-rotina/backup
tar -xf - -C "$d" --transform "s|\$|.new|"
chmod 0750 "$d/backup.sh.new" "$d/restore.sh.new"
for f in backup.sh restore.sh controle-rotina-backup.service controle-rotina-backup.timer; do
  mv -f "$d/$f.new" "$d/$f"
done
install -d -m 0755 "$HOME/.config/systemd/user"
install -m 0644 /srv/controle-rotina/backup/controle-rotina-backup.service \
  /srv/controle-rotina/backup/controle-rotina-backup.timer "$HOME/.config/systemd/user/"
export XDG_RUNTIME_DIR="/run/user/$(id -u)"
systemctl --user daemon-reload \
  || echo "AVISO: systemd de usuário indisponível; rode loginctl enable-linger deploy (ver docs/deploy/backup-restore.md)" >&2
'

for ((t = 1; t <= TENTATIVAS; t++)); do
  rc=0
  "$SSH_BIN" -o BatchMode=yes -o ConnectTimeout=20 -o ConnectionAttempts=5 -o ServerAliveInterval=15 -o ServerAliveCountMax=4 \
    -o IdentitiesOnly=yes -o StrictHostKeyChecking=yes -p "$DEPLOY_PORT" "$DEPLOY_USER@$DEPLOY_HOST" "$REMOTO" < "$pacote" || rc=$?
  if [ "$rc" = 0 ]; then echo "backup diário instalado."; exit 0; fi
  [ "$rc" = 255 ] || erro "falha na VPS (ssh exit $rc); não repito."
  [ "$t" -lt "$TENTATIVAS" ] || erro "sem conexão com a VPS depois de $TENTATIVAS tentativas (ssh exit 255)"
  echo "SSH sem conexão (exit 255, tentativa $t/$TENTATIVAS); aguardando ${ESPERA}s." >&2
  sleep "$ESPERA"
done
