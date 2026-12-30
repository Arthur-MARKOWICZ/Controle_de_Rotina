import { afterEach, describe, expect, it, vi } from 'vitest'

import { ApiError, confirmarEmail } from './authApi'

function problema(status: number, title: string, detail: string) {
  return new Response(JSON.stringify({ title, detail }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

function responder(resposta: Response) {
  const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(resposta)
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

describe('authApi.confirmarEmail', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('204 resolve e envia o token por POST em /auth/email/confirmar', async () => {
    const fetchMock = responder(new Response(null, { status: 204 }))

    await expect(confirmarEmail('tok-1')).resolves.toBeUndefined()

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/auth/email/confirmar')
    expect(init?.method).toBe('POST')
    expect(JSON.parse(init?.body as string)).toEqual({ token: 'tok-1' })
  })

  it.each([
    [400, 'Link inválido ou expirado'],
    [404, 'Não encontrado'],
    [409, 'Conflito'],
    [429, 'Muitas tentativas'],
    [500, 'Erro interno'],
  ])('%i vira ApiError com o título do ProblemDetail', async (status, title) => {
    responder(problema(status, title, `${title}.`))

    const erro = await confirmarEmail('tok-1').catch((e: unknown) => e)

    expect(erro).toBeInstanceOf(ApiError)
    expect(erro).toMatchObject({ status, title, message: `${title}.` })
  })

  it('429 do Nginx (corpo HTML) vira ApiError 429', async () => {
    responder(new Response('<html>429</html>', { status: 429 }))

    await expect(confirmarEmail('tok-1')).rejects.toMatchObject({ name: 'ApiError', status: 429 })
  })

  it('falha de rede propaga sem virar sucesso', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    await expect(confirmarEmail('tok-1')).rejects.toThrow('Failed to fetch')
  })

  it.each(['<!doctype html><html></html>', '{nao-json'])('200 com corpo %s vira ApiError', async (corpo) => {
    responder(new Response(corpo, { status: 200 }))

    await expect(confirmarEmail('tok-1')).rejects.toMatchObject({ name: 'ApiError', status: 200 })
  })
})
