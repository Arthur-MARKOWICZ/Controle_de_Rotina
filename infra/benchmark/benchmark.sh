#!/usr/bin/env bash
# Benchmark local de desempenho (so local; nao roda no CI). Uso: infra/benchmark/benchmark.sh [--atualizar-baseline]
# --atualizar-baseline e a UNICA forma de escrever openspec/benchmark/baseline.json (decisao do usuario).
set -euo pipefail

RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$RAIZ"
PROJ=controle-rotina-bench
PORTA=18080
K6_IMAGE=grafana/k6:0.52.0
COMPOSE=(docker compose -p "$PROJ" -f docker-compose.yml -f infra/benchmark/compose.bench.yml)
BASELINE=openspec/benchmark/baseline.json
OUT="$(mktemp -d)"; chmod 777 "$OUT" # k6 roda como outro uid
STATS_PID=""

limpar() {
  [[ -n "$STATS_PID" ]] && kill "$STATS_PID" 2>/dev/null || true
  "${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  rm -rf "$OUT"
}
trap limpar EXIT

# Uma medicao completa, sempre com stack e banco novos.
medir() {
  "${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  echo "Subindo stack isolada ($PROJ, porta $PORTA)..."
  "${COMPOSE[@]}" up -d --build backend

  local saudavel=0
  for _ in $(seq 1 90); do
    if curl -fsS "http://127.0.0.1:$PORTA/actuator/health" 2>/dev/null | grep -q '"status":"UP"'; then saudavel=1; break; fi
    sleep 2
  done
  [[ "$saudavel" == 1 ]] || { echo "ERRO: a stack nao subiu (backend nao ficou saudavel em 180 s)" >&2; exit 3; }

  CID="$("${COMPOSE[@]}" ps -q backend)"
  rm -f "$OUT/cenarios.json"
  : > "$OUT/recursos.csv"
  ( while true; do docker stats --no-stream --format '{{.MemUsage}},{{.CPUPerc}}' "$CID" >> "$OUT/recursos.csv" 2>/dev/null || true; sleep 1; done ) &
  STATS_PID=$!

  echo "Rodando k6..."
  docker run --rm --network "${PROJ}_default" -v "$OUT:/out" -v "$RAIZ/infra/benchmark:/scripts:ro" \
    -e BASE_URL=http://backend:8080 "$K6_IMAGE" run --quiet /scripts/cenarios.js
  kill "$STATS_PID" 2>/dev/null || true; STATS_PID=""
}

ARGS=(--cenarios "$OUT/cenarios.json" --recursos "$OUT/recursos.csv" --baseline "$BASELINE"
      --reports reports --commit "$(git rev-parse --short HEAD)" --primeira "$OUT/primeira.json")
[[ "${1:-}" == "--atualizar-baseline" ]] && ARGS+=(--atualizar-baseline)

medir
rc=0; node infra/benchmark/comparar.mjs "${ARGS[@]}" || rc=$?
# 10 = so violacoes de desempenho: repete a carga e bloqueia apenas o que se repetir
if [[ "$rc" == 10 ]]; then
  echo "Violacao na 1a rodada; rodando de novo para confirmar..."
  medir
  rc=0; node infra/benchmark/comparar.mjs "${ARGS[@]}" || rc=$?
fi
exit "$rc"
