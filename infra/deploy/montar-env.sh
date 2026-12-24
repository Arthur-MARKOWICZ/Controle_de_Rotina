#!/usr/bin/env bash
# Valida as variáveis de produção (ambiente) e gera o conteúdo do runtime.env.
# Uso: montar-env.sh validar
#      montar-env.sh gerar [destino]   (sem destino: stdout; com destino: temporário 0600 + mv)
# Usado pelo deploy.yml (validar) e pelo sincronizar-env.yml (gerar). APP_VERSION fica de fora: o rollback define a sua.
set -Eeuo pipefail
set +x # nunca ecoar valores

VARS=(PUBLIC_APP_URL POSTGRES_DB POSTGRES_USER POSTGRES_PASSWORD APP_SECURITY_JWT_SECRET
  APP_GITHUB_APP_ID APP_GITHUB_APP_SLUG APP_GITHUB_PRIVATE_KEY APP_GITHUB_WEBHOOK_SECRET
  APP_GOOGLE_CLIENT_ID APP_GOOGLE_CLIENT_SECRET APP_GOOGLE_REDIRECT_URI APP_GOOGLE_TOKEN_ENCRYPTION_KEY
  APP_SLACK_CLIENT_ID APP_SLACK_CLIENT_SECRET APP_SLACK_REDIRECT_URI APP_SLACK_TOKEN_ENCRYPTION_KEY
  APP_NOTION_TOKEN_ENCRYPTION_KEY
  RESEND_API_KEY MAIL_FROM)

erro() { echo "$1" >&2; exit 1; }

validar() {
  local v
  [ -n "${PUBLIC_APP_URL:-}" ] || erro "PUBLIC_APP_URL é obrigatória"
  [ -n "${POSTGRES_DB:-}" ] || erro "POSTGRES_DB é obrigatória"
  [ -n "${POSTGRES_USER:-}" ] || erro "POSTGRES_USER é obrigatória"
  [ -n "${POSTGRES_PASSWORD:-}" ] || erro "POSTGRES_PASSWORD é obrigatória"
  v=${APP_SECURITY_JWT_SECRET:-}; [ "${#v}" -ge 32 ] || erro "APP_SECURITY_JWT_SECRET deve ter ao menos 32 caracteres"
  case "$PUBLIC_APP_URL" in
    https://*) ;;
    *) erro "PUBLIC_APP_URL deve iniciar com https://" ;;
  esac
  printf '%s' "${PUBLIC_APP_URL#https://}" \
    | grep -Eq '^[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$' \
    || erro "PUBLIC_APP_URL deve conter um domínio completo válido"
  case "$POSTGRES_DB" in *[!A-Za-z0-9_]*) erro "POSTGRES_DB aceita apenas letras, números e underscore" ;; esac
  case "$POSTGRES_USER" in *[!A-Za-z0-9_]*) erro "POSTGRES_USER aceita apenas letras, números e underscore" ;; esac
  for v in "${VARS[@]}"; do
    case "${!v:-}" in *$'\n'*) erro "Variáveis de produção não podem conter quebra de linha" ;; esac
  done
}

conteudo() {
  local v
  for v in "${VARS[@]}"; do printf 'export %s=%q\n' "$v" "${!v:-}"; done
  printf 'export APP_BASE_URL=%q\n' "$PUBLIC_APP_URL"
  echo '# fim' # sentinela: quem lê/grava confere que o arquivo não foi truncado
}

case "${1:-}" in
  validar) [ "$#" -eq 1 ] || { echo "uso: montar-env.sh validar | gerar [destino]" >&2; exit 2; }; validar ;;
  gerar)
    [ "$#" -le 2 ] || { echo "uso: montar-env.sh validar | gerar [destino]" >&2; exit 2; }
    validar
    if [ -z "${2:-}" ]; then conteudo; else
      destino=$2; tmp="$destino.new.$$"
      trap 'rm -f "$tmp"' EXIT
      (umask 077; conteudo > "$tmp"); mv -f -- "$tmp" "$destino"
    fi ;;
  *) echo "uso: montar-env.sh validar | gerar [destino]" >&2; exit 2 ;;
esac
