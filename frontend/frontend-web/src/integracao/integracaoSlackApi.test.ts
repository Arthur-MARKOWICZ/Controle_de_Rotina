import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as apiClient from '../auth/session/apiClient'
import {
  buscarStatusSlack,
  confirmarConexaoSlack,
  desconectarSlack,
  pedirUrlAutorizacaoSlack,
  salvarDestinoSlack,
} from './integracaoSlackApi'

vi.mock('../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../auth/session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const html = (status = 200) =>
  new Response('<!doctype html><html></html>', { status, headers: { 'Content-Type': 'text/html' } })

describe('integracaoSlackApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('busca o status em GET /integracoes/slack', async () => {
    const status = { disponivel: true, conectado: true, situacao: 'ATIVA', canal: null, erroEnvio: null, conectadoEm: '2026-12-01T10:00:00Z' }
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json(status))

    await expect(buscarStatusSlack()).resolves.toEqual(status)
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/slack')
  })

  it('pede a URL de consentimento', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ url: 'https://slack.com/oauth/v2/authorize?state=abc' }))

    await expect(pedirUrlAutorizacaoSlack()).resolves.toBe('https://slack.com/oauth/v2/authorize?state=abc')
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/slack/instalar')
  })

  it('confirma a conexão com POST e corpo JSON', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ disponivel: true, conectado: true, situacao: 'ATIVA', canal: null, erroEnvio: null, conectadoEm: null }),
    )

    await confirmarConexaoSlack('abc', 'xyz')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/slack/conexoes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ code: 'abc', state: 'xyz' }),
    })
  })

  it('desconecta com DELETE', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

    await desconectarSlack()

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/slack', { method: 'DELETE' })
  })

  it('propaga 400 com o title do ProblemDetail', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'State inválido', detail: 'O link de conexão é inválido ou expirou.' }, 400),
    )

    await expect(confirmarConexaoSlack('a', 'velho')).rejects.toMatchObject({
      status: 400,
      title: 'State inválido',
      message: 'O link de conexão é inválido ou expirou.',
    })
  })

  it('propaga 401 quando o refresh falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))

    await expect(buscarStatusSlack()).rejects.toMatchObject({ status: 401 })
  })

  it('propaga 404 ao desconectar sem conexão', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Slack não conectado' }, 404))

    await expect(desconectarSlack()).rejects.toMatchObject({ status: 404, title: 'Slack não conectado' })
  })

  it('propaga 409 de conexão já existente', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Slack já conectado' }, 409))

    await expect(confirmarConexaoSlack('a', 'b')).rejects.toMatchObject({ status: 409, title: 'Slack já conectado' })
  })

  it('propaga 500, 502 e 503 com a mensagem da API', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
    await expect(buscarStatusSlack()).rejects.toMatchObject({ status: 500 })

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Slack indisponível' }, 502))
    await expect(desconectarSlack()).rejects.toMatchObject({ status: 502, message: 'Slack indisponível' })

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Integração com Slack indisponível' }, 503))
    await expect(pedirUrlAutorizacaoSlack()).rejects.toMatchObject({ status: 503 })
  })

  it('usa o fallback quando o erro vem sem corpo', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({}, 404))

    await expect(desconectarSlack()).rejects.toMatchObject({ message: 'Não foi possível desconectar o Slack.' })
  })

  it('propaga falha de rede (timeout)', async () => {
    vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(buscarStatusSlack()).rejects.toBeInstanceOf(TypeError)
  })

  it('rejeita HTML do proxy e JSON inválido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html())
    await expect(buscarStatusSlack()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(html(500))
    await expect(buscarStatusSlack()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )
    await expect(pedirUrlAutorizacaoSlack()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
  })

  it.each([['#time'], [null]])('salva o destino %s com PUT e devolve o status', async (canal) => {
    const status = { disponivel: true, conectado: true, situacao: 'ATIVA', canal, erroEnvio: null, conectadoEm: null }
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json(status))

    await expect(salvarDestinoSlack(canal)).resolves.toEqual(status)
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/slack/destino', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ canal }),
    })
  })

  it('propaga 422 do canal recusado com title e mensagem', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'O bot não está no canal', detail: 'Convide o bot e salve de novo.' }, 422),
    )

    await expect(salvarDestinoSlack('#time')).rejects.toMatchObject({
      status: 422,
      title: 'O bot não está no canal',
      message: 'Convide o bot e salve de novo.',
    })
  })
})
