import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as apiClient from '../auth/session/apiClient'
import {
  buscarStatusIcalFeed,
  configurarIcalFeed,
  desativarIcalFeed,
  gerarIcalFeed,
} from './icalFeedApi'

vi.mock('../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../auth/session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const html = (status = 200) =>
  new Response('<!doctype html><html></html>', { status, headers: { 'Content-Type': 'text/html' } })

const ATIVO = { ativo: true, inicioDia: '09:00', criadoEm: '2026-12-02T02:30:00Z' }

describe('icalFeedApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('busca o status em GET /calendario/feed', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json(ATIVO))

    await expect(buscarStatusIcalFeed()).resolves.toEqual(ATIVO)
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/calendario/feed')
  })

  it('gera com POST e monta a URL a partir da origem da página', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ token: 'abc-_123' }, 201))

    await expect(gerarIcalFeed()).resolves.toBe(`${window.location.origin}/calendario/feed.ics?token=abc-_123`)
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/calendario/feed', { method: 'POST' })
  })

  it.each([['09:00'], [null]])('configura o horário %s com PUT', async (inicioDia) => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ ...ATIVO, inicioDia }))

    await expect(configurarIcalFeed(inicioDia)).resolves.toEqual({ ...ATIVO, inicioDia })
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/calendario/feed', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ inicioDia }),
    })
  })

  it('desativa com DELETE', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

    await desativarIcalFeed()

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/calendario/feed', { method: 'DELETE' })
  })

  it('propaga 400 do horário inválido com title e mensagem', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'Requisição inválida', detail: 'Use HH:mm.' }, 400),
    )

    await expect(configurarIcalFeed('9h')).rejects.toMatchObject({
      status: 400,
      title: 'Requisição inválida',
      message: 'Use HH:mm.',
    })
  })

  it('propaga 401 quando o refresh falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))

    await expect(gerarIcalFeed()).rejects.toMatchObject({ status: 401 })
  })

  it('propaga 404 ao configurar sem feed', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Feed não encontrado' }, 404))

    await expect(configurarIcalFeed('09:00')).rejects.toMatchObject({ status: 404, title: 'Feed não encontrado' })
  })

  it('propaga 409 de geração concorrente', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Conflito' }, 409))

    await expect(gerarIcalFeed()).rejects.toMatchObject({ status: 409, title: 'Conflito' })
  })

  it('propaga 500 e falha de rede', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
    await expect(desativarIcalFeed()).rejects.toMatchObject({ status: 500, message: 'Erro interno' })

    vi.mocked(apiClient.apiFetch).mockRejectedValueOnce(new TypeError('Failed to fetch'))
    await expect(buscarStatusIcalFeed()).rejects.toBeInstanceOf(TypeError)
  })

  it('rejeita HTML do proxy e JSON inválido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html())
    await expect(buscarStatusIcalFeed()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html())
    await expect(gerarIcalFeed()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )
    await expect(configurarIcalFeed(null)).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
  })
})
