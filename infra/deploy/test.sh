#!/usr/bin/env bash
# Testes de registrar-versao.sh, rollback.sh, deploy-hook.sh, montar-env.sh, publicar-ghcr.sh, enviar-env.sh e instalar-backup.sh com docker/git/curl/ssh simulados por stubs.
# Uso: infra/deploy/test.sh   (sai com 1 se algum cenário falhar)
set -Eeuo pipefail

AQUI=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
RAIZ=$(mktemp -d)
trap 'rm -rf "$RAIZ"' EXIT
mkdir -p "$RAIZ/bin"

# docker simulado: registra argumentos + variáveis relevantes; comportamento por STUB_*.
cat > "$RAIZ/bin/docker" <<'STUB'
#!/usr/bin/env bash
echo "docker $* APP_VERSION=${APP_VERSION:-} SEG=${APP_SECURITY_JWT_SECRET:-}" >> "$STUB_LOG"
case "$1 $2" in
  "image inspect") case " ${STUB_MISSING:-} " in *" ${*: -1} "*) exit 1 ;; esac ;;
  "image ls") { grep -F "${*: -1}|" "$STUB_IMAGES" 2>/dev/null || true; } | cut -d'|' -f2- ;; # só as imagens do repositório pedido
  "image rm") [ -z "${STUB_RM_FAIL:-}" ] || exit 1 ;;
  "compose --project-name") case " $* " in
      *" exec "*) cat > "${STUB_STDIN:-/dev/null}"; [ -z "${STUB_EXEC_FAIL:-}" ] || exit 1 ;;
      *" ps "*) # container parado (STUB_EXITED) só aparece com -a
        if [ -n "${STUB_RUNNING:-}" ] && { [ -z "${STUB_EXITED:-}" ] || [[ " $* " == *" -aq "* ]]; }; then echo cid123; echo cid456; fi ;;
      *) echo "STUB-DOCKER-COMPOSE"; [ -z "${STUB_UP_FAIL:-}" ] || exit 1 ;;
    esac ;;
  "inspect --format") [ -z "${STUB_RUNNING:-}" ] || echo "controle-rotina-backend:$STUB_RUNNING" ;;
esac
exit 0
STUB
cat > "$RAIZ/bin/curl" <<'STUB'
#!/usr/bin/env bash
echo "curl $*" >> "$STUB_LOG"
[ -z "${STUB_CURL_FAIL:-}" ]
STUB
chmod +x "$RAIZ/bin/"*
export DOCKER="$RAIZ/bin/docker" CURL="$RAIZ/bin/curl" HEALTH_TENTATIVAS=2 HEALTH_INTERVALO=0

PASSOU=0; FALHOU=0
ok()  { PASSOU=$((PASSOU + 1)); echo "  ok   $1"; }
bad() { FALHOU=$((FALHOU + 1)); echo "  FAIL $1"; }
# verifica <nome> <expressão shell>: passa se a expressão (avaliada com eval) retornar 0.
verifica() { local n=$1; if eval "$2"; then ok "$n"; else bad "$n"; [ -z "${DEBUG_T:-}" ] || { echo "--- rc=$RC"; cat "$C/out"; cat "$STUB_LOG"; }; fi; }

novo_cenario() {
  C=$(mktemp -d -p "$RAIZ"); export BASE_DIR="$C/srv" STUB_STDIN="$C/stdin" STUB_LOG="$C/log" STUB_IMAGES="$C/imgs"
  mkdir -p "$BASE_DIR"; : > "$STUB_LOG"; : > "$STUB_IMAGES"
  unset STUB_EXITED STUB_RUNNING STUB_MISSING STUB_RM_FAIL STUB_UP_FAIL STUB_CURL_FAIL STUB_EXEC_FAIL
}
roda() { RC=0; "$@" > "$C/out" 2>&1 || RC=$?; }
reg() { [ -z "${1:-}" ] || printf '%s\n' "$1" > "$BASE_DIR/.current"; [ -z "${2:-}" ] || printf '%s\n' "$2" > "$BASE_DIR/.previous"; }
lê() { cat "$BASE_DIR/$1" 2>/dev/null || echo "-"; }
saida() { grep -q -- "$1" "$C/out"; }
logou() { grep -q -- "$1" "$STUB_LOG"; }
sem_docker() { ! grep -q '^docker' "$STUB_LOG"; }
env_runtime() { printf 'export APP_SECURITY_JWT_SECRET=segredo-xyz\n' > "$BASE_DIR/runtime.env"; chmod 600 "$BASE_DIR/runtime.env"; echo "name: x" > "$BASE_DIR/compose.yaml"; }
# imagens(<tags novas->antigas>): linhas "data|tag" (a data decresce)
imagens() { local d=28 r; for t in "$@"; do for r in ${REPOS:-controle-rotina-backend controle-rotina-frontend}; do echo "$r|2026-12-$d 10:00:00 -0300 -03|$t" >> "$STUB_IMAGES"; done; d=$((d - 1)); done; }
A=aaaaaaaaaaaa; B=bbbbbbbbbbbb; Cc=cccccccccccc

echo "== registrar-versao.sh =="
novo_cenario; reg $A; roda "$AQUI/registrar-versao.sh" $B
verifica "feliz: .previous=aaa .current=bbb, sem .tmp" 'test "$(lê .previous)" = $A -a "$(lê .current)" = $B -a "$RC" = 0 -a -z "$(ls "$BASE_DIR" | grep tmp || true)"'

novo_cenario; roda "$AQUI/registrar-versao.sh" $B
verifica "anomalia: primeiro deploy -> .current=bbb e sem .previous" 'test "$RC" = 0 -a "$(lê .current)" = $B -a ! -e "$BASE_DIR/.previous"'

novo_cenario; reg $B $A; roda "$AQUI/registrar-versao.sh" $B
verifica "anomalia: mesmo commit reimplantado mantém .previous" 'test "$(lê .previous)" = $A -a "$(lê .current)" = $B'

novo_cenario; reg $A; imagens 050505050505 040404040404 030303030303 020202020202 010101010101; imagens latest
roda "$AQUI/registrar-versao.sh" $B
verifica "retenção: sai a mais antiga nos dois serviços" 'logou '\''image rm controle-rotina-backend:010101010101'\'' -a "$(grep -c '\''image rm .*010101010101'\'' "$STUB_LOG")" = 2'
verifica "retenção: não remove as 3 mais novas nem latest" 'test "$(grep -c '\''image rm'\'' "$STUB_LOG")" = 4'
verifica "retenção: 5 tags -> remove t2 e t1 (as duas mais velhas)" 'logou '\''image rm controle-rotina-frontend:020202020202'\'''

novo_cenario; reg $A; REPOS=controle-rotina-backend imagens 050505050505 040404040404 030303030303 020202020202 010101010101; roda "$AQUI/registrar-versao.sh" $B
verifica "retenção: respeita o repositório (só o backend tem imagens -> frontend intocado)" 'logou "image rm controle-rotina-backend:010101010101" && ! logou "image rm controle-rotina-frontend"'

novo_cenario; reg 050505050505 010101010101; imagens 050505050505 040404040404 030303030303 020202020202 010101010101
roda "$AQUI/registrar-versao.sh" 050505050505
verifica "retenção: versão anterior antiga (t1) é preservada" 'test "$(grep -c '\''image rm'\'' "$STUB_LOG")" = 2 && ! logou '\''image rm .*010101010101'\'''

novo_cenario; reg $A; imagens 040404040404 030303030303 020202020202 010101010101; STUB_RM_FAIL=1 roda "$AQUI/registrar-versao.sh" $B
verifica "anomalia: falha ao remover imagem só avisa, registro feito" 'test "$RC" = 0 -a "$(lê .current)" = $B && saida AVISO'

for ruim in "" abc ABCDEF123456 "zzzzzzzzzzzz" "aaaaaaaaaaaaa"; do
  novo_cenario; reg $A; roda "$AQUI/registrar-versao.sh" "$ruim"
  verifica "erro: sha inválido '$ruim' -> exit 2, 'uso', nada alterado" 'test "$RC" = 2 -a "$(lê .current)" = $A && saida uso && sem_docker'
done
novo_cenario; roda "$AQUI/registrar-versao.sh"
verifica "erro: sem argumento -> exit 2 e mensagem de uso" 'test "$RC" = 2 && saida "uso:"'

echo "== rollback.sh =="
novo_cenario; reg $B $A; env_runtime; roda "$AQUI/rollback.sh"
verifica "feliz: exit 0, .current=aaa .previous=bbb" 'test "$RC" = 0 -a "$(lê .current)" = $A -a "$(lê .previous)" = $B'
verifica "feliz: compose up com APP_VERSION=aaa em backend e frontend" 'logou "up .* backend frontend APP_VERSION=$A"'
verifica "feliz: health checks do backend e frontend" 'logou '\''curl .*8082/actuator/health/readiness'\'' && logou '\''curl .*9080/'\'''
verifica "feliz: aviso Flyway sai antes de qualquer chamada docker" 'test "$(grep -n Flyway "$C/out" | head -1 | cut -d: -f1)" -lt "$(grep -n STUB-DOCKER-COMPOSE "$C/out" | head -1 | cut -d: -f1)"'
verifica "segurança: segredo do runtime.env chega ao compose mas não vaza na saída" 'logou '\''SEG=segredo-xyz'\'' && ! saida segredo-xyz'

novo_cenario; reg $B $A; env_runtime; roda "$AQUI/rollback.sh" $Cc
verifica "versão informada: ccc em uso, .previous=bbb" 'test "$RC" = 0 -a "$(lê .current)" = $Cc -a "$(lê .previous)" = $B && logou "APP_VERSION=$Cc"'

novo_cenario; reg $B; env_runtime; roda "$AQUI/rollback.sh"
verifica "erro: sem .previous -> exit 1, 'não há versão anterior', sem docker, arquivos iguais" 'test "$RC" = 1 -a "$(lê .current)" = $B && saida "não há versão anterior" && ! logou " up "'

novo_cenario; reg $B $A; env_runtime; STUB_MISSING="controle-rotina-frontend:$A" roda "$AQUI/rollback.sh"
verifica "erro: imagem ausente -> exit 1 nomeando a imagem, containers intocados" 'test "$RC" = 1 -a "$(lê .current)" = $B && saida "controle-rotina-frontend:$A" && ! logou " up "'

for ruim in abc AAAAAAAAAAAA "../../etc/passwd"; do
  novo_cenario; reg $B $A; env_runtime; roda "$AQUI/rollback.sh" "$ruim"
  verifica "erro: formato inválido '$ruim' -> exit 2, 'uso', sem docker" 'test "$RC" = 2 && saida uso && sem_docker'
done
novo_cenario; reg $B $A; roda "$AQUI/rollback.sh" $A $Cc
verifica "erro: argumentos demais -> exit 2" 'test "$RC" = 2 && sem_docker'

novo_cenario; reg $B $A; env_runtime; STUB_CURL_FAIL=1 roda "$AQUI/rollback.sh"
verifica "erro: health falha -> exit 1, mensagem e registro inalterado" 'test "$RC" = 1 -a "$(lê .current)" = $B -a "$(lê .previous)" = $A && saida "não respondeu"'

novo_cenario; reg $B $A; env_runtime; STUB_UP_FAIL=1 roda "$AQUI/rollback.sh"
verifica "erro: compose up falha -> exit 1 e registro inalterado" 'test "$RC" = 1 -a "$(lê .current)" = $B -a "$(lê .previous)" = $A && saida "compose up falhou"'

novo_cenario; reg $B $A; roda "$AQUI/rollback.sh"
verifica "erro: sem runtime.env -> exit 1, sem compose" 'test "$RC" = 1 && saida "runtime.env" && ! logou " up "'

novo_cenario; reg $B $A; env_runtime; roda "$AQUI/rollback.sh" $B
verifica "anomalia: versão já em uso -> exit 1 sem recriar" 'test "$RC" = 1 && saida "já é a em uso" && ! logou " up "'

novo_cenario; reg $B $A; env_runtime; "$AQUI/rollback.sh" >/dev/null 2>&1; "$AQUI/rollback.sh" >/dev/null 2>&1
verifica "anomalia: rollback duas vezes alterna (roll-forward)" 'test "$(lê .current)" = $B -a "$(lê .previous)" = $A'

novo_cenario; reg $A $Cc; env_runtime; STUB_RUNNING=$B roda "$AQUI/rollback.sh"
verifica "deploy falho (rodando bbb, .current aaa): sem argumento volta para .current e avisa" 'test "$RC" = 0 -a "$(lê .current)" = $A -a "$(lê .previous)" = $B && logou "APP_VERSION=$A" && saida AVISO'

novo_cenario; reg $A $Cc; env_runtime; STUB_RUNNING=$B roda "$AQUI/rollback.sh" $A
verifica "deploy falho: rollback explícito para .current funciona (não é 'já em uso')" 'test "$RC" = 0 -a "$(lê .current)" = $A -a "$(lê .previous)" = $B'

novo_cenario; reg $A $Cc; env_runtime; STUB_RUNNING=$B roda "$AQUI/rollback.sh" $B
verifica "deploy falho: alvo igual ao que está rodando -> exit 1 sem recriar" 'test "$RC" = 1 && saida "já é a em uso" && ! logou " up "'

novo_cenario; reg $B $A; env_runtime; STUB_RUNNING=$B roda "$AQUI/rollback.sh"
verifica "consistente (rodando = .current): usa .previous, sem aviso de divergência" 'test "$RC" = 0 -a "$(lê .current)" = $A && ! saida AVISO'

novo_cenario; reg $A $Cc; env_runtime; STUB_RUNNING=$B STUB_EXITED=1 roda "$AQUI/rollback.sh"
verifica "deploy falho com backend exited: sem argumento volta para .current e avisa" 'test "$RC" = 0 -a "$(lê .current)" = $A -a "$(lê .previous)" = $B && logou "APP_VERSION=$A" && saida AVISO'

echo "== deploy-hook.sh =="
SENHA='p@ss w"o\rd$HOME'"'"'!;&'
hook_env() { echo "name: x" > "$BASE_DIR/compose.yaml"; export POSTGRES_DB=controle_rotina POSTGRES_USER=controle POSTGRES_PASSWORD="$SENHA"; }
hook_limpa() { unset POSTGRES_DB POSTGRES_USER POSTGRES_PASSWORD; }
novo_cenario; hook_env; roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook feliz: exit 0, sobe só o postgres com APP_VERSION e usa exec" 'test "$RC" = 0 && logou "up .*postgres APP_VERSION=$A" && logou " exec "'
verifica "hook feliz: ALTER ROLE via \\gexec no stdin do psql" 'grep -q "ALTER ROLE %I WITH PASSWORD %L" "$STUB_STDIN" && grep -q "gexec" "$STUB_STDIN"'
verifica "hook segurança: senha não vai em argumento nem na saída nem no stdin" '! logou "p@ss" && ! saida "p@ss" && ! grep -q "p@ss" "$STUB_STDIN"'
verifica "hook feliz: não toca em backend/frontend" '! logou "backend frontend"'
novo_cenario; hook_env; roda "$AQUI/deploy-hook.sh" pre-up $A; roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook idempotente: segunda execução também exit 0" 'test "$RC" = 0'
novo_cenario; hook_env; unset POSTGRES_PASSWORD; roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook erro: sem POSTGRES_PASSWORD -> exit 1, nomeia a variável, sem docker" 'test "$RC" = 1 && saida POSTGRES_PASSWORD && sem_docker'
novo_cenario; hook_env; POSTGRES_USER='a-b' roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook erro: POSTGRES_USER inválido -> exit 1 sem docker" 'test "$RC" = 1 && saida POSTGRES_USER && sem_docker'
novo_cenario; hook_env; roda "$AQUI/deploy-hook.sh" pre-up ABC
verifica "hook erro: sha inválido -> exit 2 'uso' sem docker" 'test "$RC" = 2 && saida uso && sem_docker'
novo_cenario; hook_env; roda "$AQUI/deploy-hook.sh" pos-up $A
verifica "hook erro: subcomando desconhecido -> exit 2" 'test "$RC" = 2 && sem_docker'
novo_cenario; hook_env; STUB_MISSING="controle-rotina-backend:$A" roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook erro: imagem ausente -> exit 1 nomeando-a, sem compose up" 'test "$RC" = 1 && saida "controle-rotina-backend:$A" && ! logou " up "'
novo_cenario; hook_env; STUB_UP_FAIL=1 roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook falha: compose up do postgres falha -> não-zero e sem exec" 'test "$RC" != 0 && ! logou " exec "'
novo_cenario; hook_env; STUB_EXEC_FAIL=1 roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook falha: psql falha -> não-zero" 'test "$RC" != 0'
novo_cenario; hook_env; rm "$BASE_DIR/compose.yaml"; roda "$AQUI/deploy-hook.sh" pre-up $A
verifica "hook erro: sem compose.yaml -> exit 1 sem docker" 'test "$RC" = 1 && saida compose.yaml && sem_docker'
hook_limpa

echo "== montar-env.sh =="
JWT=0123456789abcdef0123456789abcdef
menv() { env -i PATH="$PATH" PUBLIC_APP_URL=https://app.exemplo.com POSTGRES_DB=controle_rotina POSTGRES_USER=controle \
  POSTGRES_PASSWORD="${PW:-senha}" APP_SECURITY_JWT_SECRET="${JWT_X:-$JWT}" MAIL_FROM="${MAIL_X:-}" "$@"; }
novo_cenario; roda menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/runtime.env"
verifica "env feliz: exit 0, 0600, com APP_BASE_URL e sem APP_VERSION" 'test "$RC" = 0 && test "$(stat -c %a "$BASE_DIR/runtime.env")" = 600 && grep -q "^export APP_BASE_URL=https://app.exemplo.com$" "$BASE_DIR/runtime.env" && ! grep -q APP_VERSION "$BASE_DIR/runtime.env"'
verifica "env atômico: nenhum .new sobra" 'test -z "$(ls "$BASE_DIR" | grep -F .new || true)"'
novo_cenario; PW="$SENHA" roda menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/runtime.env"
verifica "env: senha com caracteres especiais sobrevive ao source" 'test "$RC" = 0 && test "$(bash -c ". \"$BASE_DIR/runtime.env\"; printf %s \"\$POSTGRES_PASSWORD\"")" = "$SENHA"'
novo_cenario; echo velho > "$BASE_DIR/runtime.env"; MAIL_X=$'a\nb' roda menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/runtime.env"
verifica "env erro: quebra de linha -> exit 1 e arquivo anterior intacto" 'test "$RC" = 1 && saida "quebra de linha" && test "$(cat "$BASE_DIR/runtime.env")" = velho && test -z "$(ls "$BASE_DIR" | grep -F .new || true)"'
novo_cenario; roda env -i PATH="$PATH" PUBLIC_APP_URL=https://app.exemplo.com POSTGRES_DB=x POSTGRES_USER=y APP_SECURITY_JWT_SECRET=$JWT "$AQUI/montar-env.sh" gerar "$BASE_DIR/runtime.env"
verifica "env erro: POSTGRES_PASSWORD ausente -> exit 1 e nada gravado" 'test "$RC" = 1 && test ! -e "$BASE_DIR/runtime.env"'
novo_cenario; JWT_X=curto roda menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/runtime.env"
verifica "env erro: JWT com menos de 32 caracteres -> exit 1" 'test "$RC" = 1 && saida APP_SECURITY_JWT_SECRET'
novo_cenario; roda env -i PATH="$PATH" PUBLIC_APP_URL=http://app.exemplo.com POSTGRES_DB=x POSTGRES_USER=y POSTGRES_PASSWORD=z APP_SECURITY_JWT_SECRET=$JWT "$AQUI/montar-env.sh" validar
verifica "env erro: PUBLIC_APP_URL sem https -> exit 1" 'test "$RC" = 1 && saida https'
novo_cenario; roda env -i PATH="$PATH" PUBLIC_APP_URL=https://app.exemplo.com POSTGRES_DB=a-b POSTGRES_USER=y POSTGRES_PASSWORD=z APP_SECURITY_JWT_SECRET=$JWT "$AQUI/montar-env.sh" validar
verifica "env erro: POSTGRES_DB com hífen -> exit 1" 'test "$RC" = 1 && saida POSTGRES_DB'
novo_cenario; roda menv "$AQUI/montar-env.sh" validar
verifica "env validar: exit 0 sem escrever nada" 'test "$RC" = 0 && test -z "$(cat "$C/out")"'
novo_cenario; menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/a" >/dev/null; menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/a" >/dev/null; menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/b" >/dev/null
verifica "env idempotente: rodar duas vezes gera o mesmo conteúdo" 'cmp -s "$BASE_DIR/a" "$BASE_DIR/b"'
novo_cenario; roda menv "$AQUI/montar-env.sh"
verifica "env erro: sem subcomando -> exit 2 'uso'" 'test "$RC" = 2 && saida uso'

novo_cenario; menv "$AQUI/montar-env.sh" gerar "$BASE_DIR/a" >/dev/null
verifica "env sentinela: gerar termina com a linha '# fim' e o arquivo continua 'sourceável'" 'test "$(tail -n 1 "$BASE_DIR/a")" = "# fim" && bash -c ". \"$BASE_DIR/a\"; test -n \"\$APP_BASE_URL\""'
novo_cenario; menv "$AQUI/montar-env.sh" gerar > "$C/stdout"
verifica "env sentinela: também no stdout (sem destino)" 'test "$(tail -n 1 "$C/stdout")" = "# fim"'

echo "== publicar-ghcr.sh =="
SHA40=0123456789abcdef0123456789abcdef01234567; S12=0123456789ab
cat > "$RAIZ/bin/docker-pub" <<'STUB'
#!/usr/bin/env bash
echo "docker $*" >> "$STUB_LOG"
case "$1" in
  login) cat > /dev/null; n=$(($(cat "$STUB_CTX/login_n" 2>/dev/null || echo 0) + 1)); echo "$n" > "$STUB_CTX/login_n"
    [ "$n" -gt "${STUB_LOGIN_FAIL_N:-0}" ] || exit 1 ;;
  build) cp -r "${*: -1}/." "$STUB_CTX/" ;;
  buildx) if [ "$3" = inspect ]; then
    case "${*: -1}" in *controle-rotina-deploy:*) mode=${STUB_INSPECT:-unknown} ;; *) mode=${STUB_INSPECT_IMG:-unknown} ;; esac
    case "$mode" in
      exists) ;;
      unknown) echo "ERROR: ghcr.io/x:y: not found" >&2; exit 1 ;;
      msg) echo "$STUB_MSG" >&2; exit 1 ;;
      *) echo "ERROR: failed to authorize: unauthorized" >&2; exit 1 ;;
    esac; fi ;;
  image) [ -n "${STUB_NODIGEST:-}" ] || { ref=${*: -1}; echo "${ref%:*}@sha256:$(printf '%s' "$ref" | sha256sum | cut -c1-64)"; } ;;
  push) n=$(($(cat "$STUB_CTX/push_n" 2>/dev/null || echo 0) + 1)); echo "$n" > "$STUB_CTX/push_n"
    [ "$n" -gt "${STUB_PUSH_FAIL_N:-0}" ] || exit 1
    [ -z "${STUB_PUSH_FAIL:-}" ] || exit 1 ;;
esac
exit 0
STUB
cat > "$RAIZ/bin/git-pub" <<'STUB'
#!/usr/bin/env bash
echo "git $*" >> "$STUB_LOG"
[ -z "${STUB_GIT_FAIL:-}" ] || exit 2
printf '%s\trefs/heads/main\n' "${STUB_TIP:-}"
STUB
chmod +x "$RAIZ/bin/docker-pub" "$RAIZ/bin/git-pub"
pub() { export STUB_CTX="$C/ctx"; mkdir -p "$STUB_CTX"
  roda env PAUSA=0 DOCKER="$RAIZ/bin/docker-pub" GIT="$RAIZ/bin/git-pub" GITHUB_SHA="${SHA_X:-$SHA40}" GITHUB_REPOSITORY_OWNER="${OWNER_X:-Arthur-MARKOWICZ}" \
    GITHUB_ACTOR=bot GHCR_TOKEN=tok-secreto STUB_TIP="${TIP_X-$SHA40}" "$AQUI/publicar-ghcr.sh"; }
REGP=ghcr.io/arthur-markowicz
novo_cenario; pub
verifica "pub feliz: exit 0, imagens e pacote em :sha12 e :main, dono em minúsculas" 'test "$RC" = 0 && logou "push $REGP/controle-rotina-backend:$S12" && logou "push $REGP/controle-rotina-frontend:$S12" && logou "push $REGP/controle-rotina-deploy:$S12" && logou "create --tag $REGP/controle-rotina-deploy:main $REGP/controle-rotina-deploy:$S12" && logou "create --tag $REGP/controle-rotina-backend:main"'
verifica "pub feliz: pacote traz VERSION, VERSION_FULL (40 hex) e os scripts" 'test "$(cat "$C/ctx/VERSION")" = $S12 && test "$(cat "$C/ctx/VERSION_FULL")" = $SHA40 && test -f "$C/ctx/compose.yaml" && test -x "$C/ctx/rollback.sh" && test -f "$C/ctx/deploy-hook.sh" && test -f "$C/ctx/registrar-versao.sh"'
verifica "pub feliz: IMAGENS.lock com 1 linha por serviço, por digest sha256" 'test "$(wc -l < "$C/ctx/IMAGENS.lock")" = 2 && grep -Eq "^backend=$REGP/controle-rotina-backend@sha256:[0-9a-f]{64}$" "$C/ctx/IMAGENS.lock" && grep -Eq "^frontend=$REGP/controle-rotina-frontend@sha256:[0-9a-f]{64}$" "$C/ctx/IMAGENS.lock"'
verifica "pub segurança: faz logout do ghcr.io e não vaza o token na saída" 'logou "logout ghcr.io" && ! saida tok-secreto && ! logou tok-secreto'
verifica "pub: o :main do pacote é movido por último" 'test "$(grep "create --tag" "$STUB_LOG" | tail -1 | grep -c controle-rotina-deploy:main)" = 1'

novo_cenario; TIP_X=ffffffffffffffffffffffffffffffffffffffff pub
verifica "pub rerun de commit antigo (topo da main é outro): só :sha12, :main não anda, aviso" 'test "$RC" = 0 && logou "push $REGP/controle-rotina-deploy:$S12" && ! logou "create --tag" && saida "::warning::" && saida "não é o topo"'
novo_cenario; STUB_GIT_FAIL=1 pub
verifica "pub ls-remote falha 3x: exit 1 com mensagem clara, :main não move, aviso de publicação falhou" 'test "$RC" = 1 && test "$(grep -c "^git ls-remote" "$STUB_LOG")" = 3 && ! logou "create --tag" && saida "consulta ao git ls-remote falhou" && saida "publicação no GHCR falhou"'

novo_cenario; STUB_GIT_FAIL=1 pub
verifica "pub ls-remote falha: pacote :sha12 já foi publicado, só :main fica parado" 'logou "push $REGP/controle-rotina-deploy:$S12" && ! logou "create --tag"'
novo_cenario; STUB_INSPECT_IMG=exists pub
verifica "pub rerun com pacote ausente e imagens :sha12 existentes: não re-empurra backend/frontend, empurra o pacote e usa o digest remoto" 'test "$RC" = 0 && ! logou "push $REGP/controle-rotina-backend" && ! logou "push $REGP/controle-rotina-frontend" && logou "pull --quiet $REGP/controle-rotina-backend:$S12" && logou "push $REGP/controle-rotina-deploy:$S12" && test "$(wc -l < "$C/ctx/IMAGENS.lock")" = 2'
novo_cenario; STUB_INSPECT=exists pub
verifica "pub pacote já existe: não reconstrói, não resobe imagens nem pacote, só reaponta :main" 'test "$RC" = 0 && ! logou "docker build --" && ! logou "docker push" && logou "create --tag $REGP/controle-rotina-deploy:main $REGP/controle-rotina-deploy:$S12"'
novo_cenario; STUB_INSPECT=exists TIP_X=ffffffffffffffffffffffffffffffffffffffff pub
verifica "pub pacote existe e commit antigo: nada é publicado nem movido" 'test "$RC" = 0 && ! logou "docker build --" && ! logou "docker push" && ! logou "create --tag"'

novo_cenario; STUB_INSPECT=erro pub
verifica "pub erro de rede/permissão no inspect: aborta sem build, push nem :main, com aviso explícito" 'test "$RC" = 1 && ! logou "docker build --" && ! logou "docker push" && ! logou "create --tag" && saida "unauthorized" && saida "publicação no GHCR falhou" && saida "puxador NÃO receberá" && saida ":main não mudou"'
for m in "manifest unknown" "MANIFEST_UNKNOWN: x" "name unknown: repo" "NAME_UNKNOWN" "ghcr.io/x:y: not found" "no such manifest"; do
  novo_cenario; STUB_INSPECT=msg STUB_MSG="$m" pub
  verifica "pub inspect '$m' = não encontrado: publica normalmente" 'test "$RC" = 0 && logou "push $REGP/controle-rotina-deploy:$S12"'
done
for m in "denied: permission_denied" "unauthorized" "403 Forbidden" "i/o timeout" "connection refused" "manifest unknown but denied"; do
  novo_cenario; STUB_INSPECT=msg STUB_MSG="$m" pub
  verifica "pub inspect '$m' = erro: aborta sem push nem :main" 'test "$RC" = 1 && ! logou "docker push" && ! logou "create --tag" && saida "não foi possível verificar"'
done
novo_cenario; STUB_LOGIN_FAIL_N=2 pub
verifica "pub login falha 2x e passa na 3a: segue e publica" 'test "$RC" = 0 && test "$(grep -c "docker login" "$STUB_LOG")" = 3 && logou "create --tag"'
novo_cenario; STUB_LOGIN_FAIL_N=9 pub
verifica "pub login falha 3x: exit 1, sem push, aviso de publicação falhou" 'test "$RC" = 1 && test "$(grep -c "docker login" "$STUB_LOG")" = 3 && ! logou "docker push" && saida "login" && saida "publicação no GHCR falhou"'
novo_cenario; STUB_PUSH_FAIL_N=2 pub
verifica "pub push falha 2x e passa na 3a: segue" 'test "$RC" = 0 && logou "create --tag"'
novo_cenario; STUB_NODIGEST=1 pub
verifica "pub digest ausente depois do push: aborta antes de montar o pacote" 'test "$RC" = 1 && saida "digest" && ! logou "docker build --" && ! logou "create --tag"'
novo_cenario; STUB_PUSH_FAIL=1 pub
verifica "pub push falha 3x: exit != 0, aviso, sem :main e logout mesmo assim" 'test "$RC" != 0 && test "$(grep -c "docker push" "$STUB_LOG")" = 3 && saida "publicação no GHCR falhou" && ! logou "create --tag" && logou "logout ghcr.io"'
novo_cenario; SHA_X=abc pub
verifica "pub erro: GITHUB_SHA inválido -> exit 1 sem docker push e aviso distinto (não diz que a publicação falhou)" 'test "$RC" = 1 && saida GITHUB_SHA && ! logou "docker push" && saida "não iniciada" && ! saida "publicação no GHCR falhou"'
novo_cenario; OWNER_X="a b" pub
verifica "pub erro: dono inválido -> exit 1 sem docker login" 'test "$RC" = 1 && saida GITHUB_REPOSITORY_OWNER && ! logou "docker login"'

echo "== enviar-env.sh =="
cat > "$RAIZ/bin/ssh" <<'STUB'
#!/usr/bin/env bash
# Executa a string remota num bash local sobre STUB_REMOTE (no lugar de /srv/controle-rotina), com o stdin recebido.
echo "ssh $*" >> "$STUB_LOG"
n=$(($(cat "$STUB_SSH_N" 2>/dev/null || echo 0) + 1)); echo "$n" > "$STUB_SSH_N"
if [ "$n" -le "${STUB_SSH_255:-0}" ]; then echo "ssh: connect to host x port 22: Connection timed out" >&2; exit 255; fi
cmd=${*: -1}; cmd=${cmd//\/srv\/controle-rotina/$STUB_REMOTE}
[ -z "${STUB_TRUNCA:-}" ] || cmd="head -c 8 | { $cmd"$'\n'"}" # simula o fluxo cortado em trânsito
exec bash -c "$cmd"
STUB
chmod +x "$RAIZ/bin/ssh"
envio() { export STUB_REMOTE="$C/vps" STUB_SSH_N="$C/ssh_n"; [ -d "$STUB_REMOTE" ] || mkdir "$STUB_REMOTE"
  roda env SSH_BIN="$RAIZ/bin/ssh" ESPERA=0 DEPLOY_HOST=h DEPLOY_PORT=22 DEPLOY_USER="${USER_X:-deploy}" "$AQUI/enviar-env.sh" "$@"; }
novo_env_local() { printf 'export A=1\n# fim\n' > "$C/novo.env"; }
novo_cenario; novo_env_local; envio "$C/novo.env"
verifica "envio feliz: runtime.env 0600 com o conteúdo, sem .new" 'test "$RC" = 0 && cmp -s "$C/novo.env" "$C/vps/runtime.env" && test "$(stat -c %a "$C/vps/runtime.env")" = 600 && ! ls "$C/vps"/runtime.env.new* >/dev/null 2>&1'
novo_cenario; novo_env_local; mkdir "$C/vps"; echo velho > "$C/vps/runtime.env"; echo lixo > "$C/vps/runtime.env.new"; chmod 444 "$C/vps/runtime.env.new"; envio "$C/novo.env"
verifica "envio: .new sobrado não se mistura (nome temporário único) e o envio vale" 'test "$RC" = 0 && cmp -s "$C/novo.env" "$C/vps/runtime.env" && test "$(cat "$C/vps/runtime.env.new")" = lixo'
novo_cenario; printf 'export A=1\n' > "$C/novo.env"; envio "$C/novo.env"
verifica "envio erro: arquivo local sem sentinela -> exit 1, nem chama ssh" 'test "$RC" = 1 && saida "# fim" && ! logou "^ssh"'
novo_cenario; novo_env_local; mkdir "$C/vps"; echo velho > "$C/vps/runtime.env"
STUB_TRUNCA=1 envio "$C/novo.env"
verifica "envio truncado em trânsito (sem '# fim' no remoto): exit 1, runtime.env anterior intacto, temporário removido" 'test "$RC" = 1 && saida "incompleto" && test "$(cat "$C/vps/runtime.env")" = velho && ! ls "$C/vps"/runtime.env.new* >/dev/null 2>&1'
novo_cenario; novo_env_local; export STUB_REMOTE="$C/inexistente" STUB_SSH_N="$C/ssh_n"
roda env SSH_BIN="$RAIZ/bin/ssh" ESPERA=0 DEPLOY_HOST=h DEPLOY_PORT=22 DEPLOY_USER=deploy "$AQUI/enviar-env.sh" "$C/novo.env"
verifica "envio cd falha (diretório inexistente): exit 1 sem repetir (não é 255), mostra a causa e não cria nada" 'test "$RC" = 1 && test "$(grep -c "^ssh" "$STUB_LOG")" = 1 && saida "falha na VPS" && saida "No such file" && test ! -e "$C/inexistente"'
novo_cenario; novo_env_local; STUB_SSH_255=2 envio "$C/novo.env"
verifica "envio: 255 duas vezes e depois sucesso -> 3 tentativas, exit 0" 'test "$RC" = 0 && test "$(grep -c "^ssh" "$STUB_LOG")" = 3 && cmp -s "$C/novo.env" "$C/vps/runtime.env"'
novo_cenario; novo_env_local; mkdir "$C/vps"; echo velho > "$C/vps/runtime.env"; STUB_SSH_255=99 envio "$C/novo.env"
verifica "envio: 255 sempre -> 5 tentativas, exit 1, 'sem conexão', arquivo da VPS intacto" 'test "$RC" = 1 && test "$(grep -c "^ssh" "$STUB_LOG")" = 5 && saida "sem conexão" && test "$(cat "$C/vps/runtime.env")" = velho'
novo_cenario; novo_env_local; USER_X=root envio "$C/novo.env"
verifica "envio erro: DEPLOY_USER diferente de deploy -> exit 1 sem ssh" 'test "$RC" = 1 && saida "deploy" && ! logou "^ssh"'
novo_cenario; envio "$C/nao-existe.env"
verifica "envio erro: arquivo local ausente -> exit 2 'uso'" 'test "$RC" = 2 && saida uso'

echo "== instalar-backup.sh =="
cat > "$RAIZ/bin/systemctl" <<'STUB'
#!/usr/bin/env bash
echo "systemctl $*" >> "$STUB_LOG"
[ -z "${STUB_SYSTEMD_FAIL:-}" ]
STUB
chmod +x "$RAIZ/bin/systemctl"
instala() { export STUB_REMOTE="$C/vps" STUB_SSH_N="$C/ssh_n" HOME="$C/home" PATH="$RAIZ/bin:$PATH"; mkdir -p "$STUB_REMOTE" "$HOME"
  roda env SSH_BIN="$RAIZ/bin/ssh" ESPERA=0 DEPLOY_HOST=h DEPLOY_PORT=22 DEPLOY_USER="${USER_X:-deploy}" "$AQUI/instalar-backup.sh" "$@"; }
HOME_ORIG=$HOME; PATH_ORIG=$PATH
novo_cenario; instala
verifica "backup feliz: scripts 0750 e units entregues, units copiadas para o systemd de usuário, daemon-reload" 'test "$RC" = 0 && for f in backup.sh restore.sh; do test "$(stat -c %a "$C/vps/backup/$f")" = 750 || exit 1; done && cmp -s "$AQUI/../backup/backup.sh" "$C/vps/backup/backup.sh" && test -f "$C/home/.config/systemd/user/controle-rotina-backup.timer" && logou "systemctl --user daemon-reload" && ! ls "$C/vps/backup"/*.new >/dev/null 2>&1'
novo_cenario; mkdir -p "$C/vps"; echo token > "$C/vps/.rclone.conf"; instala; instala
verifica "backup idempotente: segunda execução também ok e arquivos alheios (.rclone.conf) intactos" 'test "$RC" = 0 && test "$(cat "$C/vps/.rclone.conf")" = token'
novo_cenario; STUB_SSH_255=2 instala
verifica "backup repete quando o ssh sai 255 e conclui" 'test "$RC" = 0 && test "$(cat "$C/ssh_n")" = 3'
novo_cenario; STUB_SSH_255=99 instala
verifica "backup erro: 5 tentativas com 255 -> exit 1 'sem conexão'" 'test "$RC" = 1 && saida "sem conexão" && test "$(cat "$C/ssh_n")" = 5'
novo_cenario; STUB_SYSTEMD_FAIL=1 instala
verifica "backup: systemd de usuário indisponível só avisa (exit 0)" 'test "$RC" = 0 && saida "AVISO: systemd de usuário indisponível"'
novo_cenario; mkdir -p "$C/vazio"; ORIGEM="$C/vazio" instala
verifica "backup erro: origem sem os arquivos -> exit 1 sem chamar ssh" 'test "$RC" = 1 && saida "ausente" && ! logou "^ssh"'
novo_cenario; USER_X=root instala
verifica "backup erro: DEPLOY_USER diferente de deploy -> exit 1 sem ssh" 'test "$RC" = 1 && saida "deploy" && ! logou "^ssh"'
HOME=$HOME_ORIG; PATH=$PATH_ORIG

echo "== artefatos estáticos =="
RP=$(cd "$AQUI/../.." && pwd)
verifica "docker: os 3 Dockerfiles ligam o pacote ao repositório (LABEL ...image.source)" 'for f in backend/Dockerfile frontend/frontend-web/Dockerfile infra/deploy/pacote/Dockerfile; do grep -q "^LABEL org.opencontainers.image.source=https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina$" "$RP/$f" || exit 1; done'
verifica "docker: Dockerfile do pacote copia VERSION_FULL e IMAGENS.lock" 'grep -q "VERSION_FULL" "$RP/infra/deploy/pacote/Dockerfile" && grep -q "IMAGENS.lock" "$RP/infra/deploy/pacote/Dockerfile"'
verifica "workflow: deploy.yml só roda o job deploy em refs/heads/main" 'grep -q "if: github.event_name != .pull_request. && github.ref == .refs/heads/main." "$RP/.github/workflows/deploy.yml"'
verifica "workflow: sincronizar-env.yml só roda na main e tem grupo de concorrência próprio" 'grep -q "if: github.ref == .refs/heads/main." "$RP/.github/workflows/sincronizar-env.yml" && grep -q "group: sincronizar-env-controle-rotina" "$RP/.github/workflows/sincronizar-env.yml" && ! grep -q "group: deploy-controle-rotina-production" "$RP/.github/workflows/sincronizar-env.yml"'
verifica "workflow: passo de publicação tem timeout-minutes: 10" 'awk "/- name: Publicar imagens e pacote/{f=1} f&&/timeout-minutes: 10/{ok=1} END{exit !ok}" "$RP/.github/workflows/deploy.yml"'
PUB='awk "/- name: Publicar imagens e pacote/{f=1;next} f&&/^      - name:/{exit} f" "$RP/.github/workflows/deploy.yml"'
verifica "workflow: deploy.yml não usa SSH, scp, docker save/load nem chave de deploy (sem SSH de entrada)" '! grep -qE "ssh |scp |docker image (save|load)|DEPLOY_SSH_PRIVATE_KEY|DEPLOY_KNOWN_HOSTS|DEPLOY_HOST|\.deploy-ssh-ativo" "$RP/.github/workflows/deploy.yml"'
verifica "workflow: deploy.yml não referencia secrets de produção da aplicação (só GITHUB_TOKEN)" '! grep -E "secrets\." "$RP/.github/workflows/deploy.yml" | grep -qv "secrets.GITHUB_TOKEN"'
verifica "workflow: publicação existe, é fatal (sem continue-on-error nem if próprio) e vem depois da validação do pacote" 'test -n "$(eval "$PUB")" && ! eval "$PUB" | grep -qE "continue-on-error|^        if:" && ! grep -q "continue-on-error" "$RP/.github/workflows/deploy.yml" && awk "/- name: Validar pacote de deploy/{v=NR} /- name: Publicar imagens e pacote/{p=NR} END{exit !(v && p>v)}" "$RP/.github/workflows/deploy.yml"'
verifica "workflow: packages: write só no job deploy" 'test "$(grep -c "^      packages: write" "$RP/.github/workflows/deploy.yml")" = 1 && ! grep -v "^ *#" "$RP/.github/workflows/deploy.yml" | grep -c "packages: write" | grep -qv "^1$" && awk "/^  deploy:/{f=1} f&&/packages: write/{ok=1} END{exit !ok}" "$RP/.github/workflows/deploy.yml"'
verifica "workflow: instalar-backup.yml é manual, só na main, environment production, contents: read e grupo próprio" 'f="$RP/.github/workflows/instalar-backup.yml"; test -f "$f" && grep -q "^  workflow_dispatch:" "$f" && ! grep -qE "^  (push|pull_request):" "$f" && grep -q "if: github.ref == .refs/heads/main." "$f" && grep -q "environment: production" "$f" && grep -q "contents: read" "$f" && ! grep -q "write" "$f" && grep -q "group: instalar-backup-controle-rotina" "$f" && ! grep -q "group: deploy-controle-rotina-production" "$f"'
verifica "workflow: instalar-backup.sh repete só no ssh 255" 'grep -q "rc. = 255" "$RP/infra/deploy/instalar-backup.sh"'
verifica "workflow: instalar-backup.yml chama instalar-backup.sh e fixa actions por SHA" 'f="$RP/.github/workflows/instalar-backup.yml"; grep -q "bash infra/deploy/instalar-backup.sh" "$f" && ! grep -E "uses: " "$f" | grep -qvE "@[0-9a-f]{40}"'
if command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1; then
  verifica "compose sem versão informada: sem APP_VERSION resolve controle-rotina-{backend,frontend}:latest" 'cfg=$(cd "$RP" && env -u APP_VERSION COMPOSE_DISABLE_ENV_FILE=1 POSTGRES_DB=x POSTGRES_USER=y POSTGRES_PASSWORD=z POSTGRES_BIND_ADDRESS=127.0.0.1 BACKEND_BIND_ADDRESS=127.0.0.1 FRONTEND_BIND_ADDRESS=127.0.0.1 SPRING_PROFILES_ACTIVE=prod APP_SECURITY_JWT_SECRET=validation-only-jwt-secret-at-least-32-bytes docker compose --project-name t -f compose.yaml config) && grep -q "image: controle-rotina-backend:latest" <<<"$cfg" && grep -q "image: controle-rotina-frontend:latest" <<<"$cfg"'
else
  echo "  SKIP compose sem versão informada (docker compose indisponível)"
fi

echo; echo "passou=$PASSOU falhou=$FALHOU"
[ "$FALHOU" -eq 0 ]
