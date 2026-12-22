// k6: setup cadastra 1 usuario + 1 login (rate limit 20/min por IP) e popula dados fixos.
// O setup aquece todas as rotas (JVM); cenarios rodam em sequencia e o inicio de cada um e descartado. handleSummary grava
// /out/cenarios.json no formato {nome: {p50,p95,p99,rps,total,req5xx,erros}} lido por comparar.mjs.
import http from 'k6/http';
import exec from 'k6/execution';
import { Trend, Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://backend:8080';
const AQUECIMENTO_S = 20; // todas as rotas, no setup, fora das metricas
const WARMUP_S = 5;
const DURACAO_S = 30; // por cenario; total ~2 min, abaixo do TTL de 15 min do access token
// datas em BRT (UTC-3, sem horario de verao)
const diaMais = (n) => new Date(Date.now() - 3 * 3600000 + n * 86400000).toISOString().slice(0, 10);
const HOJE = diaMais(0);

const rotas = {
  planos: `/planos?data=${diaMais(1)}`,
  calendario: `/calendario?dataDe=${HOJE}&dataAte=${diaMais(6)}`,
  tarefas: '/tarefas?page=0&size=50',
  habitos: '/habitos?page=0&size=50',
};
const nomes = Object.keys(rotas);

const dur = {}, total = {}, r5xx = {}, erros = {};
nomes.forEach((n) => {
  dur[n] = new Trend(`dur_${n}`, true);
  total[n] = new Counter(`total_${n}`);
  r5xx[n] = new Counter(`r5xx_${n}`);
  erros[n] = new Counter(`erros_${n}`);
});

export const options = {
  summaryTrendStats: ['med', 'p(95)', 'p(99)'],
  scenarios: Object.fromEntries(nomes.map((n, i) => [n, {
    executor: 'constant-vus', vus: 5, duration: `${DURACAO_S}s`,
    startTime: `${i * DURACAO_S}s`, exec: n,
  }])),
};

const post = (path, body, token) => http.post(`${BASE}${path}`, JSON.stringify(body), {
  headers: token ? { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` } : { 'Content-Type': 'application/json' },
});
const exigir = (res, esperado, o) => {
  if (res.status !== esperado) throw new Error(`setup: ${o} => ${res.status} ${res.body}`);
  return res;
};

export function setup() {
  const email = `bench-${Date.now()}@bench.local`, senha = 'Bench#12345a';
  exigir(post('/usuarios', { nome: 'Benchmark', email, senha }), 201, 'POST /usuarios');
  const token = exigir(post('/auth/login', { email, senha }), 200, 'POST /auth/login').json('accessToken');
  for (let i = 0; i < 30; i++) {
    exigir(post('/tarefas', { titulo: `Tarefa ${i}`, duracaoMinutos: 30, prazo: `${diaMais(2 + (i % 5))}T20:00:00Z` }, token), 201, 'POST /tarefas');
  }
  for (let i = 0; i < 5; i++) {
    exigir(post('/habitos', { titulo: `Habito ${i}`, tipo: 'TEMPO', duracaoMinutos: 30,
      diasSemana: ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA', 'SEXTA', 'SABADO', 'DOMINGO'] }, token), 201, 'POST /habitos');
  }
  exigir(post(`/planos/gerar?data=${diaMais(1)}`, {}, token), 201, 'POST /planos/gerar');
  const gets = nomes.map((n) => ['GET', `${BASE}${rotas[n]}`, null, { headers: { Authorization: `Bearer ${token}` } }]);
  for (const fim = Date.now() + AQUECIMENTO_S * 1000; Date.now() < fim;) http.batch(gets);
  return { token };
}

function medir(nome, { token }) {
  // relativo ao cenario: currentTestRunDuration do k6 inclui o setup()
  const t0 = Date.now() - exec.scenario.startTime;
  const res = http.get(`${BASE}${rotas[nome]}`, { headers: { Authorization: `Bearer ${token}` } });
  // so conta depois do warm-up do proprio cenario
  if (t0 >= WARMUP_S * 1000) {
    dur[nome].add(res.timings.duration);
    total[nome].add(1);
    if (res.status >= 500) r5xx[nome].add(1);
    if (res.status !== 200) erros[nome].add(1);
  }
}
export const planos = (d) => medir('planos', d);
export const calendario = (d) => medir('calendario', d);
export const tarefas = (d) => medir('tarefas', d);
export const habitos = (d) => medir('habitos', d);

export function handleSummary(data) {
  const v = (m, k) => (data.metrics[m] && data.metrics[m].values[k]) || 0;
  const saida = Object.fromEntries(nomes.map((n) => [n, {
    p50: v(`dur_${n}`, 'med'), p95: v(`dur_${n}`, 'p(95)'), p99: v(`dur_${n}`, 'p(99)'),
    rps: v(`total_${n}`, 'count') / (DURACAO_S - WARMUP_S),
    total: v(`total_${n}`, 'count'), req5xx: v(`r5xx_${n}`, 'count'), erros: v(`erros_${n}`, 'count'),
  }]));
  return { '/out/cenarios.json': JSON.stringify(saida, null, 2), stdout: JSON.stringify(saida) + '\n' };
}
