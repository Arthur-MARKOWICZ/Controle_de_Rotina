import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { clearAccessToken, getAccessToken, setAccessToken } from '../../auth/session/tokenStore'
import { consultarSemanasCumpridas, listarMarcos } from './marcoApi'

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function problem(status: number, title: string, detail?: string): Response {
  return new Response(JSON.stringify({ status, title, detail }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

async function erroDe(promise: Promise<unknown>): Promise<ApiError> {
  try {
    await promise
  } catch (e) {
    expect(e).toBeInstanceOf(ApiError)
    return e as ApiError
  }
  throw new Error('esperava erro')
}

const CASOS: { nome: string; url: string; chamar: () => Promise<unknown>; corpo: unknown; vazio: unknown }[] = [
  {
    nome: 'listarMarcos',
    url: '/historico/marcos',
    chamar: () => listarMarcos(),
    corpo: [
      { tipo: 'SEMANAS_CUMPRIDAS', limite: 12, alcancadoEm: '2026-12-27', objetivoId: null, objetivoTitulo: null },
      { tipo: 'HORAS_OBJETIVO', limite: 50, alcancadoEm: '2026-12-23', objetivoId: 'o-1', objetivoTitulo: 'Inglês B2' },
    ],
    vazio: [],
  },
  {
    nome: 'consultarSemanasCumpridas',
    url: '/historico/semanas-cumpridas',
    chamar: () => consultarSemanasCumpridas(),
    corpo: { total: 1, semanas: [{ inicio: '2026-12-21', cumprida: true }] },
    vazio: { total: 0, semanas: [] },
  },
]

describe.each(CASOS)('$nome', ({ url, chamar, corpo, vazio }) => {
  const fetchMock = vi.fn<typeof fetch>()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
    setAccessToken('token-antigo')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    clearAccessToken()
  })

  it('devolve o corpo em 200 chamando o endpoint com o token', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse(200, corpo))

    await expect(chamar()).resolves.toEqual(corpo)
    const [chamada, init] = fetchMock.mock.calls[0]
    expect(chamada).toBe(url)
    expect(new Headers(init?.headers).get('Authorization')).toBe('Bearer token-antigo')
  })

  it('aceita resposta sem itens', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse(200, vazio))

    await expect(chamar()).resolves.toEqual(vazio)
  })

  it('renova o token no 401 e repete a chamada', async () => {
    fetchMock
      .mockResolvedValueOnce(problem(401, 'Não autorizado', 'Não autenticado.'))
      .mockResolvedValueOnce(jsonResponse(200, { accessToken: 'token-novo' }))
      .mockResolvedValueOnce(jsonResponse(200, corpo))

    await expect(chamar()).resolves.toEqual(corpo)
    expect(fetchMock.mock.calls[1][0]).toBe('/auth/refresh')
    expect(fetchMock.mock.calls[2][0]).toBe(url)
    expect(getAccessToken()).toBe('token-novo')
  })

  it('propaga 401 e limpa o token quando o refresh também falha', async () => {
    fetchMock
      .mockResolvedValueOnce(problem(401, 'Não autorizado', 'Não autenticado.'))
      .mockResolvedValueOnce(problem(401, 'Não autorizado'))

    const erro = await erroDe(chamar())

    expect(erro).toMatchObject({ status: 401, message: 'Não autenticado.' })
    expect(getAccessToken()).toBeNull()
  })

  it.each([
    [400, 'Requisição inválida'],
    [404, 'Recurso não encontrado'],
    [409, 'Conflito'],
    [500, 'Erro interno'],
  ])('propaga %i com o texto do ProblemDetail', async (status, title) => {
    fetchMock.mockResolvedValueOnce(problem(status, title))

    const erro = await erroDe(chamar())

    expect(erro).toMatchObject({ status, message: title })
  })

  it('propaga falha de rede ou timeout', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))

    await expect(chamar()).rejects.toThrow('Failed to fetch')
  })

  it('explica quando o proxy devolve o index.html da SPA', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response('<!doctype html><html><div id="root"></div></html>', { status: 200 }),
    )

    const erro = await erroDe(chamar())

    expect(erro.message).toContain('Resposta HTML da SPA em vez de JSON')
  })

  it('rejeita JSON inválido', async () => {
    fetchMock.mockResolvedValueOnce(new Response('{"total":', { status: 200 }))

    const erro = await erroDe(chamar())

    expect(erro.message).toBe('Resposta inválida da API (não é JSON).')
  })
})
