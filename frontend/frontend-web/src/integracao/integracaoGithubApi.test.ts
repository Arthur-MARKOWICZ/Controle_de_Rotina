import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as apiClient from '../auth/session/apiClient'
import {
  buscarStatusGithub,
  confirmarInstalacaoGithub,
  desconectarGithub,
  listarRepositoriosGithub,
  pedirUrlInstalacaoGithub,
} from './integracaoGithubApi'

vi.mock('../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../auth/session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

describe('integracaoGithubApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('busca o status em GET /integracoes/github', async () => {
    const status = { disponivel: true, conectado: true, conta: 'fulano', conectadoEm: '2026-11-26T02:59:00Z' }
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json(status))

    await expect(buscarStatusGithub()).resolves.toEqual(status)
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github')
  })

  it('pede a URL de instalação', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ url: 'https://github.com/apps/x/installations/new?state=abc' }))

    await expect(pedirUrlInstalacaoGithub()).resolves.toBe('https://github.com/apps/x/installations/new?state=abc')
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/instalar')
  })

  it('confirma a instalação com POST e corpo JSON', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ disponivel: true, conectado: true, conta: 'fulano', conectadoEm: null }),
    )

    await confirmarInstalacaoGithub(123, 'abc')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/instalacoes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ installationId: 123, state: 'abc' }),
    })
  })

  it('desconecta com DELETE', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

    await desconectarGithub()

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github', { method: 'DELETE' })
  })

  it('propaga 400 com o title do ProblemDetail', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'State inválido', detail: 'O link de conexão é inválido ou expirou.' }, 400),
    )

    await expect(confirmarInstalacaoGithub(1, 'velho')).rejects.toMatchObject({
      status: 400,
      title: 'State inválido',
      message: 'O link de conexão é inválido ou expirou.',
    })
  })

  it('propaga 401 quando o refresh falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado', detail: 'Não autenticado.' }, 401))

    await expect(buscarStatusGithub()).rejects.toMatchObject({ status: 401 })
  })

  it('propaga 404 ao desconectar sem conexão', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Conta GitHub não conectada' }, 404))

    await expect(desconectarGithub()).rejects.toMatchObject({ status: 404, title: 'Conta GitHub não conectada' })
  })

  it('propaga 409 de instalação de outro usuário', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      json({ title: 'Instalação já conectada', detail: 'Esta instalação do GitHub já está ligada a outro usuário.' }, 409),
    )

    await expect(confirmarInstalacaoGithub(1, 'abc')).rejects.toMatchObject({ status: 409, title: 'Instalação já conectada' })
  })

  it('propaga 502 e 503 com a mensagem da API', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      json({ title: 'GitHub indisponível', detail: 'Não foi possível falar com o GitHub agora.' }, 502),
    )
    await expect(desconectarGithub()).rejects.toMatchObject({ status: 502, message: 'Não foi possível falar com o GitHub agora.' })

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Integração com GitHub indisponível' }, 503))
    await expect(pedirUrlInstalacaoGithub()).rejects.toMatchObject({ status: 503, message: 'Integração com GitHub indisponível' })
  })

  it('propaga falha de rede (timeout)', async () => {
    vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(buscarStatusGithub()).rejects.toBeInstanceOf(TypeError)
  })

  it('rejeita HTML do proxy e JSON inválido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
    )
    await expect(buscarStatusGithub()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )
    await expect(pedirUrlInstalacaoGithub()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
  })

  describe('listarRepositoriosGithub', () => {
    it('2xx: lista os repositórios em GET /integracoes/github/repositorios', async () => {
      const repos = [{ id: 10, nome: 'dono/app', privado: true }]
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json(repos))

      await expect(listarRepositoriosGithub()).resolves.toEqual(repos)
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/repositorios')
    })

    it('400: propaga o title', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Dados inválidos' }, 400))

      await expect(listarRepositoriosGithub()).rejects.toMatchObject({ status: 400, title: 'Dados inválidos' })
    })

    it('401: propaga quando o refresh falhou', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))

      await expect(listarRepositoriosGithub()).rejects.toMatchObject({ status: 401 })
    })

    it('404: usa o fallback quando o corpo é vazio', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({}, 404))

      await expect(listarRepositoriosGithub()).rejects.toMatchObject({
        status: 404,
        message: 'Não foi possível carregar os repositórios do GitHub.',
      })
    })

    it('409: propaga GitHub não conectado', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'GitHub não conectado' }, 409))

      await expect(listarRepositoriosGithub()).rejects.toMatchObject({ status: 409, title: 'GitHub não conectado' })
    })

    it('500/timeout: propaga erro e falha de rede', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
      await expect(listarRepositoriosGithub()).rejects.toMatchObject({ status: 500 })

      vi.mocked(apiClient.apiFetch).mockRejectedValueOnce(new TypeError('Failed to fetch'))
      await expect(listarRepositoriosGithub()).rejects.toBeInstanceOf(TypeError)
    })

    it('HTML do proxy e JSON inválido viram ApiError', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
      )
      await expect(listarRepositoriosGithub()).rejects.toBeInstanceOf(ApiError)

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
      )
      await expect(listarRepositoriosGithub()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
    })
  })
})
