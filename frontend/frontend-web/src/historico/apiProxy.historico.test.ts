import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

/**
 * Proxy de `/historico/*` (Vite + Nginx + doc). O path exato é da SPA; só os subpaths são da API.
 * Os caminhos vêm do código dos clientes: um endpoint novo sem proxy quebra aqui.
 */
describe('proxy /historico', () => {
  const root = resolve(__dirname, '../..')
  const ler = (arquivo: string) => readFileSync(resolve(root, arquivo), 'utf8')

  const caminhosDe = (arquivo: string) => [...new Set(ler(arquivo).match(/\/historico\/[a-z/-]+/g))].sort()
  const caminhosHistorico = caminhosDe('src/historico/api/historicoApi.ts')
  const caminhosMarco = caminhosDe('src/marco/api/marcoApi.ts')
  const caminhos = [...caminhosHistorico, ...caminhosMarco]

  const prefixosVite = [
    ...(ler('vite.config.ts').match(/const API_PROXY_PREFIXES = \[([\s\S]*?)\] as const/)?.[1] ?? '').matchAll(
      /^\s*'([^']+)'/gm,
    ),
  ].map(([, prefixo]) => prefixo)

  it('encontra os caminhos usados pelos clientes', () => {
    expect(caminhosHistorico).toEqual([
      '/historico/calibracao',
      '/historico/dia',
      '/historico/semana',
      '/historico/semana/dias',
    ])
    expect(caminhosMarco).toEqual(['/historico/marcos', '/historico/semanas-cumpridas'])
  })

  it.each(caminhos)('vite encaminha %s', (caminho) => {
    expect(prefixosVite.some((prefixo) => caminho === prefixo || caminho.startsWith(`${prefixo}/`))).toBe(true)
  })

  it('vite não encaminha /historico exato, que é a tela', () => {
    expect(prefixosVite.length).toBeGreaterThan(0)
    expect(prefixosVite).not.toContain('/historico')
    expect(ler('vite.config.ts')).not.toMatch(/['"]\/historico['"]/)
  })

  it('nginx encaminha /historico/ ao backend', () => {
    const bloco = ler('nginx.conf').match(/location \^~ \/historico\/ \{[\s\S]*?\n {4}\}/)?.[0]

    expect(bloco).toContain('proxy_pass http://backend_api')
  })

  it('nginx devolve a SPA em /historico exato', () => {
    const bloco = ler('nginx.conf').match(/location = \/historico \{[\s\S]*?\n {4}\}/)?.[0]

    expect(bloco).toContain('try_files /index.html')
    expect(bloco).not.toContain('proxy_pass')
  })

  it.each(caminhos)('API_PROXY.md lista %s nas duas tabelas', (caminho) => {
    const linhas = ler('API_PROXY.md')
      .split('\n')
      .filter((linha) => linha.startsWith('| `/historico/'))

    expect(linhas).toHaveLength(2)
    for (const linha of linhas) {
      expect(linha).toContain(`\`${caminho}\``)
    }
  })
})
