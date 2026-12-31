import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

/** /metas é só tela: nenhum prefixo do proxy pode capturá-la (o `/me` da API já a engoliu). */
describe('proxy e a tela /metas', () => {
  const root = resolve(__dirname, '../..')
  const ler = (arquivo: string) => readFileSync(resolve(root, arquivo), 'utf8')

  // Como o Vite: chave iniciada por ^ é regex; as demais casam por prefixo.
  const vite = ler('vite.config.ts')
  const chaves = [
    ...(vite.match(/const API_PROXY_PREFIXES = \[([\s\S]*?)\] as const/)?.[1] ?? '').matchAll(/^\s*'([^']+)',/gm),
    ...vite.matchAll(/^\s*'(\/[^']+)': spaApiSharedProxy/gm),
  ].map((m) => m[1].replace(/\\\\/g, '\\')) // o texto do arquivo traz a barra escapada
  const noVite = (url: string) =>
    chaves.some((chave) => (chave.startsWith('^') ? new RegExp(chave).test(url) : url.startsWith(chave)))

  const nginx = ler('nginx.conf')
  const noNginx = (caminho: string) =>
    [...nginx.matchAll(/^ {4}location (=|\^~|~)? ?(\/\S*|\^\S+) \{/gm)].some(([, tipo, alvo]) => {
      if (alvo === '/' || alvo === '/assets/') return false
      if (tipo === '~') return new RegExp(alvo).test(caminho)
      return tipo === '=' ? caminho === alvo : caminho.startsWith(alvo)
    })

  it.each(['/metas', '/metas/nova', '/metas/abc', '/metas/abc/editar', '/metas?visao=encerrados'])(
    'Vite e nginx entregam %s à SPA',
    (url) => {
      expect(noVite(url)).toBe(false)
      expect(noNginx(url.split('?')[0])).toBe(false)
    },
  )

  it.each(['/me', '/me/export', '/me?x=1', '/objetivos', '/objetivos/abc/itens'])(
    '%s continua indo para a API',
    (url) => {
      expect(noVite(url)).toBe(true)
      expect(noNginx(url.split('?')[0])).toBe(true)
    },
  )
})
