import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { gravarRelatorio, parseRecursos } from './comparar.mjs';

const rel = { md: '# x', json: { ok: true } };

test('deveGravarDoisRelatoriosDistintosNoMesmoDia', async () => {
  const dir = join(mkdtempSync(join(tmpdir(), 'bench-')), 'reports');
  await gravarRelatorio(dir, new Date('2026-12-22T15:04:05Z'), rel);
  await gravarRelatorio(dir, new Date('2026-12-22T18:30:00Z'), rel);
  const arquivos = readdirSync(dir).sort();
  assert.equal(arquivos.length, 4);
  assert.equal(arquivos.filter((a) => a.endsWith('.md')).length, 2);
  assert.equal(arquivos.filter((a) => a.endsWith('.json')).length, 2);
});

test('deveParsearAmostrasDoDockerStats', () => {
  const r = parseRecursos('412.5MiB / 1GiB,35.0%\n1GiB / 1GiB,5.0%\n\nlixo\n');
  assert.equal(r.ramPicoMb, 1024);
  assert.equal(r.cpuMedia, 20);
  assert.equal(r.cpuPico, 35);
});

test('deveLancarErroQuandoCSVDeRecursosVazio', () => {
  assert.throws(() => parseRecursos('\n'), /nenhuma amostra/);
});
