import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

/** O feed é só API, sob o path /calendario que também é rota SPA. */
describe('proxy /calendario/feed', () => {
  const root = resolve(__dirname, '../..')
  const ler = (arquivo: string) => readFileSync(resolve(root, arquivo), 'utf8')
  const bloco = () => ler('nginx.conf').match(/location \^~ \/calendario\/feed \{[\s\S]*?\n {4}\}/)?.[0]

  it('nginx.conf encaminha /calendario/feed ao backend sem fallback para a SPA', () => {
    expect(bloco()).toBeDefined()
    expect(bloco()).toContain('proxy_pass http://backend_api')
    expect(bloco()).not.toContain('try_files')
    expect(bloco()).not.toContain('return 418')
  })

  it('não grava o token da URL no access log', () => {
    expect(bloco()).toContain('access_log off;')
  })

  it('não sai do location em erro do upstream, que logaria o token', () => {
    expect(bloco()).not.toMatch(/^\s*error_page/m)
    expect(bloco()).not.toMatch(/^\s*proxy_intercept_errors/m)
    expect(bloco()).toContain('error_log /var/log/nginx/error.log crit;')
  })

  it('o Nginx da VPS não grava o token nos logs', () => {
    const vps = ler('../../infra/nginx/controle-rotina.https.conf.template')
    const [http, https] = vps.split(/^server \{/m).slice(1)
    const feed = https.match(/location \^~ \/calendario\/feed \{[\s\S]*?\n {4}\}/)?.[0]

    expect(http).toContain('access_log off;')
    expect(feed).toContain('access_log off;')
    expect(feed).toMatch(/error_log \S+ crit;/)
    expect(feed).toContain('proxy_pass http://127.0.0.1:9080;')
    expect(feed).not.toContain('error_page')
  })

  it('limita a taxa por IP em zona própria de 30 r/m com burst 10', () => {
    const zona = bloco()?.match(/limit_req zone=(\w+) burst=10/)?.[1]

    expect(zona).toBeDefined()
    expect(zona).not.toMatch(/^auth_/)
    expect(ler('nginx.conf')).toContain(`limit_req_zone $binary_remote_addr zone=${zona}:10m rate=30r/m;`)
  })

  it('mantém a tela /calendario servida pela SPA', () => {
    expect(ler('nginx.conf')).toMatch(/location = \/calendario \{[\s\S]*?try_files \/index\.html/)
  })

  it('o Vite cobre o feed pelo prefixo /calendario', () => {
    expect(ler('vite.config.ts')).toContain("'/calendario': spaApiSharedProxy")
  })

  it('API_PROXY.md documenta /calendario/feed', () => {
    expect(ler('API_PROXY.md')).toContain('/calendario/feed')
  })
})
