#!/usr/bin/env bash
# Envia o runtime.env para a VPS (uso do sincronizar-env.yml): escrita atômica, 0600, verificada pela sentinela "# fim".
# Uso: enviar-env.sh <runtime.env local>   Ambiente: DEPLOY_HOST, DEPLOY_PORT, DEPLOY_USER (=deploy); SSH_BIN, TENTATIVAS, ESPERA.
# Repete só quando o ssh sai com 255 (sem conexão); qualquer outra falha é da VPS e aparece como veio.
set -Eeuo pipefail
set +x # nunca ecoar valores

SSH_BIN=${SSH_BIN:-ssh}
TENTATIVAS=${TENTATIVAS:-5}
ESPERA=${ESPERA:-20}
erro() { echo "$1" >&2; exit 1; }

[ "$#" -eq 1 ] && [ -f "$1" ] || { echo "uso: enviar-env.sh <runtime.env local>" >&2; exit 2; }
for v in DEPLOY_HOST DEPLOY_PORT DEPLOY_USER; do [ -n "${!v:-}" ] || erro "$v é obrigatória"; done
[ "$DEPLOY_USER" = deploy ] || erro "DEPLOY_USER deve ser deploy"
[[ $DEPLOY_PORT =~ ^[0-9]+$ ]] || erro "DEPLOY_PORT inválida"
[ "$(tail -n 1 "$1")" = "# fim" ] || erro "$1 não termina com a linha sentinela '# fim'"

REMOTO='
set -eu
umask 077
cd /srv/controle-rotina
tmp=$(mktemp runtime.env.new.XXXXXX)
trap "rm -f $tmp" EXIT
cat > "$tmp"
chmod 0600 "$tmp"
[ "$(tail -n 1 "$tmp")" = "# fim" ] || { echo "runtime.env recebido incompleto (sem # fim); o anterior foi mantido." >&2; exit 1; }
mv -f "$tmp" runtime.env
'

for ((t = 1; t <= TENTATIVAS; t++)); do
  rc=0
  "$SSH_BIN" -o BatchMode=yes -o ConnectTimeout=20 -o ConnectionAttempts=5 -o ServerAliveInterval=15 -o ServerAliveCountMax=4 \
    -o IdentitiesOnly=yes -o StrictHostKeyChecking=yes -p "$DEPLOY_PORT" "$DEPLOY_USER@$DEPLOY_HOST" "$REMOTO" < "$1" || rc=$?
  if [ "$rc" = 0 ]; then echo "runtime.env sincronizado."; exit 0; fi
  [ "$rc" = 255 ] || erro "falha na VPS (ssh exit $rc); não repito. O runtime.env anterior foi mantido."
  [ "$t" -lt "$TENTATIVAS" ] || erro "sem conexão com a VPS depois de $TENTATIVAS tentativas (ssh exit 255)"
  echo "SSH sem conexão (exit 255, tentativa $t/$TENTATIVAS); aguardando ${ESPERA}s." >&2
  sleep "$ESPERA"
done
