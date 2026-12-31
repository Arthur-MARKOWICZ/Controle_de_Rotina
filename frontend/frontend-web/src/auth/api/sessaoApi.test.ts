import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as apiClient from '../session/apiClient'
import { encerrarOutrasSessoes, encerrarSessao, listarSessoes } from './sessaoApi'

vi.mock('../session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const SESSAO = {
  id: '11111111-1111-1111-1111-111111111111',
  iniciadaEm: '2026-12-12T11:14:00Z',
  ultimoUsoEm: '2026-12-12T11:20:00Z',
  dispositivo: 'Chrome no Windows',
  atual: true,
}

describe('sessaoApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('2xx: GET /auth/sessoes', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json([SESSAO]))
    await expect(listarSessoes()).resolves.toEqual([SESSAO])
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/auth/sessoes')
  })

  it('2xx: DELETE /auth/sessoes/{id}', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))
    await expect(encerrarSessao(SESSAO.id)).resolves.toBeUndefined()
    expect(apiClient.apiFetch).toHaveBeenCalledWith(`/auth/sessoes/${SESSAO.id}`, { method: 'DELETE' })
  })

  it('2xx: POST /auth/sessoes/revogar-outras', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))
    await expect(encerrarOutrasSessoes()).resolves.toBeUndefined()
  })

  it('404 ao encerrar vira erro com a mensagem da API', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'Sessão não encontrada', detail: 'Sessão inexistente.', status: 404 }, 404),
    )
    await expect(encerrarSessao(SESSAO.id)).rejects.toThrow(/inexistente|não encontrada|encerrar/i)
  })

  it('401 sem renovação vira erro', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado', status: 401 }, 401))
    await expect(listarSessoes()).rejects.toThrow()
  })

  it('500 vira erro de carga', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Erro', status: 500 }, 500))
    await expect(listarSessoes()).rejects.toThrow()
  })

  it('HTML do proxy vira erro de leitura', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
    )
    await expect(listarSessoes()).rejects.toThrow()
  })

  it('409 em revogar-outras vira erro', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'Sessão atual não identificada', status: 409 }, 409),
    )
    await expect(encerrarOutrasSessoes()).rejects.toThrow()
  })
})
