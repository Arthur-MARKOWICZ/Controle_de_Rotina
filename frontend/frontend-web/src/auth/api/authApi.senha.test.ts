import { afterEach, describe, expect, it, vi } from 'vitest'

import { ApiError, esqueciSenha, redefinirSenha } from './authApi'

const chamadas = [
  {
    nome: 'esqueciSenha',
    url: '/auth/senha/esqueci',
    sucesso: 202,
    chamar: () => esqueciSenha('ana@email.com'),
    corpo: { email: 'ana@email.com' },
  },
  {
    nome: 'redefinirSenha',
    url: '/auth/senha/redefinir',
    sucesso: 204,
    chamar: () => redefinirSenha('tok-1', 'Nova@12345'),
    corpo: { token: 'tok-1', novaSenha: 'Nova@12345' },
  },
]

function problema(status: number, title: string, detail: string) {
  return new Response(JSON.stringify({ title, detail }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

describe.each(chamadas)('authApi.$nome', ({ url, sucesso, chamar, corpo }) => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it(`${sucesso} sem corpo resolve e envia POST JSON em ${url}`, async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: sucesso }))
    vi.stubGlobal('fetch', fetchMock)

    await expect(chamar()).resolves.toBeUndefined()

    const [alvo, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(alvo).toBe(url)
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body as string)).toEqual(corpo)
  })

  it('400 vira ApiError com status, título e mensagem do ProblemDetail', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(problema(400, 'Link inválido ou expirado', 'Peça um novo.')))

    await expect(chamar()).rejects.toMatchObject({
      name: 'ApiError',
      status: 400,
      title: 'Link inválido ou expirado',
      message: 'Peça um novo.',
    })
  })

  it('404 vira ApiError com status 404', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(problema(404, 'Não encontrado', 'Sem rota.')))

    await expect(chamar()).rejects.toMatchObject({ status: 404 })
  })

  it('409 vira ApiError com status 409', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(problema(409, 'Conflito', 'Conflito de estado.')))

    await expect(chamar()).rejects.toMatchObject({ status: 409, title: 'Conflito' })
  })

  it('429 do Nginx (corpo HTML) vira ApiError com status 429', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response('<html><body>429 Too Many Requests</body></html>', { status: 429 }),
      ),
    )

    await expect(chamar()).rejects.toMatchObject({ status: 429 })
  })

  it('429 da API com ProblemDetail preserva o título', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(problema(429, 'Muitas tentativas', 'Aguarde.')))

    await expect(chamar()).rejects.toMatchObject({ status: 429, title: 'Muitas tentativas' })
  })

  it('500 com corpo vazio vira ApiError com status 500', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 500 })))

    const erro = await chamar().catch((e: unknown) => e)

    expect(erro).toBeInstanceOf(ApiError)
    expect(erro).toMatchObject({ status: 500 })
    expect((erro as ApiError).message).toBe('Resposta vazia da API.')
  })

  it('falha de rede/timeout propaga o erro sem virar sucesso', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    await expect(chamar()).rejects.toThrow('Failed to fetch')
  })

  it('HTML do proxy com status 2xx (prefixo fora do proxy) vira ApiError, não sucesso', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('<!doctype html><html></html>', { status: 200 })),
    )

    await expect(chamar()).rejects.toMatchObject({ name: 'ApiError', status: 200 })
  })

  it('JSON inválido com status 2xx vira ApiError', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('{nao-json', { status: 200 })))

    await expect(chamar()).rejects.toMatchObject({
      name: 'ApiError',
      message: expect.stringMatching(/não é JSON/i),
    })
  })
})
