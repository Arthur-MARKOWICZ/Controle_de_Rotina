import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as apiClient from '../auth/session/apiClient'
import {
  buscarStatusGoogle,
  confirmarConexaoGoogle,
  desconectarGoogle,
  pedirUrlConsentimentoGoogle,
} from './integracaoGoogleApi'

vi.mock('../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../auth/session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const html = (status = 200) =>
  new Response('<!doctype html><html></html>', { status, headers: { 'Content-Type': 'text/html' } })

describe('integracaoGoogleApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('busca o status em GET /integracoes/google', async () => {
    const status = { disponivel: true, conectado: true, situacao: 'ATIVA', conectadoEm: '2026-12-01T10:00:00Z' }
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json(status))

    await expect(buscarStatusGoogle()).resolves.toEqual(status)
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/google')
  })

  it('pede a URL de consentimento', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ url: 'https://accounts.google.com/o/oauth2/v2/auth?state=abc' }))

    await expect(pedirUrlConsentimentoGoogle()).resolves.toBe('https://accounts.google.com/o/oauth2/v2/auth?state=abc')
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/google/instalar')
  })

  it('confirma a conexão com POST e corpo JSON', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ disponivel: true, conectado: true, situacao: 'ATIVA', conectadoEm: null }),
    )

    await confirmarConexaoGoogle('abc', 'xyz')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/google/conexoes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ code: 'abc', state: 'xyz' }),
    })
  })

  it('desconecta com DELETE', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

    await desconectarGoogle()

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/google', { method: 'DELETE' })
  })

  it('propaga 400 com o title do ProblemDetail', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'State inválido', detail: 'O link de conexão é inválido ou expirou.' }, 400),
    )

    await expect(confirmarConexaoGoogle('a', 'velho')).rejects.toMatchObject({
      status: 400,
      title: 'State inválido',
      message: 'O link de conexão é inválido ou expirou.',
    })
  })

  it('propaga 401 quando o refresh falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))

    await expect(buscarStatusGoogle()).rejects.toMatchObject({ status: 401 })
  })

  it('propaga 404 ao desconectar sem conexão', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Conta Google não conectada' }, 404))

    await expect(desconectarGoogle()).rejects.toMatchObject({ status: 404, title: 'Conta Google não conectada' })
  })

  it('propaga 409 de conexão já existente', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Google já conectado' }, 409))

    await expect(confirmarConexaoGoogle('a', 'b')).rejects.toMatchObject({ status: 409, title: 'Google já conectado' })
  })

  it('propaga 500, 502 e 503 com a mensagem da API', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
    await expect(buscarStatusGoogle()).rejects.toMatchObject({ status: 500 })

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Google indisponível' }, 502))
    await expect(desconectarGoogle()).rejects.toMatchObject({ status: 502, message: 'Google indisponível' })

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Integração com Google indisponível' }, 503))
    await expect(pedirUrlConsentimentoGoogle()).rejects.toMatchObject({ status: 503 })
  })

  it('usa o fallback quando o erro vem sem corpo', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({}, 404))

    await expect(desconectarGoogle()).rejects.toMatchObject({ message: 'Não foi possível desconectar o Google.' })
  })

  it('propaga falha de rede (timeout)', async () => {
    vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(buscarStatusGoogle()).rejects.toBeInstanceOf(TypeError)
  })

  it('rejeita HTML do proxy e JSON inválido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html())
    await expect(buscarStatusGoogle()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html(500))
    await expect(buscarStatusGoogle()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )
    await expect(pedirUrlConsentimentoGoogle()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
  })
})
