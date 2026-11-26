import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

/** /integracoes é só API (as telas ficam em /perfil/integracoes). */
describe('proxy /integracoes', () => {
  const root = resolve(__dirname, '../..')

  it('vite.config.ts lista /integracoes entre os prefixos só-API', () => {
    const vite = readFileSync(resolve(root, 'vite.config.ts'), 'utf8')
    const prefixes = vite.match(/const API_PROXY_PREFIXES = \[([\s\S]*?)\]/)?.[1] ?? ''

    expect(prefixes).toContain("'/integracoes'")
  })

  it('nginx.conf encaminha /integracoes ao backend sem engolir os 502/503 da API', () => {
    const nginx = readFileSync(resolve(root, 'nginx.conf'), 'utf8')
    const bloco = nginx.match(/location \^~ \/integracoes \{[\s\S]*?\n    \}/)?.[0]

    expect(bloco).toBeDefined()
    expect(bloco).toContain('proxy_pass http://backend_api')
    expect(bloco).toContain('proxy_intercept_errors off')
    expect(bloco).not.toContain('try_files')
  })

  it('API_PROXY.md documenta /integracoes', () => {
    const doc = readFileSync(resolve(root, 'API_PROXY.md'), 'utf8')
    expect(doc).toMatch(/\| `\/integracoes`/)
  })
})
