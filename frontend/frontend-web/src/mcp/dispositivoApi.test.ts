import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as apiClient from '../auth/session/apiClient'
import {
  aprovarAutorizacao,
  consultarAutorizacao,
  listarAgentes,
  negarAutorizacao,
  revogarAgente,
} from './dispositivoApi'

vi.mock('../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../auth/session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const html = () =>
  new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } })
const jsonInvalido = () => new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } })

const AUTORIZACAO = { rotulo: 'Linux, Cursor', status: 'PENDENTE', expiraEm: '2026-12-21T15:10:00Z' }
const AGENTE = { id: 'a1', rotulo: 'Linux, Cursor', criadoEm: '2026-12-21T15:00:00Z', ultimoUsoEm: null }

describe('dispositivoApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  describe('consultarAutorizacao', () => {
    it('2xx: GET /auth/dispositivo/autorizacoes/{codigo}', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json(AUTORIZACAO))

      await expect(consultarAutorizacao('WDJB-MJHT')).resolves.toEqual(AUTORIZACAO)
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/auth/dispositivo/autorizacoes/WDJB-MJHT')
    })

    it('codifica o código na URL', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json(AUTORIZACAO))

      await consultarAutorizacao('a b/c')

      expect(apiClient.apiFetch).toHaveBeenCalledWith('/auth/dispositivo/autorizacoes/a%20b%2Fc')
    })

    it.each([
      [400, 'Dados inválidos'],
      [401, 'Não autorizado'],
      [404, 'Código não encontrado'],
      [409, 'Código já decidido'],
      [500, 'Erro interno'],
    ])('%i: propaga status e title', async (status, title) => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title }, status))

      await expect(consultarAutorizacao('X')).rejects.toMatchObject({ status, title })
    })

    it('timeout/rede: propaga TypeError', async () => {
      vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

      await expect(consultarAutorizacao('X')).rejects.toBeInstanceOf(TypeError)
    })

    it('HTML do proxy e JSON inválido: rejeita com ApiError', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html())
      await expect(consultarAutorizacao('X')).rejects.toBeInstanceOf(ApiError)

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(jsonInvalido())
      await expect(consultarAutorizacao('X')).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
    })
  })

  describe.each([
    ['aprovarAutorizacao', aprovarAutorizacao, 'aprovar'],
    ['negarAutorizacao', negarAutorizacao, 'negar'],
  ])('%s', (_nome, chamar, acao) => {
    it(`2xx: POST .../${acao} com 204`, async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

      await expect(chamar('WDJB-MJHT')).resolves.toBeUndefined()
      expect(apiClient.apiFetch).toHaveBeenCalledWith(`/auth/dispositivo/autorizacoes/WDJB-MJHT/${acao}`, {
        method: 'POST',
      })
    })

    it.each([
      [401, 'Não autorizado'],
      [404, 'Código não encontrado'],
      [409, 'Código já decidido'],
      [500, 'Erro interno'],
    ])('%i: propaga status e title', async (status, title) => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title }, status))

      await expect(chamar('X')).rejects.toMatchObject({ status, title })
    })

    it('timeout/rede: propaga TypeError', async () => {
      vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

      await expect(chamar('X')).rejects.toBeInstanceOf(TypeError)
    })

    it('erro com HTML do proxy: ApiError sem texto de parse', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(
        new Response('<!doctype html><html></html>', { status: 502, headers: { 'Content-Type': 'text/html' } }),
      )

      await expect(chamar('X')).rejects.toBeInstanceOf(ApiError)
    })
  })

  describe('listarAgentes', () => {
    it('2xx: GET /auth/dispositivo/agentes', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json([AGENTE]))

      await expect(listarAgentes()).resolves.toEqual([AGENTE])
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/auth/dispositivo/agentes')
    })

    it('2xx: lista vazia', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json([]))

      await expect(listarAgentes()).resolves.toEqual([])
    })

    it.each([
      [401, 'Não autorizado'],
      [500, 'Erro interno'],
    ])('%i: propaga status e title', async (status, title) => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title }, status))

      await expect(listarAgentes()).rejects.toMatchObject({ status, title })
    })

    it('timeout/rede, HTML e JSON inválido', async () => {
      vi.mocked(apiClient.apiFetch).mockRejectedValueOnce(new TypeError('Failed to fetch'))
      await expect(listarAgentes()).rejects.toBeInstanceOf(TypeError)

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html())
      await expect(listarAgentes()).rejects.toBeInstanceOf(ApiError)

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(jsonInvalido())
      await expect(listarAgentes()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
    })
  })

  describe('revogarAgente', () => {
    it('2xx: DELETE /auth/dispositivo/agentes/{id}', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

      await expect(revogarAgente('a1')).resolves.toBeUndefined()
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/auth/dispositivo/agentes/a1', { method: 'DELETE' })
    })

    it.each([
      [401, 'Não autorizado'],
      [404, 'Agente não encontrado'],
      [500, 'Erro interno'],
    ])('%i: propaga status e title', async (status, title) => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title }, status))

      await expect(revogarAgente('a1')).rejects.toMatchObject({ status, title })
    })

    it('timeout/rede: propaga TypeError', async () => {
      vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

      await expect(revogarAgente('a1')).rejects.toBeInstanceOf(TypeError)
    })
  })
})
