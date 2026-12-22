import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync, readFileSync, existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import {
  comparar,
  confirmar,
  precisaConfirmar,
  lerBaseline,
  gerarRelatorio,
  nomeRelatorio,
  BaselineAusenteError,
  BaselineInvalidoError,
} from './comparar.mjs';

const limites = { p95PioraMaxPct: 30, p95PisoMs: 3, rpsQuedaMaxPct: 25, ramMaxPctDoLimite: 85, ramPioraMaxPct: 30 };
const MEM_LIMITE_MB = 1024;

const cenario = (o = {}) => ({ p50: 40, p95: 100, p99: 150, rps: 100, total: 1000, req5xx: 0, erros: 0, ...o });
const recursos = (o = {}) => ({ ramPicoMb: 400, cpuMedia: 50, cpuPico: 90, ...o });
const baseline = () => ({ cenarios: { planos: cenario(), calendario: cenario() }, recursos: recursos() });
const medicao = ({ planos, recursos: r } = {}) => ({
  cenarios: { planos: cenario(planos), calendario: cenario() },
  recursos: recursos(r),
});
const rodar = (medido, base = baseline(), memLimiteMb = MEM_LIMITE_MB) =>
  comparar({ medido, baseline: base, limites, memLimiteMb });

const tmpArquivo = (conteudo) => {
  const caminho = join(mkdtempSync(join(tmpdir(), 'bench-')), 'baseline.json');
  if (conteudo !== undefined) writeFileSync(caminho, conteudo);
  return caminho;
};
const perto = (a, b) => assert.ok(Math.abs(a - b) < 1e-6, `${a} != ${b}`);

// ---------- feliz ----------

test('devePassarQuandoTodasMetricasDentroDaTolerancia', () => {
  const r = rodar(medicao({ planos: { p95: 125, rps: 80 } }));
  assert.equal(r.ok, true);
  assert.deepEqual(r.violacoes, []);
  assert.deepEqual(r.semBaseline, []);
  assert.deepEqual(r.falhos, []);
});

test('deveGerarRelatorioComViolacaoECommit', async () => {
  const medido = medicao({ planos: { p95: 131 } });
  const base = baseline();
  const resultado = rodar(medido, base);
  const dataHora = new Date('2026-12-22T15:04:05Z');
  const { md, json } = gerarRelatorio({ resultado, medido, baseline: base, commit: 'abc1234', dataHora });

  assert.equal(typeof md, 'string');
  assert.match(md, /abc1234/);
  assert.match(md, /planos/);
  assert.match(md, /calendario/);
  assert.match(md, /p95/);
  assert.match(md, /131/);
  assert.equal(json.ok, false);
  assert.equal(json.commit, 'abc1234');
  assert.ok(json.dataHora);
  assert.equal(json.violacoes.length, 1);
  assert.equal(json.violacoes[0].cenario, 'planos');
  assert.equal(json.violacoes[0].metrica, 'p95');
});

test('deveNomearRelatorioEmHorarioBRTFixo', () => {
  assert.equal(nomeRelatorio(new Date('2026-12-22T15:04:05Z')), 'benchmark-2026-12-22-120405');
});

// ---------- anomalia ----------

test('naoDeveViolarQuandoTudoMelhora', () => {
  const r = rodar(medicao({ planos: { p95: 50, p50: 20, p99: 70, rps: 300 }, recursos: { ramPicoMb: 200 } }));
  assert.equal(r.ok, true);
  assert.deepEqual(r.violacoes, []);
});

test('naoDeveViolarQuandoP95ExatamenteNoLimite', () => {
  const r = rodar(medicao({ planos: { p95: 130 } }));
  assert.equal(r.ok, true);
  assert.deepEqual(r.violacoes, []);
});

test('naoDeveViolarQuandoRpsExatamenteNoLimite', () => {
  const r = rodar(medicao({ planos: { rps: 75 } }));
  assert.equal(r.ok, true);
  assert.deepEqual(r.violacoes, []);
});

test('naoDeveViolarQuandoRamExatamente85PorCentoDoLimite', () => {
  const base = { ...baseline(), recursos: recursos({ ramPicoMb: 800 }) };
  const r = rodar(medicao({ recursos: { ramPicoMb: 850 } }), base, 1000);
  assert.equal(r.violacoes.filter((v) => v.metrica === 'ram-limite').length, 0);
});

test('deveMarcarCenarioComTotalZeroComoFalhoSemUsarMetricasBoas', () => {
  const r = rodar(medicao({ planos: { total: 0, p95: 0, p50: 0, p99: 0, rps: 0 } }));
  assert.equal(r.ok, false);
  assert.deepEqual(r.falhos, ['planos']);
  // metricas zeradas nao podem aparecer como "boas": falho nao vira violacao de p95 nem passa em silencio
  assert.equal(r.violacoes.filter((v) => v.cenario === 'planos' && v.metrica === 'p95').length, 0);
});

test('deveReportarCenarioNovoComoSemBaselineEFalhar', () => {
  const medido = medicao();
  medido.cenarios.habitos = cenario();
  const r = rodar(medido);
  assert.equal(r.ok, false);
  assert.deepEqual(r.semBaseline, ['habitos']);
  assert.deepEqual(r.falhos, []);
});

test('deveGerarNomesDistintosParaMesmoDiaComHorasDiferentes', () => {
  const a = nomeRelatorio(new Date('2026-12-22T15:04:05Z'));
  const b = nomeRelatorio(new Date('2026-12-22T18:30:00Z'));
  assert.notEqual(a, b);
  assert.match(a, /^benchmark-2026-12-22-/);
  assert.match(b, /^benchmark-2026-12-22-/);
});

test('deveUsarDiaAnteriorEmBRTQuandoUTCJaVirouMeiaNoite', () => {
  assert.equal(nomeRelatorio(new Date('2026-12-22T02:30:00Z')), 'benchmark-2026-12-21-233000');
});

test('naoDeveModificarBaselineQuandoJSONMalformado', async () => {
  const conteudo = '{ "cenarios": ';
  const caminho = tmpArquivo(conteudo);
  await assert.rejects(async () => lerBaseline(caminho), BaselineInvalidoError);
  assert.equal(readFileSync(caminho, 'utf8'), conteudo);
});

test('naoDeveCriarBaselineQuandoArquivoAusente', async () => {
  const caminho = tmpArquivo();
  await assert.rejects(async () => lerBaseline(caminho), BaselineAusenteError);
  assert.equal(existsSync(caminho), false);
});

test('deveLerBaselineValidoSemAlterarArquivo', async () => {
  const conteudo = JSON.stringify(baseline());
  const caminho = tmpArquivo(conteudo);
  const lido = await lerBaseline(caminho);
  assert.deepEqual(lido, baseline());
  assert.equal(readFileSync(caminho, 'utf8'), conteudo);
});

// ---------- erro esperado ----------

test('deveViolarQuandoP95PioraMais30Porcento', () => {
  const r = rodar(medicao({ planos: { p95: 131 } }));
  assert.equal(r.ok, false);
  assert.equal(r.violacoes.length, 1);
  const v = r.violacoes[0];
  assert.equal(v.cenario, 'planos');
  assert.equal(v.metrica, 'p95');
  assert.equal(v.medido, 131);
  assert.equal(v.baseline, 100);
  perto(Math.abs(v.percentual), 31);
  assert.equal(v.limite, 30);
});

test('deveViolarQuandoRpsCaiMais25Porcento', () => {
  const r = rodar(medicao({ planos: { rps: 74 } }));
  assert.equal(r.ok, false);
  assert.equal(r.violacoes.length, 1);
  const v = r.violacoes[0];
  assert.equal(v.cenario, 'planos');
  assert.equal(v.metrica, 'rps');
  assert.equal(v.medido, 74);
  assert.equal(v.baseline, 100);
  perto(Math.abs(v.percentual), 26);
  assert.equal(v.limite, 25);
});

test('deveViolarPor5xxMesmoComLatenciaOtima', () => {
  const r = rodar(medicao({ planos: { req5xx: 1, p95: 10, rps: 500 } }));
  assert.equal(r.ok, false);
  const v = r.violacoes.find((x) => x.metrica === '5xx');
  assert.ok(v, 'esperava violacao 5xx');
  assert.equal(v.cenario, 'planos');
  assert.equal(v.medido, 1);
  assert.equal(r.violacoes.length, 1);
});

test('deveViolarRamLimiteQuandoPicoPassaDe85PorCentoDoMemLimit', () => {
  // 900 MB > 85% de 1024 (870,4)
  const r = rodar(medicao({ recursos: { ramPicoMb: 900 } }));
  assert.equal(r.ok, false);
  const v = r.violacoes.find((x) => x.metrica === 'ram-limite');
  assert.ok(v, 'esperava violacao ram-limite');
  assert.equal(v.medido, 900);
  assert.equal(v.limite, 85);
});

test('deveViolarRamQuandoPicoPassa30PorCentoDoBaseline', () => {
  // 400 -> 524 (+31%), abaixo de 85% de 1024
  const r = rodar(medicao({ recursos: { ramPicoMb: 524 } }));
  assert.equal(r.ok, false);
  assert.equal(r.violacoes.filter((x) => x.metrica === 'ram-limite').length, 0);
  const v = r.violacoes.find((x) => x.metrica === 'ram');
  assert.ok(v, 'esperava violacao ram');
  assert.equal(v.medido, 524);
  assert.equal(v.baseline, 400);
  perto(Math.abs(v.percentual), 31);
  assert.equal(v.limite, 30);
});

test('deveLancarBaselineAusenteErrorQuandoArquivoNaoExiste', async () => {
  const caminho = join(mkdtempSync(join(tmpdir(), 'bench-')), 'nao-existe.json');
  await assert.rejects(
    async () => lerBaseline(caminho),
    (e) => e instanceof BaselineAusenteError && e instanceof Error && e.name === 'BaselineAusenteError',
  );
});

test('deveLancarBaselineInvalidoErrorQuandoJSONMalformado', async () => {
  const caminho = tmpArquivo('isto nao e json');
  await assert.rejects(
    async () => lerBaseline(caminho),
    (e) => e instanceof BaselineInvalidoError && e instanceof Error && e.name === 'BaselineInvalidoError',
  );
});

test('deveLancarBaselineInvalidoErrorQuandoSemCenarios', async () => {
  const conteudo = JSON.stringify({ recursos: recursos() });
  const caminho = tmpArquivo(conteudo);
  await assert.rejects(
    async () => lerBaseline(caminho),
    (e) => e instanceof BaselineInvalidoError && e.name === 'BaselineInvalidoError',
  );
  assert.equal(readFileSync(caminho, 'utf8'), conteudo);
});

// ---------- erros 4xx/timeout, baseline invalido e recusa de atualizacao ----------

test('deveViolarPorErrosSem5xxMesmoComLatenciaOtima', () => {
  const r = rodar(medicao({ planos: { erros: 1, p95: 10, rps: 500 } }));
  assert.equal(r.ok, false);
  assert.deepEqual(r.violacoes, [{ cenario: 'planos', metrica: 'erros', medido: 0.001, baseline: 0, percentual: null, limite: 0 }]);
});

test('deveMostrarTaxaDeErroPequenaSemArredondarParaZeroNoRelatorio', () => {
  const medido = medicao({ planos: { erros: 1, total: 100000 } });
  const { md } = gerarRelatorio({ resultado: rodar(medido), medido, baseline: baseline(), commit: 'x', dataHora: new Date() });
  assert.match(md, /planos erros: taxa 0\.0010%/);
});

for (const [caso, estragar] of [
  ['P95Zero', (b) => { b.cenarios.planos.p95 = 0; }],
  ['P95Ausente', (b) => { delete b.cenarios.calendario.p95; }],
  ['RpsNegativo', (b) => { b.cenarios.planos.rps = -1; }],
  ['RpsTexto', (b) => { b.cenarios.planos.rps = '100'; }],
  ['CenarioNulo', (b) => { b.cenarios.planos = null; }],
  ['RamNula', (b) => { b.recursos.ramPicoMb = null; }],
  ['RecursosAusentes', (b) => { delete b.recursos; }],
]) {
  test(`deveLancarBaselineInvalidoErrorQuando${caso}`, async () => {
    const b = baseline();
    estragar(b);
    const caminho = tmpArquivo(JSON.stringify(b));
    await assert.rejects(async () => lerBaseline(caminho), BaselineInvalidoError);
    assert.equal(readFileSync(caminho, 'utf8'), JSON.stringify(b));
  });
}

// CLI real, sempre com arquivos temporarios: nunca o baseline do repo
const atualizar = ({ planos, ram = '400MiB' } = {}) => {
  const alvo = tmpArquivo('original');
  const cenarios = tmpArquivo(JSON.stringify({ planos: cenario(planos) }));
  const csv = tmpArquivo(`${ram} / 1GiB,10.0%\n`);
  const r = spawnSync(process.execPath, [fileURLToPath(new URL('./comparar.mjs', import.meta.url)),
    '--cenarios', cenarios, '--recursos', csv, '--baseline', alvo, '--atualizar-baseline'], { encoding: 'utf8' });
  return { status: r.status, stderr: r.stderr, conteudo: readFileSync(alvo, 'utf8') };
};

test('deveGravarBaselineTemporarioQuandoMedicaoLimpa', () => {
  const r = atualizar();
  assert.equal(r.status, 0, r.stderr);
  assert.equal(JSON.parse(r.conteudo).cenarios.planos.p95, 100);
});

for (const [caso, opcoes] of [
  ['Erros', { planos: { erros: 1 } }],
  ['CenarioFalho', { planos: { total: 0 } }],
  ['5xx', { planos: { req5xx: 1 } }],
  ['RamAcimaDe85PorCento', { ram: '900MiB' }],
]) {
  test(`naoDeveAtualizarBaselineQuando${caso}`, () => {
    const r = atualizar(opcoes);
    assert.equal(r.status, 1);
    assert.match(r.stderr, /baseline NAO atualizado/);
    assert.equal(r.conteudo, 'original');
  });
}

// ---------- piso de 3 ms no p95 ----------

const comP95 = (medidoP95, baseP95) => {
  const base = baseline();
  base.cenarios.planos.p95 = baseP95;
  return rodar(medicao({ planos: { p95: medidoP95 } }), base);
};

test('naoDeveViolarQuandoP95PioraMenosDe3msMesmoAcimaDe30Porcento', () => {
  assert.equal(comP95(8.9, 6).ok, true);
});

test('deveViolarQuandoP95PioraExatos3msEMaisDe30Porcento', () => {
  assert.deepEqual(comP95(9, 6).violacoes.map((v) => v.metrica), ['p95']);
});

test('naoDeveViolarQuandoP95PioraMaisDe3msMasAte30Porcento', () => {
  assert.equal(comP95(65, 50).ok, true);
});

test('naoDeveAplicarPisoAoRps', () => {
  const base = baseline();
  base.cenarios.planos.rps = 4;
  assert.deepEqual(rodar(medicao({ planos: { rps: 2 } }), base).violacoes.map((v) => v.metrica), ['rps']);
});

// ---------- confirmacao em 2a rodada ----------

const lenta = () => rodar(medicao({ planos: { p95: 131 } }));
const limpa = () => rodar(medicao());

test('deveBloquearViolacaoQueSeRepete', () => {
  const r = confirmar(lenta(), lenta());
  assert.equal(r.ok, false);
  assert.deepEqual(r.violacoes.map((v) => `${v.cenario} ${v.metrica}`), ['planos p95']);
  assert.deepEqual(r.naoRepetidas, []);
});

test('devePassarQuandoViolacaoNaoSeRepete', () => {
  const r = confirmar(lenta(), limpa());
  assert.equal(r.ok, true);
  assert.deepEqual(r.naoRepetidas, ['planos p95 (so na 1a)']);
});

test('naoDeveBloquearQuandoViolacoesDasRodadasSaoDiferentes', () => {
  const r = confirmar(lenta(), rodar(medicao({ planos: { rps: 74 } })));
  assert.equal(r.ok, true);
  assert.deepEqual(r.naoRepetidas, ['planos p95 (so na 1a)', 'planos rps (so na 2a)']);
});

test('deveBloquearErrosSurgidosSoNa2aRodada', () => {
  const r = confirmar(lenta(), rodar(medicao({ planos: { erros: 1 } })));
  assert.deepEqual(r.violacoes.map((v) => v.metrica), ['erros']);
  assert.equal(r.ok, false);
});

test('naoDevePedirConfirmacaoPara5xxErrosFalhoOuSemBaseline', () => {
  assert.equal(precisaConfirmar(lenta()), true);
  assert.equal(precisaConfirmar(limpa()), false);
  for (const planos of [{ req5xx: 1 }, { erros: 1 }, { total: 0 }]) {
    assert.equal(precisaConfirmar(rodar(medicao({ planos }))), false);
  }
  const novo = medicao();
  novo.cenarios.habitos = cenario();
  assert.equal(precisaConfirmar(rodar(novo)), false);
});

const cli = (planos, { base = JSON.stringify({ cenarios: { planos: cenario() }, recursos: recursos() }), dir } = {}) => {
  dir ??= mkdtempSync(join(tmpdir(), 'bench-'));
  const r = spawnSync(process.execPath, [fileURLToPath(new URL('./comparar.mjs', import.meta.url)),
    '--cenarios', tmpArquivo(JSON.stringify({ planos: cenario(planos) })), '--recursos', tmpArquivo('400MiB / 1GiB,10.0%\n'),
    '--baseline', tmpArquivo(base), '--reports', join(dir, 'reports'), '--primeira', join(dir, 'primeira.json')], { encoding: 'utf8' });
  return { status: r.status, stdout: r.stdout, dir };
};

test('deveSair10NaPrimeiraE1QuandoConfirmada', () => {
  const a = cli({ p95: 131 });
  assert.equal(a.status, 10);
  assert.match(a.stdout, /AGUARDANDO CONFIRMACAO/);
  const b = cli({ p95: 131 }, { dir: a.dir });
  assert.equal(b.status, 1);
  assert.match(b.stdout, /confirmadas[^]*planos p95/);
});

test('deveSair0NaSegundaQuandoNaoSeRepete', () => {
  const b = cli({}, { dir: cli({ p95: 131 }).dir });
  assert.equal(b.status, 0);
  assert.match(b.stdout, /planos p95 \(so na 1a\)/);
});

test('deveSair1DiretoEm5xxSemGravarEstado', () => {
  const r = cli({ req5xx: 1 });
  assert.equal(r.status, 1);
  assert.equal(existsSync(join(r.dir, 'primeira.json')), false);
});

test('deveSair2SemRepetirQuandoBaselineInvalido', () => {
  const r = cli({}, { base: 'lixo' });
  assert.equal(r.status, 2);
  assert.equal(existsSync(join(r.dir, 'primeira.json')), false);
});
