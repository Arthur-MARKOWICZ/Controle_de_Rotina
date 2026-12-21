#!/usr/bin/env bash
# Hook do puxador de deploy (contrato: design.md da change deploy-por-pull-ghcr).
# Uso: deploy-hook.sh pre-up <sha12>   — depois do pull e antes do `compose up` do app.
# Sobe o postgres e ajusta a senha do role (sem expor a senha). Saída != 0 aborta o deploy.
# Ambiente: BASE_DIR, PROJETO, DOCKER e as variáveis do runtime.env (POSTGRES_*).
set -Eeuo pipefail
set +x # nunca ecoar valores

BASE_DIR=${BASE_DIR:-/srv/controle-rotina}
PROJETO=${PROJETO:-controle-rotina}
DOCKER=${DOCKER:-docker}

if [ "$#" -ne 2 ] || [ "$1" != pre-up ] || ! [[ $2 =~ ^[0-9a-f]{12}$ ]]; then
  echo "uso: deploy-hook.sh pre-up <sha de 12 caracteres hexadecimais>" >&2
  exit 2
fi
APP_VERSION=$2
erro() { echo "$1" >&2; exit 1; }

for v in POSTGRES_DB POSTGRES_USER POSTGRES_PASSWORD; do
  [ -n "${!v:-}" ] || erro "$v é obrigatória no ambiente do hook"
done
case "$POSTGRES_DB" in *[!A-Za-z0-9_]*) erro "POSTGRES_DB aceita apenas letras, números e underscore" ;; esac
case "$POSTGRES_USER" in *[!A-Za-z0-9_]*) erro "POSTGRES_USER aceita apenas letras, números e underscore" ;; esac
[ -f "$BASE_DIR/compose.yaml" ] || erro "$BASE_DIR/compose.yaml não encontrado"
for s in backend frontend; do
  "$DOCKER" image inspect "controle-rotina-$s:$APP_VERSION" >/dev/null 2>&1 || erro "imagem controle-rotina-$s:$APP_VERSION ausente"
done

export APP_VERSION COMPOSE_DISABLE_ENV_FILE=1 POSTGRES_BIND_ADDRESS=127.0.0.1 BACKEND_BIND_ADDRESS=127.0.0.1 \
  FRONTEND_BIND_ADDRESS=127.0.0.1 SPRING_PROFILES_ACTIVE=prod
compose() { "$DOCKER" compose --project-name "$PROJETO" -f "$BASE_DIR/compose.yaml" "$@"; }

"$DOCKER" image inspect postgres:16-alpine >/dev/null 2>&1 || "$DOCKER" pull postgres:16-alpine
compose config --quiet
compose up --detach --no-build --pull never --wait --wait-timeout 120 postgres
# A senha só trafega pelo ambiente do container (\getenv), nunca em argumento ou na saída.
printf '%s\n' \
  '\getenv role POSTGRES_USER' \
  '\getenv password POSTGRES_PASSWORD' \
  "SELECT format('ALTER ROLE %I WITH PASSWORD %L', :'role', :'password') \gexec" \
  | compose exec --no-TTY postgres psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --no-password --set ON_ERROR_STOP=1
