#!/usr/bin/env bash
# Testes de backup.sh e restore.sh com docker/rclone simulados por stubs no PATH.
# Uso: infra/backup/test.sh   (sai com 1 se algum cenário falhar)
set -Eeuo pipefail

AQUI=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
RAIZ=$(mktemp -d)
trap 'rm -rf "$RAIZ"' EXIT
mkdir -p "$RAIZ/bin"

# docker simulado: pg_dump gera conteúdo fixo; pg_restore --list/restore leem stdin.
cat > "$RAIZ/bin/docker" <<'STUB'
#!/usr/bin/env bash
echo "docker $*" >> "$STUB_LOG"
all="$*"
case "$all" in
  *pg_dump*) [ -z "${STUB_DUMP_FAIL:-}" ] || exit 1; echo "PGDMP-conteudo-simulado"; exit 0 ;;
  *"pg_restore --list"*) readlink /proc/self/fd/0 >> "$STUB_LOG.tmpnames"; [ -z "${STUB_LIST_FAIL:-}" ] || exit 1; cat > /dev/null; exit 0 ;;
  *"pg_restore -U"*) if grep -q CORROMPIDO; then echo "pg_restore: erro" >&2; exit 1; fi; exit 0 ;;
  *psql*) echo "${STUB_COUNT:-3}"; exit 0 ;;
  *) exit 0 ;;
esac
STUB
# rclone simulado: "Drive" é a pasta $DRIVE_DIR.
cat > "$RAIZ/bin/rclone" <<'STUB'
#!/usr/bin/env bash
echo "rclone $*" >> "$STUB_LOG"
[ -z "${STUB_RCLONE_AUTH_FAIL:-}" ] || { echo "token expirado" >&2; exit 1; }
case "$1" in
  copyto) [ -n "${STUB_NO_UPLOAD:-}" ] || cp "$2" "$DRIVE_DIR/$(basename "$3")" ;;
  lsf) ls -1 "$DRIVE_DIR" ;;
  delete) : ;;
esac
STUB
chmod +x "$RAIZ/bin/"*
export PATH="$RAIZ/bin:$PATH"

PASSOU=0; FALHOU=0
ok()  { PASSOU=$((PASSOU + 1)); echo "  ok   $1"; }
bad() { FALHOU=$((FALHOU + 1)); echo "  FAIL $1"; }
# verifica <nome> <comando...>: passa se o comando retornar 0.
verifica() { local n=$1; shift; if "$@"; then ok "$n"; else bad "$n"; fi; }
nao() { ! "$@"; }

novo_cenario() {
  C=$(mktemp -d -p "$RAIZ"); mkdir -p "$C/bk" "$C/drive"
  export STUB_LOG="$C/log" DRIVE_DIR="$C/drive" BACKUP_DIR="$C/bk" \
    COMPOSE_FILE=/x/compose.yaml RCLONE_CONFIG="$C/rc.conf" BACKUP_DATA=2026-12-16
  : > "$STUB_LOG"
  unset STUB_DUMP_FAIL STUB_LIST_FAIL STUB_RCLONE_AUTH_FAIL STUB_NO_UPLOAD STUB_COUNT
}
roda() { RC=0; "$@" > "$C/out" 2>&1 || RC=$?; }
semear() { for i in $(seq 1 "$1"); do printf 'antigo%s' "$i" > "$BACKUP_DIR/2026-11-$(printf %02d "$i").dump"; touch -d "2026-11-$(printf %02d "$i")" "$BACKUP_DIR/2026-11-$(printf %02d "$i").dump"; done; }
tmps() { ls "$BACKUP_DIR"/*.tmp 2>/dev/null | wc -l; }
dumps() { ls "$BACKUP_DIR"/*.dump 2>/dev/null | wc -l; }

echo "== backup.sh =="
novo_cenario; roda "$AQUI/backup.sh"
verifica "feliz: exit 0, dump local e no Drive, sem .tmp" test "$RC" = 0 -a -s "$BACKUP_DIR/2026-12-16.dump" -a -f "$DRIVE_DIR/2026-12-16.dump" -a "$(tmps)" = 0
verifica "feliz: rclone delete usa --min-age 15d e --drive-use-trash=false" grep -q -- 'delete --min-age 15d --drive-use-trash=false' "$STUB_LOG"

novo_cenario; semear 3; STUB_DUMP_FAIL=1 roda "$AQUI/backup.sh"
verifica "erro: pg_dump falha -> exit != 0" test "$RC" != 0
verifica "erro: pg_dump falha -> nenhum .dump novo nem .tmp" test ! -e "$BACKUP_DIR/2026-12-16.dump" -a "$(tmps)" = 0
verifica "anomalia: dump anterior preservado na falha" test "$(cat "$BACKUP_DIR/2026-11-03.dump")" = antigo3
verifica "anomalia: falha não copia nada ao Drive" test -z "$(ls "$DRIVE_DIR")"

novo_cenario; semear 15; STUB_DUMP_FAIL=1 roda "$AQUI/backup.sh"
verifica "anomalia: falha com 15 dumps não apaga histórico" test "$(dumps)" = 15

novo_cenario; semear 15; roda "$AQUI/backup.sh"
verifica "retenção: 15 + novo = 15, o mais antigo sai" test "$(dumps)" = 15 -a ! -e "$BACKUP_DIR/2026-11-01.dump" -a -e "$BACKUP_DIR/2026-12-16.dump"

novo_cenario; semear 15; touch "$BACKUP_DIR/2026-11-01.dump"; roda "$AQUI/backup.sh"
verifica "retenção: ordena pelo nome, não pelo mtime (dump antigo com mtime novo sai)" test "$(dumps)" = 15 -a ! -e "$BACKUP_DIR/2026-11-01.dump" -a -e "$BACKUP_DIR/2026-11-15.dump"

novo_cenario; roda "$AQUI/backup.sh"
verifica "segurança: dump criado com modo 600" test "$(stat -c %a "$BACKUP_DIR/2026-12-16.dump")" = 600

novo_cenario; semear 2; STUB_LIST_FAIL=1 roda "$AQUI/backup.sh"
verifica "erro: pg_restore --list falha -> exit != 0, sem .dump novo, sem .tmp, histórico intacto" test "$RC" != 0 -a ! -e "$BACKUP_DIR/2026-12-16.dump" -a "$(tmps)" = 0 -a "$(dumps)" = 2

novo_cenario; STUB_RCLONE_AUTH_FAIL=1 roda "$AQUI/backup.sh"
verifica "erro: auth do Drive falha -> exit 1 e dump local mantido" test "$RC" = 1 -a -s "$BACKUP_DIR/2026-12-16.dump"

novo_cenario; STUB_NO_UPLOAD=1 roda "$AQUI/backup.sh"
verifica "erro: dia sem dump no Drive -> exit 1 com mensagem" test "$RC" = 1 -a -s "$BACKUP_DIR/2026-12-16.dump"
verifica "erro: mensagem cita o arquivo ausente" grep -q '2026-12-16.dump não encontrado' "$C/out"

novo_cenario; printf 'x' > "$DRIVE_DIR/2026-12-15.dump"; roda "$AQUI/backup.sh"
verifica "anomalia: Drive com dump de ontem não é confundido com o de hoje" test "$RC" = 0 -a -f "$DRIVE_DIR/2026-12-16.dump"

novo_cenario; roda "$AQUI/backup.sh"; BK1=$BACKUP_DIR; roda "$AQUI/backup.sh"
verifica "anomalia: .tmp de cada execução tem nome distinto" test "$(sort -u "$STUB_LOG.tmpnames" | wc -l)" = 2 -a "$(wc -l < "$STUB_LOG.tmpnames")" = 2

novo_cenario; flock "$BACKUP_DIR/.backup.lock" sleep 30 & SEGURA=$!; sleep 0.5
printf 'parcial' > "$BACKUP_DIR/2026-12-16.dump.999.tmp"; roda "$AQUI/backup.sh"; kill "$SEGURA"; wait "$SEGURA" 2>/dev/null || true
verifica "erro: backup concorrente recusado com exit 1 e mensagem" eval 'test "$RC" = 1 && grep -q "já há um backup em andamento" "$C/out"'
verifica "anomalia: concorrente não toca o .tmp da primeira e não deixa outro" eval 'test "$(tmps)" = 1 && test "$(cat "$BACKUP_DIR/2026-12-16.dump.999.tmp")" = parcial && test ! -s "$STUB_LOG"'

echo "== restore.sh =="
mk() { printf '%s' "$2" > "$C/$1.dump"; }
novo_cenario; mk bom PGDMP; roda "$AQUI/restore.sh" "$C/bom.dump"
verifica "feliz: exit 0 e contagens exibidas" eval 'test "$RC" = 0 && grep -q '\''usuario: 3 linhas'\'' "$C/out" && grep -q '\''tarefa: 3 linhas'\'' "$C/out"'
verifica "feliz: container descartável removido" grep -q 'docker rm -fv restore-teste-' "$STUB_LOG"
verifica "anomalia: pg_isready checa via TCP (-h 127.0.0.1)" grep -q 'pg_isready -h 127.0.0.1' "$STUB_LOG"
verifica "anomalia: nunca usa o compose da produção" nao grep -q 'compose' "$STUB_LOG"

novo_cenario; roda "$AQUI/restore.sh"
verifica "erro: sem argumento -> exit 1 com uso, sem subir container" eval 'test "$RC" = 1 && grep -q Uso "$C/out" && test ! -s "$STUB_LOG"'

novo_cenario; roda "$AQUI/restore.sh" "$C/nao-existe.dump"
verifica "erro: arquivo inexistente -> exit 1, sem subir container" test "$RC" = 1 -a ! -s "$STUB_LOG"

novo_cenario; : > "$C/vazio.dump"; roda "$AQUI/restore.sh" "$C/vazio.dump"
verifica "erro: arquivo vazio -> exit 1" test "$RC" = 1

novo_cenario; mk ruim CORROMPIDO; roda "$AQUI/restore.sh" "$C/ruim.dump"
verifica "erro: dump corrompido -> exit 1 e container removido" eval 'test "$RC" != 0 && grep -q '\''docker rm -fv restore-teste-'\'' "$STUB_LOG"'

novo_cenario; mk bom PGDMP; STUB_COUNT=0 roda "$AQUI/restore.sh" "$C/bom.dump"
verifica "erro: tabela sem linhas -> exit 1 com mensagem" eval 'test "$RC" = 1 && grep -q '\''sem linhas'\'' "$C/out"'

echo
echo "Resultado: $PASSOU ok, $FALHOU falhas"
[ "$FALHOU" = 0 ]
