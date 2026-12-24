import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

const arquivo = (caminho: string) =>
  readFileSync(resolve(__dirname, '../..', caminho))
const texto = (caminho: string) => arquivo(caminho).toString('utf8')

/** Largura e altura do cabeçalho IHDR. */
function dimensoes(caminho: string) {
  const png = arquivo(caminho)
  expect(png.subarray(1, 4).toString()).toBe('PNG')
  return [png.readUInt32BE(16), png.readUInt32BE(20)]
}

type Manifest = {
  name: string
  short_name?: string
  start_url: string
  display: string
  icons: { src: string; sizes: string; type: string; purpose?: string }[]
}

const manifest = () => JSON.parse(texto('public/manifest.webmanifest')) as Manifest
const html = () => new DOMParser().parseFromString(texto('index.html'), 'text/html')

describe('app instalável', () => {
  it('deveDeclararNomeUrlInicialEStandalone', () => {
    expect(manifest()).toMatchObject({ display: 'standalone', start_url: '/' })
    expect(manifest().name).toBeTruthy()
  })

  it('deveOferecerIcones192e512EUmMaskableComOTamanhoDeclarado', () => {
    const { icons } = manifest()
    expect(icons.map((i) => i.sizes)).toEqual(expect.arrayContaining(['192x192', '512x512']))
    expect(icons.some((i) => i.purpose?.includes('maskable'))).toBe(true)
    for (const icone of icons) {
      expect(icone.type).toBe('image/png')
      expect(dimensoes(`public${icone.src.replace(/^\.?\/?/, '/')}`).join('x')).toBe(icone.sizes)
    }
  })

  it('deveLigarManifestIconeDoIosEThemeColorNoHtml', () => {
    const doc = html()
    expect(doc.querySelector('link[rel="manifest"]')?.getAttribute('href')).toBe('/manifest.webmanifest')
    expect(doc.querySelector('link[rel="apple-touch-icon"]')?.getAttribute('href')).toBe('/apple-touch-icon.png')
    expect(doc.querySelector('meta[name="theme-color"]')?.getAttribute('content')).toMatch(/^#/)
    expect(dimensoes('public/apple-touch-icon.png')).toEqual([180, 180])
  })

  it('naoDeveTerScriptInline', () => {
    for (const script of html().querySelectorAll('script')) {
      expect(script.getAttribute('src')).toBeTruthy()
    }
  })

  it('deveServirOManifestComMimeProprioSemCacheEComCsp', () => {
    const bloco = texto('nginx.conf').match(/location = \/manifest\.webmanifest \{(?:[^{}]|\{[^}]*\})*\}/)?.[0]
    expect(bloco).toContain('default_type application/manifest+json;')
    expect(bloco).toContain('add_header Cache-Control "no-cache" always;')
    expect(bloco).toContain('add_header Content-Security-Policy $csp always;')
  })

  it('naoDeveDarCacheLongoAoSwNemAoManifest', () => {
    const nginx = texto('nginx.conf')
    // sw.js, manifest e ícones caem no `location /` (no-cache); só /assets/ é imutável.
    expect(nginx).toMatch(/location \/ \{[^}]*Cache-Control "no-cache"/)
    expect(nginx.match(/immutable/g)).toHaveLength(1)
    expect(nginx).not.toMatch(/location[^{]*(sw\.js|webmanifest)[^{]*\{[^}]*max-age/)
  })
})
