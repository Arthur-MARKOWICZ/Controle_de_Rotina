import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it, vi } from 'vitest'

const codigo = () => readFileSync(resolve(__dirname, '../../public/sw.js'), 'utf8')

type Handler = (event: unknown) => void

/** Executa o sw.js com um `self` falso; `caches` e `fetch` são espiões. */
function carregarSw(janelas: { focus: ReturnType<typeof vi.fn> }[] = []) {
  const listeners = new Map<string, Handler>()
  const self = {
    addEventListener: (tipo: string, fn: Handler) => listeners.set(tipo, fn),
    skipWaiting: vi.fn().mockResolvedValue(undefined),
    clients: {
      claim: vi.fn().mockResolvedValue(undefined),
      matchAll: vi.fn().mockResolvedValue(janelas),
      openWindow: vi.fn().mockResolvedValue(null),
    },
    registration: {},
    location: { origin: 'https://app.test' },
  }
  const caches = { open: vi.fn(), match: vi.fn(), keys: vi.fn() }
  const fetch = vi.fn()
  new Function('self', 'clients', 'caches', 'fetch', codigo())(self, self.clients, caches, fetch)

  async function disparar(tipo: string, extra: object = {}) {
    const pendentes: unknown[] = []
    listeners.get(tipo)!({ waitUntil: (p: unknown) => pendentes.push(p), ...extra })
    await Promise.all(pendentes)
    return pendentes.length
  }

  return { self, listeners, caches, fetch, disparar }
}

const toque = () => ({ notification: { close: vi.fn(), data: { url: '/plano' } } })

describe('public/sw.js', () => {
  it('deveAssumirSemEsperarNaInstalacao', async () => {
    const sw = carregarSw()
    await sw.disparar('install')
    expect(sw.self.skipWaiting).toHaveBeenCalled()
  })

  it('deveControlarAsJanelasAbertasNaAtivacao', async () => {
    const sw = carregarSw()
    expect(await sw.disparar('activate')).toBe(1)
    expect(sw.self.clients.claim).toHaveBeenCalled()
  })

  it('deveFocarAJanelaExistenteAoTocarNoAviso', async () => {
    const janela = { focus: vi.fn().mockResolvedValue(undefined) }
    const sw = carregarSw([janela])
    await sw.disparar('notificationclick', toque())
    expect(janela.focus).toHaveBeenCalled()
    expect(sw.self.clients.openWindow).not.toHaveBeenCalled()
  })

  it('deveAbrirOPlanoQuandoNaoHaJanela', async () => {
    const sw = carregarSw([])
    await sw.disparar('notificationclick', toque())
    expect(sw.self.clients.openWindow).toHaveBeenCalledWith('/plano')
  })

  it('deveFecharANotificacaoTocada', async () => {
    const sw = carregarSw()
    const evento = toque()
    await sw.disparar('notificationclick', evento)
    expect(evento.notification.close).toHaveBeenCalled()
  })

  it('naoDeveInterceptarRequisicoes', () => {
    const sw = carregarSw()
    expect([...sw.listeners.keys()].sort()).toEqual(['activate', 'install', 'notificationclick'])
    expect(codigo()).not.toMatch(/onfetch|importScripts/)
  })

  it('naoDeveUsarCacheApiNemFetch', async () => {
    const sw = carregarSw()
    await sw.disparar('install')
    await sw.disparar('activate')
    await sw.disparar('notificationclick', toque())
    for (const fn of [...Object.values(sw.caches), sw.fetch]) expect(fn).not.toHaveBeenCalled()
    expect(codigo()).not.toMatch(/\bcaches\s*[.[]/)
  })
})
