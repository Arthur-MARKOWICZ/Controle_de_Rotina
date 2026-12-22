import { readFileSync } from 'node:fs'
import { request as httpRequest, type IncomingHttpHeaders } from 'node:http'
import { resolve } from 'node:path'
import { gunzipSync } from 'node:zlib'

import { expect, test } from '@playwright/test'

type Resposta = { status: number; headers: IncomingHttpHeaders; corpo: Buffer }

/** node:http em vez do cliente do Playwright: não manda Accept-Encoding sozinho nem descomprime. */
function pedir(
  url: string,
  { method = 'GET', headers = {}, body }: { method?: string; headers?: Record<string, string>; body?: unknown } = {},
): Promise<Resposta> {
  const base = process.env.E2E_BASE_URL ?? 'http://localhost:9080'
  return new Promise((ok, erro) => {
    const req = httpRequest(new URL(url, base), { method, headers }, (res) => {
      const partes: Buffer[] = []
      res.on('data', (p: Buffer) => partes.push(p))
      res.on('end', () => ok({ status: res.statusCode ?? 0, headers: res.headers, corpo: Buffer.concat(partes) }))
    })
    req.on('error', erro)
    req.end(body ? JSON.stringify(body) : undefined)
  })
}

const GZIP = { 'Accept-Encoding': 'gzip' }
const JSON_ACCEPT = { Accept: 'application/json' }

/** Um path real do contrato por prefixo: prefixo novo entra sozinho. */
function caminhosPorPrefixo(): Map<string, string> {
  const contrato = JSON.parse(readFileSync(resolve(__dirname, '../../contract/openapi.json'), 'utf8'))
  const porPrefixo = new Map<string, string>()
  for (const caminho of Object.keys(contrato.paths).sort()) {
    const prefixo = `/${caminho.split('/')[1]}`
    if (!porPrefixo.has(prefixo)) {
      porPrefixo.set(prefixo, caminho.replace(/\{[^}]+\}/g, '00000000-0000-0000-0000-000000000000'))
    }
  }
  return porPrefixo
}

async function assetDoIndex(extensao: 'js' | 'css'): Promise<string> {
  const html = (await pedir('/')).corpo.toString()
  const asset = html.match(new RegExp(`/assets/[^"']+\\.${extensao}`))?.[0]
  expect(asset, `index.html sem asset .${extensao}`).toBeTruthy()
  return asset!
}

test('deve ter prefixos no contrato', () => {
  expect(caminhosPorPrefixo().size).toBeGreaterThan(5)
})

for (const [prefixo, caminho] of caminhosPorPrefixo()) {
  test(`deve encaminhar o prefixo ${prefixo} ao backend`, async () => {
    const r = await pedir(caminho, { headers: JSON_ACCEPT })
    const msg = `prefixo ${prefixo} (GET ${caminho}) não passou pelo proxy: status ${r.status}`

    expect(r.headers['content-type'] ?? '', msg).not.toContain('text/html')
    expect(r.corpo.toString().trimStart().startsWith('<'), msg).toBe(false)
    expect(r.status, msg).not.toBe(502)
  })
}

for (const extensao of ['js', 'css'] as const) {
  test(`deve comprimir o asset .${extensao} quando o cliente aceita gzip`, async () => {
    const asset = await assetDoIndex(extensao)

    const comprimido = await pedir(asset, { headers: GZIP })
    const puro = await pedir(asset)

    expect(comprimido.headers['content-encoding']).toBe('gzip')
    expect(comprimido.headers['vary']).toContain('Accept-Encoding')
    expect(puro.headers['content-encoding']).toBeUndefined()
    expect(gunzipSync(comprimido.corpo).equals(puro.corpo)).toBe(true)
  })
}

test('deve comprimir SVG', async () => {
  const r = await pedir('/favicon.svg', { headers: GZIP })

  expect(r.status).toBe(200)
  expect(r.headers['content-encoding']).toBe('gzip')
})

test('deve comprimir JSON da API sem permitir cache', async () => {
  const email = `e2e-http-${Date.now()}@example.com`
  const senha = 'Senha@e2e-1234'
  const json = { 'Content-Type': 'application/json', ...JSON_ACCEPT }
  const cadastro = await pedir('/usuarios', { method: 'POST', headers: json, body: { nome: 'E2E', email, senha } })
  expect(cadastro.status).toBe(201)
  const login = await pedir('/auth/login', { method: 'POST', headers: json, body: { email, senha, lembrar: false } })
  expect(login.status).toBe(200)
  const { accessToken } = JSON.parse(login.corpo.toString())

  const r = await pedir('/me', { headers: { ...JSON_ACCEPT, ...GZIP, Authorization: `Bearer ${accessToken}` } })

  expect(r.status).toBe(200)
  expect(r.headers['content-encoding']).toBe('gzip')
  expect(r.headers['cache-control']).toContain('no-store')
})

test('deve cachear asset com hash como imutável', async () => {
  const r = await pedir(await assetDoIndex('js'))

  expect(r.status).toBe(200)
  expect(r.headers['cache-control']).toContain('immutable')
  expect(r.headers['cache-control']).toContain('max-age=31536000')
})

test('deve responder 404 sem immutable e sem o HTML da SPA para asset inexistente', async () => {
  const r = await pedir('/assets/nao-existe-abc123.js')

  expect(r.status).toBe(404)
  expect(r.headers['cache-control'] ?? '').not.toContain('immutable')
  expect(r.corpo.toString()).not.toContain('id="root"')
})

for (const rota of ['/', '/plano', '/tarefas', '/capacidade', '/historico']) {
  test(`deve entregar o HTML de ${rota} com no-cache e CSP em bloqueio`, async () => {
    const r = await pedir(rota, { headers: { Accept: 'text/html' } })

    expect(r.status).toBe(200)
    expect(r.headers['content-type']).toContain('text/html')
    expect(r.headers['cache-control']).toBe('no-cache')
    expect(r.headers['content-security-policy']).toContain("script-src 'self'")
    expect(r.headers['content-security-policy-report-only']).toBeUndefined()
  })
}

test('deve responder 401 em JSON com no-store quando não há token', async () => {
  const r = await pedir('/me', { headers: JSON_ACCEPT })

  expect(r.status).toBe(401)
  expect(r.headers['content-type']).toContain('json')
  expect(r.headers['cache-control']).toContain('no-store')
  expect(JSON.parse(r.corpo.toString()).status).toBe(401)
})
