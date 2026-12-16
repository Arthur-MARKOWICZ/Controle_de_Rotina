#!/usr/bin/env bash
# Restaura um dump em um Postgres descartável e confere linhas das tabelas principais.
# Nunca toca o banco de produção e não recebe credenciais dele.
# Uso: restore.sh <arquivo.dump>
set -Eeuo pipefail

ARQUIVO=${1:-}
IMAGEM=${RESTORE_IMAGEM:-postgres:16-alpine}
TABELAS=(usuario tarefa) # nomes conferidos nas migrations V1 e V3
NOME="restore-teste-$$"

if [ -z "$ARQUIVO" ] || [ ! -s "$ARQUIVO" ]; then
  echo "Uso: $0 <arquivo.dump> (arquivo inexistente ou vazio: '${ARQUIVO}')" >&2
  exit 1
fi

# -v: a imagem declara VOLUME; sem ele sobra volume anônimo com dados pessoais.
# Senha só vale dentro deste container descartável (sem porta publicada).
trap 'docker rm -fv "$NOME" >/dev/null 2>&1 || true' EXIT
docker run -d --name "$NOME" -e POSTGRES_PASSWORD=descartavel -e POSTGRES_DB=restore "$IMAGEM" > /dev/null

echo ">>> Aguardando o Postgres descartável..."
for _ in $(seq 1 60); do
  # -h 127.0.0.1: o servidor temporário do init escuta só no socket; só o final tem TCP.
  # Duas checagens seguidas: a imagem reinicia o servidor uma vez durante o init.
  if docker exec "$NOME" pg_isready -h 127.0.0.1 -U postgres -d restore -q \
     && sleep 2 && docker exec "$NOME" pg_isready -h 127.0.0.1 -U postgres -d restore -q; then
    pronto=1; break
  fi
  sleep 1
done
[ "${pronto:-0}" = 1 ] || { echo "ERRO: Postgres descartável não ficou pronto." >&2; exit 1; }

echo ">>> Restaurando $ARQUIVO..."
docker exec -i "$NOME" pg_restore -U postgres -d restore --clean --if-exists --no-owner --exit-on-error < "$ARQUIVO"

falhou=0
for t in "${TABELAS[@]}"; do
  n=$(docker exec "$NOME" psql -U postgres -d restore -Atc "SELECT count(*) FROM $t")
  echo "$t: $n linhas"
  [ "$n" -gt 0 ] || { echo "ERRO: tabela $t sem linhas." >&2; falhou=1; }
done
[ "$falhou" = 0 ] && echo ">>> Restore verificado." || exit 1
