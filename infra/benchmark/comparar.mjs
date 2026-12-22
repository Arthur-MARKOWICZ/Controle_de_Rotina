import { readFile, writeFile, mkdir } from 'node:fs/promises';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export class BaselineAusenteError extends Error {
  constructor(caminho) { super(`baseline ausente: ${caminho}`); this.name = 'BaselineAusenteError'; }
}
export class BaselineInvalidoError extends Error {
  constructor(motivo) { super(`baseline invalido: ${motivo}`); this.name = 'BaselineInvalidoError'; }
}

const EPS = 1e-9; // ponto flutuante: exatamente no limite nao viola

export async function lerBaseline(caminho) {
  let texto;
  try { texto = await readFile(caminho, 'utf8'); } catch (e) {
    if (e.code === 'ENOENT') throw new BaselineAusenteError(caminho);
    throw e;
  }
  let json;
  try { json = JSON.parse(texto); } catch (e) { throw new BaselineInvalidoError(e.message); }
  if (!json || typeof json.cenarios !== 'object' || json.cenarios === null) {
    throw new BaselineInvalidoError('campo "cenarios" ausente');
  }
  const exigir = (v, campo) => {
    if (!(Number.isFinite(v) && v > 0)) throw new BaselineInvalidoError(`"${campo}" deve ser numero finito positivo`);
  };
  for (const [nome, c] of Object.entries(json.cenarios)) {
    exigir(c?.p95, `cenarios.${nome}.p95`);
    exigir(c?.rps, `cenarios.${nome}.rps`);
  }
  exigir(json.recursos?.ramPicoMb, 'recursos.ramPicoMb');
  return json;
}

export function comparar({ medido, baseline, limites, memLimiteMb }) {
  const violacoes = [], semBaseline = [], falhos = [];
  const pct = (m, b) => ((m - b) / b) * 100;
  for (const [nome, m] of Object.entries(medido.cenarios)) {
    if (!m.total) { falhos.push(nome); continue; }
    if (m.req5xx > 0) violacoes.push({ cenario: nome, metrica: '5xx', medido: m.req5xx, baseline: 0, percentual: null, limite: 0 });
    if (m.erros > 0) violacoes.push({ cenario: nome, metrica: 'erros', medido: m.erros / m.total, baseline: 0, percentual: null, limite: 0 });
    const b = baseline.cenarios[nome];
    if (!b) { semBaseline.push(nome); continue; }
    const p95 = pct(m.p95, b.p95);
    if (p95 > limites.p95PioraMaxPct + EPS && m.p95 - b.p95 >= limites.p95PisoMs - EPS) {
      violacoes.push({ cenario: nome, metrica: 'p95', medido: m.p95, baseline: b.p95, percentual: p95, limite: limites.p95PioraMaxPct });
    }
    const queda = -pct(m.rps, b.rps);
    if (queda > limites.rpsQuedaMaxPct + EPS) {
      violacoes.push({ cenario: nome, metrica: 'rps', medido: m.rps, baseline: b.rps, percentual: -queda, limite: limites.rpsQuedaMaxPct });
    }
  }
  const ram = medido.recursos.ramPicoMb;
  if (ram > (memLimiteMb * limites.ramMaxPctDoLimite) / 100 + EPS) {
    violacoes.push({ cenario: 'backend', metrica: 'ram-limite', medido: ram, baseline: null, percentual: (ram / memLimiteMb) * 100, limite: limites.ramMaxPctDoLimite });
  }
  const bRam = baseline.recursos?.ramPicoMb; // ausente so na atualizacao de baseline
  if (bRam && pct(ram, bRam) > limites.ramPioraMaxPct + EPS) {
    violacoes.push({ cenario: 'backend', metrica: 'ram', medido: ram, baseline: bRam, percentual: pct(ram, bRam), limite: limites.ramPioraMaxPct });
  }
  return { ok: !violacoes.length && !semBaseline.length && !falhos.length, violacoes, semBaseline, falhos };
}

// Violacoes que dependem de desempenho podem ser ruido e precisam se repetir; o resto bloqueia na hora.
const RUIDOSAS = ['p95', 'rps', 'ram', 'ram-limite'];
export const EXIT_CONFIRMAR = 10;
export const precisaConfirmar = (r) => !r.ok && !r.falhos.length && !r.semBaseline.length
  && r.violacoes.every((v) => RUIDOSAS.includes(v.metrica));

export function confirmar(primeira, segunda) {
  const chave = (v) => `${v.cenario} ${v.metrica}`;
  const na1 = new Set(primeira.violacoes.map(chave)), na2 = new Set(segunda.violacoes.map(chave));
  const violacoes = segunda.violacoes.filter((v) => !RUIDOSAS.includes(v.metrica) || na1.has(chave(v)));
  const naoRepetidas = [
    ...primeira.violacoes.filter((v) => !na2.has(chave(v))).map((v) => `${chave(v)} (so na 1a)`),
    ...segunda.violacoes.filter((v) => !violacoes.includes(v)).map((v) => `${chave(v)} (so na 2a)`),
  ];
  const { semBaseline, falhos } = segunda;
  return { ok: !violacoes.length && !semBaseline.length && !falhos.length, violacoes, semBaseline, falhos, naoRepetidas };
}

// Horario BRT fixo (UTC-3, sem horario de verao), independente do TZ da maquina.
export function nomeRelatorio(dataHora) {
  const brt = new Date(dataHora.getTime() - 3 * 3600 * 1000).toISOString();
  return `benchmark-${brt.slice(0, 10)}-${brt.slice(11, 19).replaceAll(':', '')}`;
}

const f = (n) => (n == null ? '-' : Number(n.toFixed(1)));

export function gerarRelatorio({ resultado, medido, baseline, commit, dataHora }) {
  const json = { ...resultado, commit, dataHora: dataHora.toISOString(), medido, baseline };
  const linhas = Object.entries(medido.cenarios).map(([n, m]) => {
    const b = baseline?.cenarios?.[n];
    return `| ${n} | ${f(m.p50)} | ${f(m.p95)} (base ${f(b?.p95)}) | ${f(m.p99)} | ${f(m.rps)} (base ${f(b?.rps)}) | ${m.total} | ${m.erros} | ${m.req5xx} |`;
  });
  const r = medido.recursos, br = baseline?.recursos;
  const md = [
    `# Benchmark ${nomeRelatorio(dataHora)}`,
    '',
    `Commit: ${commit} - ${resultado.ok ? 'PASSOU' : resultado.pendente ? 'AGUARDANDO CONFIRMACAO (2a rodada)' : 'FALHOU'}`,
    '',
    '| cenario | p50 ms | p95 ms | p99 ms | req/s | total | erros | 5xx |',
    '|---|---|---|---|---|---|---|---|',
    ...linhas,
    '',
    `Backend (docker stats do container, nao so a JVM): RAM pico ${f(r.ramPicoMb)} MB (base ${f(br?.ramPicoMb)}), CPU media ${f(r.cpuMedia)}%, CPU pico ${f(r.cpuPico)}%.`,
    '',
    resultado.naoRepetidas ? '## Violacoes confirmadas nas 2 rodadas (ou que bloqueiam sem confirmacao)' : '## Violacoes',
    ...(resultado.violacoes.length
      ? resultado.violacoes.map((v) => v.metrica === 'erros'
        ? `- ${v.cenario} erros: taxa ${(v.medido * 100).toPrecision(2)}% (limite 0%)`
        : `- ${v.cenario} ${v.metrica}: medido ${f(v.medido)}, baseline ${f(v.baseline)}, variacao ${f(v.percentual)}% (limite ${v.limite}${v.metrica === '5xx' ? '' : '%'})`)
      : ['- nenhuma']),
    ...resultado.semBaseline.map((n) => `- ${n}: sem baseline (peca ao usuario para atualizar)`),
    ...resultado.falhos.map((n) => `- ${n}: FALHO, nenhuma resposta obtida`),
    ...(resultado.naoRepetidas
      ? ['', '## Nao se repetiu (nao bloqueia)', ...(resultado.naoRepetidas.length ? resultado.naoRepetidas.map((n) => `- ${n}`) : ['- nada'])]
      : []),
    '',
  ].join('\n');
  return { md, json };
}

export async function gravarRelatorio(dir, dataHora, { md, json }) {
  await mkdir(dir, { recursive: true });
  const nome = nomeRelatorio(dataHora);
  await writeFile(join(dir, `${nome}.md`), md);
  await writeFile(join(dir, `${nome}.json`), JSON.stringify(json, null, 2));
  return nome;
}

const MB = { B: 1 / 1048576, KiB: 1 / 1024, MiB: 1, GiB: 1024 };
// Linhas do CSV: "<uso> / <limite>,<cpu>%", ex.: "412.3MiB / 1GiB,35.2%"
export function parseRecursos(csv) {
  const ram = [], cpu = [];
  for (const linha of csv.split('\n')) {
    const m = linha.match(/^([\d.]+)(B|KiB|MiB|GiB) \/ [^,]+,([\d.]+)%/);
    if (m) { ram.push(Number(m[1]) * MB[m[2]]); cpu.push(Number(m[3])); }
  }
  if (!ram.length) throw new Error('nenhuma amostra de docker stats');
  return { ramPicoMb: Math.max(...ram), cpuMedia: cpu.reduce((a, b) => a + b, 0) / cpu.length, cpuPico: Math.max(...cpu) };
}

async function main() {
  const { values } = (await import('node:util')).parseArgs({
    options: {
      cenarios: { type: 'string' }, recursos: { type: 'string' }, baseline: { type: 'string' },
      reports: { type: 'string', default: 'reports' }, commit: { type: 'string', default: 'desconhecido' },
      'atualizar-baseline': { type: 'boolean', default: false },
      primeira: { type: 'string' }, // estado da 1a rodada; se existe, esta e a 2a
    },
  });
  const dir = fileURLToPath(new URL('.', import.meta.url));
  const limites = JSON.parse(await readFile(join(dir, 'limites.json'), 'utf8'));
  const medido = {
    cenarios: JSON.parse(await readFile(values.cenarios, 'utf8')),
    recursos: parseRecursos(await readFile(values.recursos, 'utf8')),
  };
  const dataHora = new Date();
  if (values['atualizar-baseline']) {
    const resultado = comparar({ medido, baseline: { cenarios: {} }, limites, memLimiteMb: limites.memLimiteMb });
    // sem baseline de comparacao, so restam violacoes absolutas: 5xx, erros e ram-limite
    if (resultado.falhos.length || resultado.violacoes.length) {
      console.error('Medicao com cenario falho, erros, 5xx ou RAM acima do limite: baseline NAO atualizado.');
      process.exit(1);
    }
    await writeFile(resolve(values.baseline), JSON.stringify({ ...medido, commit: values.commit, dataHora: dataHora.toISOString() }, null, 2) + '\n');
    console.log(`Baseline atualizado: ${values.baseline}`);
    return;
  }
  let baseline;
  try { baseline = await lerBaseline(values.baseline); } catch (e) {
    if (e instanceof BaselineAusenteError || e instanceof BaselineInvalidoError) {
      console.error(`${e.message}\nRode com --atualizar-baseline (decisao do usuario) para criar/refazer.`);
      process.exit(2);
    }
    throw e;
  }
  let resultado = comparar({ medido, baseline, limites, memLimiteMb: limites.memLimiteMb });
  if (values.primeira) {
    let anterior;
    try { anterior = JSON.parse(await readFile(values.primeira, 'utf8')); } catch (e) {
      if (e.code !== 'ENOENT') throw e;
    }
    if (anterior) resultado = confirmar(anterior, resultado);
    else if (precisaConfirmar(resultado)) {
      resultado.pendente = true;
      await writeFile(values.primeira, JSON.stringify(resultado));
    }
  }
  const rel = gerarRelatorio({ resultado, medido, baseline, commit: values.commit, dataHora });
  const nome = await gravarRelatorio(values.reports, dataHora, rel);
  console.log(rel.md);
  console.log(`Relatorio: ${values.reports}/${nome}.md`);
  process.exit(resultado.ok ? 0 : resultado.pendente ? EXIT_CONFIRMAR : 1);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) await main();
