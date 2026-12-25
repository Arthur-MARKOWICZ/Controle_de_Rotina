// Checagens estáticas da change readme-ambiente-local: node --test infra/ambiente-local/*.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const ler = (caminho) => readFileSync(new URL(`../../${caminho}`, import.meta.url), 'utf8');
// Inclui chaves comentadas (# CHAVE=), que também são documentação de variável.
const chaves = (caminho) => [...ler(caminho).matchAll(/^#?\s*([A-Z][A-Z0-9_]+)=/gm)].map((m) => m[1]);

test('deveRepassarIntegracoesAoBackendComPadraoVazioNoComposeLocal', () => {
  const backend = ler('docker-compose.yml').split(/^ {2}backend:$/m)[1].split(/^ {2}\S.*:$/m)[0];
  const integracoes = chaves('.env.example').filter((c) =>
    /^(APP_(GITHUB|GOOGLE|SLACK|NOTION)_\w+|RESEND_API_KEY|MAIL_FROM|APP_BASE_URL)$/.test(c));
  assert.ok(integracoes.length > 0, 'nenhuma variável de integração em .env.example');

  const faltando = integracoes.filter((c) => !new RegExp(`^\\s+${c}: \\$\\{${c}:-\\}\\s*$`, 'm').test(backend));

  assert.deepEqual(faltando, []);
});

for (const [exemplo, documentos] of [
  ['.env.example', ['README.md']],
  ['mcp/.env.example', ['README.md', 'mcp/README.md']],
  ['mobile/.env.example', ['README.md', 'mobile/README.md']],
]) {
  test(`deveDocumentarTodaChaveDe ${exemplo}`, () => {
    const texto = documentos.map(ler).join('\n');
    const todas = chaves(exemplo);
    assert.ok(todas.length > 0, `${exemplo} sem chaves`);

    const faltando = todas.filter((c) => !new RegExp(`\\b${c}\\b`).test(texto));

    assert.deepEqual(faltando, []);
  });
}

test('naoDeveHaverComandoDockerComposeLocalSemNomearOArquivo', () => {
  const comando = /docker[ -]compose\s+(?=-|\.\.\.|(up|down|ps|logs|config|build|exec|run|stop|start|restart|pull)\b)/g;
  const nomeiaArquivo = /^-f\s+(\S*\/)?docker-compose\.yml\b/;
  const semArquivo = ['README.md', 'frontend/frontend-web/README.md', 'frontend/frontend-web/API_PROXY.md', 'mobile/README.md']
    .flatMap((doc) => ler(doc).split('\n').flatMap((linha, i) =>
      // Linha que cita compose.yaml fala do arquivo de produção (aviso ou caminho do CI).
      !linha.includes('compose.yaml') &&
      [...linha.matchAll(comando)].some((m) => !nomeiaArquivo.test(linha.slice(m.index + m[0].length)))
        ? [`${doc}:${i + 1}: ${linha.trim()}`]
        : []));

  assert.deepEqual(semArquivo, []);
});

for (const [stack, diretorio, comando] of [
  ['backend', /\bbackend\b/, /(mvn|mvnw) (test|verify)\b/],
  ['web', /frontend\/frontend-web\b/, /npm (run )?test\b/],
  ['MCP', /\bmcp\b/, /pnpm (run )?test\b/],
  ['mobile', /\bmobile\b/, /gradlew .*:shared:jvmTest\b/],
  ['E2E', /\be2e\b/, /(npm (run )?test|playwright test)\b/],
]) {
  test(`deveCitarNoReadmeOComandoDeTesteDe ${stack}`, () => {
    const blocos = [...ler('README.md').matchAll(/```[a-z]*\n([\s\S]*?)```/g)].map((m) => m[1]);

    // Diretório (cd) e comando no mesmo bloco de código, para copiar e colar.
    const achou = blocos.some((b) => new RegExp(`cd \\S*${diretorio.source}`).test(b) && comando.test(b));

    assert.ok(achou, `README.md sem bloco com "cd" e o comando de teste de ${stack}`);
  });
}
