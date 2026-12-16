#!/usr/bin/env bash
# Testes de registrar-versao.sh e rollback.sh com docker/curl simulados por stubs.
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
  "image ls") cat "$STUB_IMAGES" 2>/dev/null || true ;;
  "image rm") [ -z "${STUB_RM_FAIL:-}" ] || exit 1 ;;
  "compose --project-name") case " $* " in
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
verifica() { local n=$1; if eval "$2"; then ok "$n"; else bad "$n"; fi; }

novo_cenario() {
  C=$(mktemp -d -p "$RAIZ"); export BASE_DIR="$C/srv" STUB_LOG="$C/log" STUB_IMAGES="$C/imgs"
  mkdir -p "$BASE_DIR"; : > "$STUB_LOG"; : > "$STUB_IMAGES"
  unset STUB_EXITED STUB_RUNNING STUB_MISSING STUB_RM_FAIL STUB_UP_FAIL STUB_CURL_FAIL
}
roda() { RC=0; "$@" > "$C/out" 2>&1 || RC=$?; }
reg() { [ -z "${1:-}" ] || printf '%s\n' "$1" > "$BASE_DIR/.current"; [ -z "${2:-}" ] || printf '%s\n' "$2" > "$BASE_DIR/.previous"; }
lê() { cat "$BASE_DIR/$1" 2>/dev/null || echo "-"; }
saida() { grep -q -- "$1" "$C/out"; }
logou() { grep -q -- "$1" "$STUB_LOG"; }
sem_docker() { ! grep -q '^docker' "$STUB_LOG"; }
env_runtime() { printf 'export APP_SECURITY_JWT_SECRET=segredo-xyz\n' > "$BASE_DIR/runtime.env"; chmod 600 "$BASE_DIR/runtime.env"; echo "name: x" > "$BASE_DIR/compose.yaml"; }
# imagens(<tags novas->antigas>): linhas "data|tag" (a data decresce)
imagens() { local d=28; for t in "$@"; do echo "2026-12-$d 10:00:00 -0300 -03|$t" >> "$STUB_IMAGES"; d=$((d - 1)); done; }
A=aaaaaaaaaaaa; B=bbbbbbbbbbbb; Cc=cccccccccccc

echo "== registrar-versao.sh =="
novo_cenario; reg $A; roda "$AQUI/registrar-versao.sh" $B
verifica "feliz: .previous=aaa .current=bbb, sem .tmp" 'test "$(lê .previous)" = $A -a "$(lê .current)" = $B -a "$RC" = 0 -a -z "$(ls "$BASE_DIR" | grep tmp || true)"'

novo_cenario; roda "$AQUI/registrar-versao.sh" $B
verifica "anomalia: primeiro deploy -> .current=bbb e sem .previous" 'test "$RC" = 0 -a "$(lê .current)" = $B -a ! -e "$BASE_DIR/.previous"'

novo_cenario; reg $B $A; roda "$AQUI/registrar-versao.sh" $B
verifica "anomalia: mesmo commit reimplantado mantém .previous" 'test "$(lê .previous)" = $A -a "$(lê .current)" = $B'

novo_cenario; reg $A; imagens 050505050505 040404040404 030303030303 020202020202 010101010101; echo "2026-01-01 10:00:00 -0300 -03|latest" >> "$STUB_IMAGES"
roda "$AQUI/registrar-versao.sh" $B
verifica "retenção: sai a mais antiga nos dois serviços" 'logou '\''image rm controle-rotina-backend:010101010101'\'' -a "$(grep -c '\''image rm .*010101010101'\'' "$STUB_LOG")" = 2'
verifica "retenção: não remove as 3 mais novas nem latest" 'test "$(grep -c '\''image rm'\'' "$STUB_LOG")" = 4'
verifica "retenção: 5 tags -> remove t2 e t1 (as duas mais velhas)" 'logou '\''image rm controle-rotina-frontend:020202020202'\'''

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

echo; echo "passou=$PASSOU falhou=$FALHOU"
[ "$FALHOU" -eq 0 ]
