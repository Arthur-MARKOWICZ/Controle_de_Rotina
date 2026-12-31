import { beforeEach, describe, expect, it, vi } from 'vitest'

import { clearAccessToken, setAccessToken } from '../session/tokenStore'
import { ApiError } from './authApi'
import { atualizarResumoEmail } from './meApi'

const ME = {
  id: '1',
  nome: 'Ana',
  email: 'ana@email.com',
  xpTotal: 0,
  nivel: 1,
  xpNoNivel: 0,
  xpParaProximoNivel: 10,
  resumoEmail: true,
  emailVerificado: true,
}

function responder(status: number, corpo: unknown) {
  return new Response(typeof corpo === 'string' ? corpo : JSON.stringify(corpo), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

const fetchMock = vi.fn<typeof fetch>()

describe('atualizarResumoEmail', () => {
  beforeEach(() => {
    clearAccessToken()
    setAccessToken('access-1')
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  it.each([true, false])('envia PUT /me/resumo-email com ativo=%s e devolve o usuário', async (ativo) => {
    fetchMock.mockResolvedValue(responder(200, { ...ME, resumoEmail: ativo }))

    await expect(atualizarResumoEmail(ativo)).resolves.toEqual({ ...ME, resumoEmail: ativo })

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/me/resumo-email')
    expect(init?.method).toBe('PUT')
    expect(init?.body).toBe(JSON.stringify({ ativo }))
    expect((init?.headers as Headers).get('Content-Type')).toBe('application/json')
  })

  it('em 401 renova a sessão e refaz o pedido', async () => {
    fetchMock
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(responder(200, { accessToken: 'access-2' }))
      .mockResolvedValueOnce(responder(200, ME))

    await expect(atualizarResumoEmail(true)).resolves.toEqual(ME)

    expect(fetchMock.mock.calls[1][0]).toBe('/auth/refresh')
    expect(fetchMock.mock.calls[2][0]).toBe('/me/resumo-email')
  })

  it.each([
    [400, 'Dados inválidos'],
    [404, 'Não encontrado'],
    [409, 'Conflito'],
    [500, 'Erro interno'],
  ])('propaga %i como ApiError', async (status, title) => {
    fetchMock.mockResolvedValue(responder(status, { title, detail: `${title}.` }))

    const erro = await atualizarResumoEmail(true).catch((e: unknown) => e)

    expect(erro).toBeInstanceOf(ApiError)
    expect(erro).toMatchObject({ status, message: `${title}.` })
  })

  it('propaga timeout/falha de rede', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(atualizarResumoEmail(true)).rejects.toThrow('Failed to fetch')
  })

  it('rejeita HTML do proxy com 200', async () => {
    fetchMock.mockResolvedValue(
      new Response('<!doctype html><div id="root"></div>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
    )

    await expect(atualizarResumoEmail(true)).rejects.toThrow()
  })
})
