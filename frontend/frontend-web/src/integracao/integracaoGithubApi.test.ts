import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as apiClient from '../auth/session/apiClient'
import {
  aceitarSugestaoGithub,
  buscarStatusGithub,
  confirmarInstalacaoGithub,
  desconectarGithub,
  descartarSugestaoGithub,
  listarRepositoriosGithub,
  listarSugestoesGithub,
  pedirUrlGerenciarGithub,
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

  describe('pedirUrlGerenciarGithub', () => {
    it('2xx: devolve a url de GET /integracoes/github/gerenciar', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ url: 'https://github.com/settings/installations/7' }))

      await expect(pedirUrlGerenciarGithub()).resolves.toBe('https://github.com/settings/installations/7')
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/gerenciar')
    })

    it('400: propaga o title', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Dados inválidos' }, 400))

      await expect(pedirUrlGerenciarGithub()).rejects.toMatchObject({ status: 400, title: 'Dados inválidos' })
    })

    it('401: propaga quando o refresh falhou', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))

      await expect(pedirUrlGerenciarGithub()).rejects.toMatchObject({ status: 401 })
    })

    it('404: usa o fallback quando o corpo é vazio', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({}, 404))

      await expect(pedirUrlGerenciarGithub()).rejects.toMatchObject({
        status: 404,
        message: 'Não foi possível abrir a página do GitHub.',
      })
    })

    it('409: propaga GitHub não conectado', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'GitHub não conectado' }, 409))

      await expect(pedirUrlGerenciarGithub()).rejects.toMatchObject({ status: 409, title: 'GitHub não conectado' })
    })

    it('500/timeout: propaga erro e falha de rede', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
      await expect(pedirUrlGerenciarGithub()).rejects.toMatchObject({ status: 500 })

      vi.mocked(apiClient.apiFetch).mockRejectedValueOnce(new TypeError('Failed to fetch'))
      await expect(pedirUrlGerenciarGithub()).rejects.toBeInstanceOf(TypeError)
    })

    it('HTML do proxy e JSON inválido viram ApiError', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
      )
      await expect(pedirUrlGerenciarGithub()).rejects.toBeInstanceOf(ApiError)

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
      )
      await expect(pedirUrlGerenciarGithub()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
    })
  })

  describe('listarSugestoesGithub', () => {
    const sugestao = {
      id: 's-1',
      projetoId: 'p-1',
      projetoNome: 'TCC',
      titulo: 'Corrigir bug',
      corpo: '',
      githubIssueId: 99,
      githubIssueNumero: 12,
      githubRepo: 'dono/app',
      url: 'https://github.com/dono/app/issues/12',
      status: 'PENDENTE' as const,
      createdAt: '2026-03-01T00:00:00Z',
      updatedAt: '2026-03-01T00:00:00Z',
    }

    it('2xx: lista sugestões e aceita filtro projetoId', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json([sugestao]))
      await expect(listarSugestoesGithub()).resolves.toEqual([sugestao])
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/sugestoes')

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json([sugestao]))
      await expect(listarSugestoesGithub('p-1')).resolves.toEqual([sugestao])
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/sugestoes?projetoId=p-1')
    })

    it('400: propaga o title', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Dados inválidos' }, 400))
      await expect(listarSugestoesGithub()).rejects.toMatchObject({ status: 400, title: 'Dados inválidos' })
    })

    it('401: propaga quando o refresh falhou', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))
      await expect(listarSugestoesGithub()).rejects.toMatchObject({ status: 401 })
    })

    it('404: usa o fallback quando o corpo é vazio', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({}, 404))
      await expect(listarSugestoesGithub()).rejects.toMatchObject({
        status: 404,
        message: 'Não foi possível carregar as sugestões do GitHub.',
      })
    })

    it('409: propaga conflito', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'GitHub não conectado' }, 409))
      await expect(listarSugestoesGithub()).rejects.toMatchObject({ status: 409, title: 'GitHub não conectado' })
    })

    it('500/timeout: propaga erro e falha de rede', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
      await expect(listarSugestoesGithub()).rejects.toMatchObject({ status: 500 })

      vi.mocked(apiClient.apiFetch).mockRejectedValueOnce(new TypeError('Failed to fetch'))
      await expect(listarSugestoesGithub()).rejects.toBeInstanceOf(TypeError)
    })

    it('HTML do proxy e JSON inválido viram ApiError', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
      )
      await expect(listarSugestoesGithub()).rejects.toBeInstanceOf(ApiError)

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
      )
      await expect(listarSugestoesGithub()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
    })
  })

  describe('aceitarSugestaoGithub', () => {
    const tarefa = { id: 't-1', titulo: 'Corrigir bug' }

    it('2xx: POST com body e sem body', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json(tarefa, 201))
      await expect(aceitarSugestaoGithub('s-1', { duracaoMinutos: 45, prioridade: 'ALTA' })).resolves.toEqual(tarefa)
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/sugestoes/s-1/aceitar', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ duracaoMinutos: 45, prioridade: 'ALTA' }),
      })

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json(tarefa, 201))
      await expect(aceitarSugestaoGithub('s-1')).resolves.toEqual(tarefa)
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/sugestoes/s-1/aceitar', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: '{}',
      })
    })

    it('400: propaga o title', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Dados inválidos' }, 400))
      await expect(aceitarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 400, title: 'Dados inválidos' })
    })

    it('401: propaga quando o refresh falhou', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))
      await expect(aceitarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 401 })
    })

    it('404: propaga sugestão não encontrada', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Sugestão não encontrada' }, 404))
      await expect(aceitarSugestaoGithub('s-x')).rejects.toMatchObject({ status: 404, title: 'Sugestão não encontrada' })
    })

    it('409: propaga já processada', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(
        json({ title: 'Sugestão já processada', detail: 'Esta sugestão já foi aceita ou descartada.' }, 409),
      )
      await expect(aceitarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 409, title: 'Sugestão já processada' })
    })

    it('500/timeout: propaga erro e falha de rede', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
      await expect(aceitarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 500 })

      vi.mocked(apiClient.apiFetch).mockRejectedValueOnce(new TypeError('Failed to fetch'))
      await expect(aceitarSugestaoGithub('s-1')).rejects.toBeInstanceOf(TypeError)
    })

    it('HTML do proxy e JSON inválido viram ApiError', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('<!doctype html><html></html>', { status: 201, headers: { 'Content-Type': 'text/html' } }),
      )
      await expect(aceitarSugestaoGithub('s-1')).rejects.toBeInstanceOf(ApiError)

      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('não-é-json', { status: 201, headers: { 'Content-Type': 'application/json' } }),
      )
      await expect(aceitarSugestaoGithub('s-1')).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })
    })
  })

  describe('descartarSugestaoGithub', () => {
    it('2xx: POST sem corpo', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))
      await expect(descartarSugestaoGithub('s-1')).resolves.toBeUndefined()
      expect(apiClient.apiFetch).toHaveBeenCalledWith('/integracoes/github/sugestoes/s-1/descartar', { method: 'POST' })
    })

    it('400: propaga o title', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Dados inválidos' }, 400))
      await expect(descartarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 400, title: 'Dados inválidos' })
    })

    it('401: propaga quando o refresh falhou', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Não autorizado' }, 401))
      await expect(descartarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 401 })
    })

    it('404: propaga sugestão não encontrada', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Sugestão não encontrada' }, 404))
      await expect(descartarSugestaoGithub('s-x')).rejects.toMatchObject({ status: 404, title: 'Sugestão não encontrada' })
    })

    it('409: propaga já processada', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValue(json({ title: 'Sugestão já processada' }, 409))
      await expect(descartarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 409, title: 'Sugestão já processada' })
    })

    it('500/timeout: propaga erro e falha de rede', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(json({ title: 'Erro interno' }, 500))
      await expect(descartarSugestaoGithub('s-1')).rejects.toMatchObject({ status: 500 })

      vi.mocked(apiClient.apiFetch).mockRejectedValueOnce(new TypeError('Failed to fetch'))
      await expect(descartarSugestaoGithub('s-1')).rejects.toBeInstanceOf(TypeError)
    })

    it('HTML do proxy em erro e corpo inválido usam lerErroApi', async () => {
      vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
        new Response('<!doctype html><html></html>', { status: 500, headers: { 'Content-Type': 'text/html' } }),
      )
      await expect(descartarSugestaoGithub('s-1')).rejects.toBeInstanceOf(ApiError)
    })
  })
})
