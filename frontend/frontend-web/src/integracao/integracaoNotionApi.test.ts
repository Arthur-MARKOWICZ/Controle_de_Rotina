import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { clearAccessToken, getAccessToken, setAccessToken } from '../auth/session/tokenStore'
import {
  buscarColunasNotion,
  buscarStatusNotion,
  conectarNotion,
  desconectarNotion,
  importarNotion,
  listarBasesNotion,
  preverImportacaoNotion,
  type PedidoImportacaoNotion,
} from './integracaoNotionApi'

// Sem mock do apiClient: o 401 passa pelo refresh de verdade.
const fetchMock = vi.fn<typeof fetch>()

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const html = (status = 200) =>
  new Response('<!doctype html><html></html>', { status, headers: { 'Content-Type': 'text/html' } })

const PEDIDO: PedidoImportacaoNotion = {
  baseId: 'base-1',
  prazo: 'praz',
  estimativa: null,
  unidade: 'MINUTOS',
  conclusao: null,
}

const chamada = () => {
  const [url, init] = fetchMock.mock.calls[0]
  return { url, method: init?.method ?? 'GET', body: init?.body }
}

describe('integracaoNotionApi', () => {
  beforeEach(() => {
    clearAccessToken()
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  it('busca o status em GET /integracoes/notion', async () => {
    const status = { disponivel: true, conectado: false, conectadoEm: null }
    fetchMock.mockResolvedValue(json(status))

    await expect(buscarStatusNotion()).resolves.toEqual(status)
    expect(chamada()).toMatchObject({ url: '/integracoes/notion', method: 'GET' })
  })

  it('conecta com PUT e o token no corpo, nunca na URL', async () => {
    fetchMock.mockResolvedValue(json({ disponivel: true, conectado: true, conectadoEm: null }))

    await conectarNotion('ntn_abc')

    expect(chamada()).toEqual({ url: '/integracoes/notion', method: 'PUT', body: JSON.stringify({ token: 'ntn_abc' }) })
  })

  it('desconecta com DELETE', async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }))

    await desconectarNotion()

    expect(chamada()).toMatchObject({ url: '/integracoes/notion', method: 'DELETE' })
  })

  it('lista as bases', async () => {
    fetchMock.mockResolvedValue(json([{ id: 'base-1', nome: 'Faculdade' }]))

    await expect(listarBasesNotion()).resolves.toEqual([{ id: 'base-1', nome: 'Faculdade' }])
    expect(chamada().url).toBe('/integracoes/notion/bases')
  })

  it('busca as colunas codificando o id da base', async () => {
    fetchMock.mockResolvedValue(json({ titulo: { id: 'title', nome: 'Nome' }, prazo: [], estimativa: [], conclusao: [] }))

    await buscarColunasNotion('a/b')

    expect(chamada().url).toBe('/integracoes/notion/bases/a%2Fb/colunas')
  })

  it.each([
    ['previa', preverImportacaoNotion],
    ['importacoes', importarNotion],
  ] as const)('envia o pedido em POST /%s', async (caminho, funcao) => {
    fetchMock.mockResolvedValue(json({}))

    await funcao(PEDIDO)

    expect(chamada()).toEqual({
      url: `/integracoes/notion/${caminho}`,
      method: 'POST',
      body: JSON.stringify(PEDIDO),
    })
  })

  it.each([
    [400, 'Dados inválidos'],
    [404, 'Não encontrado'],
    [409, 'Acesso ao Notion revogado'],
    [422, 'Coluna inválida'],
    [429, 'Notion ocupado'],
    [500, 'Erro interno'],
    [502, 'Notion indisponível'],
  ])('propaga %i com title e detail', async (status, title) => {
    fetchMock.mockResolvedValue(json({ title, detail: `${title}.` }, status))

    await expect(importarNotion(PEDIDO)).rejects.toMatchObject({ status, title, message: `${title}.` })
  })

  it('em 401 renova a sessão e refaz a chamada', async () => {
    setAccessToken('velho')
    fetchMock
      .mockResolvedValueOnce(json({ title: 'Não autorizado' }, 401))
      .mockResolvedValueOnce(json({ accessToken: 'novo' }))
      .mockResolvedValueOnce(json([]))

    await expect(listarBasesNotion()).resolves.toEqual([])
    expect(fetchMock.mock.calls[1][0]).toBe('/auth/refresh')
    expect(getAccessToken()).toBe('novo')
  })

  it('propaga 401 quando o refresh falha', async () => {
    setAccessToken('velho')
    fetchMock
      .mockResolvedValueOnce(json({ title: 'Não autorizado' }, 401))
      .mockResolvedValueOnce(json({}, 401))

    await expect(buscarStatusNotion()).rejects.toMatchObject({ status: 401 })
    expect(getAccessToken()).toBeNull()
  })

  it('usa o fallback quando o erro vem sem detalhe', async () => {
    fetchMock.mockResolvedValue(json({}, 500))

    await expect(desconectarNotion()).rejects.toMatchObject({ message: 'Não foi possível desconectar o Notion.' })
  })

  it.each([200, 502])('rejeita HTML do proxy com status %i', async (status) => {
    fetchMock.mockResolvedValue(html(status))

    await expect(buscarStatusNotion()).rejects.toBeInstanceOf(ApiError)
  })

  it('rejeita JSON inválido e falha de rede', async () => {
    fetchMock.mockResolvedValueOnce(new Response('não-é-json', { status: 200 }))
    await expect(listarBasesNotion()).rejects.toMatchObject({ message: 'Resposta inválida da API (não é JSON).' })

    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    await expect(listarBasesNotion()).rejects.toBeInstanceOf(TypeError)
  })
})
