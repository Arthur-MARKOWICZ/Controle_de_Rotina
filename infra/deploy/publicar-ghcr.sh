#!/usr/bin/env bash
# Publica no GHCR as imagens backend/frontend e o pacote de deploy do commit (GITHUB_SHA).
# Ambiente: GITHUB_SHA (40 hex), GITHUB_REPOSITORY_OWNER, GITHUB_ACTOR, GHCR_TOKEN; opcional GIT_TOKEN (ls-remote em repo privado).
# As imagens locais controle-rotina-{backend,frontend}:<sha12> já devem existir (construídas pelo deploy.yml).
# Falha com exit != 0 e `::error::` explícito: o passo é fatal, pois o puxador da VPS só implanta o que foi publicado aqui.
# login/push/ls-remote repetem 3 vezes com pausa (PAUSA, padrão 5s). Consulta ao ls-remote que falha => exit 1 (:main não move);
# "não é o topo da main" => só :<sha12>, aviso e exit 0.
set -Eeuo pipefail
set +x # nunca ecoar valores

DOCKER=${DOCKER:-docker}
GIT=${GIT:-git}
AQUI=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
RAIZ=${RAIZ:-$(cd "$AQUI/../.." && pwd)}

stage=""
main_movendo=0 # vira 1 quando o :main começa a ser movido
fase=entrada # vira "publicacao" depois das validações iniciais
PAUSA=${PAUSA:-5}
sai() {
  local rc=$?
  [ -z "$stage" ] || rm -rf "$stage"
  "$DOCKER" logout ghcr.io >/dev/null 2>&1 || true
  if [ "$rc" != 0 ]; then
    if [ "$fase" = publicacao ]; then
      echo "::error::publicação no GHCR falhou: o puxador NÃO receberá esta versão e a produção não será atualizada$([ "$main_movendo" = 1 ] || echo '; :main não mudou')"
    else echo "::error::publicação no GHCR não iniciada (entrada inválida ou ausente: SHA, dono, ator ou token); o puxador NÃO receberá esta versão"; fi
  fi
}
trap sai EXIT
erro() { echo "$1" >&2; exit 1; }
# tenta <comando...>: até 3 tentativas com pausa.
tenta() {
  local n
  for n in 1 2 3; do
    "$@" && return 0
    [ "$n" = 3 ] || { echo "falhou ($*), tentativa $n/3; aguardando ${PAUSA}s" >&2; sleep "$PAUSA"; }
  done
  return 1
}

sha=${GITHUB_SHA:-}
[[ $sha =~ ^[0-9a-f]{40}$ ]] || erro "GITHUB_SHA deve ter 40 caracteres hexadecimais"
sha12=${sha:0:12}
owner=${GITHUB_REPOSITORY_OWNER:-}; owner=${owner,,}
[[ $owner =~ ^[a-z0-9-]+$ ]] || erro "GITHUB_REPOSITORY_OWNER ausente ou inválido"
[ -n "${GITHUB_ACTOR:-}" ] || erro "GITHUB_ACTOR é obrigatória"
[ -n "${GHCR_TOKEN:-}" ] || erro "GHCR_TOKEN é obrigatória"
REG=ghcr.io/$owner
PKG=$REG/controle-rotina-deploy

if [ -n "${GIT_TOKEN:-}" ]; then
  basic=$(printf 'x-access-token:%s' "$GIT_TOKEN" | base64 -w0)
  echo "::add-mask::$basic"
  export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=http.https://github.com/.extraheader "GIT_CONFIG_VALUE_0=AUTHORIZATION: basic $basic"
fi

# 0 = existe; 1 = não existe; 2 = qualquer outro erro (rede, permissão): nunca presumir ausência.
# Erros (denied|unauthorized|forbidden|timeout|connection) vencem a classificação de "não encontrado".
# ATENÇÃO: o texto exato do "não encontrado" do GHCR deve ser confirmado no primeiro run real; mensagem nova cai em erro (aborta, seguro).
existe() {
  local out rc=0
  out=$("$DOCKER" buildx imagetools inspect "$1" 2>&1) || rc=$?
  [ "$rc" != 0 ] || return 0
  if ! grep -qiE 'denied|unauthorized|forbidden|timeout|connection' <<<"$out" \
    && grep -qiE 'manifest[ _]unknown|name[ _]unknown|: not found|no such manifest' <<<"$out"; then return 1; fi
  echo "$out" >&2
  return 2
}

fase=publicacao
login() { printf '%s' "$GHCR_TOKEN" | "$DOCKER" login ghcr.io -u "$GITHUB_ACTOR" --password-stdin >/dev/null; }
tenta login || erro "docker login no ghcr.io falhou depois de 3 tentativas"

st=0; existe "$PKG:$sha12" || st=$?
case $st in
  0) echo "Pacote $sha12 já publicado: nada é reconstruído nem sobrescrito." ;;
  1)
    stage=$(mktemp -d)
    : > "$stage/IMAGENS.lock"
    for s in backend frontend; do
      ref=$REG/controle-rotina-$s
      ist=0; existe "$ref:$sha12" || ist=$?
      case $ist in
        0) tenta "$DOCKER" pull --quiet "$ref:$sha12" >/dev/null || erro "não foi possível baixar $ref:$sha12 (já publicada)" ;; # rerun: não re-empurra
        1) "$DOCKER" tag "controle-rotina-$s:$sha12" "$ref:$sha12"
           tenta "$DOCKER" push "$ref:$sha12" || erro "docker push de $ref:$sha12 falhou depois de 3 tentativas" ;;
        *) erro "não foi possível verificar $ref:$sha12; nada foi publicado nem movido" ;;
      esac
      d=$("$DOCKER" image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$ref:$sha12" | grep -F "$ref@sha256:" | head -1 || true)
      [[ $d =~ ^[^@]+@sha256:[0-9a-f]{64}$ ]] || erro "digest de $ref:$sha12 ausente depois do push"
      echo "$s=$d" >> "$stage/IMAGENS.lock"
    done
    cp "$RAIZ/compose.yaml" "$AQUI/registrar-versao.sh" "$AQUI/rollback.sh" "$AQUI/deploy-hook.sh" "$stage/"
    printf '%s\n' "$sha12" > "$stage/VERSION"
    printf '%s\n' "$sha" > "$stage/VERSION_FULL"
    "$DOCKER" build --file "$AQUI/pacote/Dockerfile" --tag "$PKG:$sha12" "$stage"
    tenta "$DOCKER" push "$PKG:$sha12" || erro "docker push de $PKG:$sha12 falhou depois de 3 tentativas" ;;
  *) erro "não foi possível verificar $PKG:$sha12; nada foi publicado nem movido" ;;
esac

# :main só avança se este commit ainda é o topo da main (rerun de commit antigo não pode andar para trás).
consulta_topo() { tip=$("$GIT" ls-remote origin refs/heads/main 2>/dev/null | cut -f1 | head -1) && [[ $tip =~ ^[0-9a-f]{40}$ ]]; }
tenta consulta_topo || erro "consulta ao git ls-remote falhou depois de 3 tentativas; :main não foi movido (só :$sha12 publicado)"
if [ "$tip" = "$sha" ]; then
  # Pacote por último: é a tag que o puxador observa.
  main_movendo=1
  for s in backend frontend deploy; do
    "$DOCKER" buildx imagetools create --tag "$REG/controle-rotina-$s:main" "$REG/controle-rotina-$s:$sha12"
  done
else
  echo "::warning::$sha12 não é o topo atual de origin/main ($tip); publicado só :$sha12, :main não foi movido"
fi
