import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { clearAccessToken, setAccessToken } from '../session/tokenStore'
import { ApiError } from './authApi'
import { reenviarVerificacao } from './meApi'

function responder(status: number, corpo: unknown) {
  return new Response(typeof corpo === 'string' ? corpo : JSON.stringify(corpo), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

const fetchMock = vi.fn<typeof fetch>()

describe('meApi.reenviarVerificacao', () => {
  beforeEach(() => {
    clearAccessToken()
    setAccessToken('access-1')
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('202 sem corpo resolve e envia POST em /me/email/verificacao', async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 202 }))

    await expect(reenviarVerificacao()).resolves.toBeUndefined()

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/me/email/verificacao')
    expect(init?.method).toBe('POST')
  })

  it('em 401 renova a sessão e refaz o pedido', async () => {
    fetchMock
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(responder(200, { accessToken: 'access-2' }))
      .mockResolvedValueOnce(new Response(null, { status: 202 }))

    await expect(reenviarVerificacao()).resolves.toBeUndefined()

    expect(fetchMock.mock.calls[1][0]).toBe('/auth/refresh')
    expect(fetchMock.mock.calls[2][0]).toBe('/me/email/verificacao')
  })

  it.each([
    [400, 'Dados inválidos'],
    [404, 'Não encontrado'],
    [409, 'Conflito'],
    [429, 'Muitas tentativas'],
    [500, 'Erro interno'],
  ])('propaga %i como ApiError', async (status, title) => {
    fetchMock.mockResolvedValue(responder(status, { title, detail: `${title}.` }))

    const erro = await reenviarVerificacao().catch((e: unknown) => e)

    expect(erro).toBeInstanceOf(ApiError)
    expect(erro).toMatchObject({ status, title })
  })

  it('propaga timeout/falha de rede', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(reenviarVerificacao()).rejects.toThrow('Failed to fetch')
  })

  it('rejeita HTML do proxy com 200', async () => {
    fetchMock.mockResolvedValue(
      new Response('<!doctype html><div id="root"></div>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
    )

    await expect(reenviarVerificacao()).rejects.toThrow()
  })
})
