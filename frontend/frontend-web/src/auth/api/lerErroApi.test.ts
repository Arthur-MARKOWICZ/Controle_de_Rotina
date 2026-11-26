import { describe, expect, it } from 'vitest'

import { ApiError } from './authApi'
import { lerErroApi } from './lerErroApi'

describe('lerErroApi', () => {
  it('usa detail do ProblemDetail', async () => {
    const response = new Response(
      JSON.stringify({
        title: 'Dados inválidos',
        detail: 'Um ou mais campos estão inválidos.',
        status: 400,
      }),
      { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
    )

    const erro = await lerErroApi(response, 'fallback')

    expect(erro).toBeInstanceOf(ApiError)
    expect(erro.status).toBe(400)
    expect(erro.message).toBe('Um ou mais campos estão inválidos.')
    expect(erro.title).toBe('Dados inválidos')
  })

  it('usa title quando detail ausente', async () => {
    const response = new Response(
      JSON.stringify({ title: 'Não autorizado', status: 401 }),
      { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
    )

    const erro = await lerErroApi(response, 'fallback')

    expect(erro.message).toBe('Não autorizado')
  })

  it('usa mensagens de errors quando detail e title ausentes', async () => {
    const response = new Response(
      JSON.stringify({
        status: 400,
        errors: [{ property: 'itens[0].horas', message: 'must be greater than or equal to 0' }],
      }),
      { status: 400, headers: { 'Content-Type': 'application/json' } },
    )

    const erro = await lerErroApi(response, 'fallback')

    expect(erro.message).toBe('must be greater than or equal to 0')
  })

  it('cai no fallback quando corpo não ajuda', async () => {
    const response = new Response(JSON.stringify({}), {
      status: 500,
      headers: { 'Content-Type': 'application/json' },
    })

    const erro = await lerErroApi(response, 'Falha genérica')

    expect(erro.message).toBe('Falha genérica')
  })

  it('propaga ApiError de HTML da SPA', async () => {
    const response = new Response('<!doctype html><html><div id="root"></div></html>', {
      status: 404,
      headers: { 'Content-Type': 'text/html' },
    })
    const erro = await lerErroApi(response, 'fallback')
    expect(erro).toBeInstanceOf(ApiError)
    expect(erro.message).toMatch(/SPA|HTML/i)
  })

  it('usa fallback quando o JSON é inválido', async () => {
    const response = new Response('não-é-json', { status: 500, headers: { 'Content-Type': 'application/json' } })
    const erro = await lerErroApi(response, 'Falha genérica')
    expect(erro.status).toBe(500)
    expect(erro.message).toBe('Resposta inválida da API (não é JSON).')
  })

  it('junta várias mensagens de errors', async () => {
    const response = new Response(
      JSON.stringify({
        errors: [{ message: 'nome obrigatório' }, { message: 'email inválido' }],
      }),
      { status: 400 },
    )
    const erro = await lerErroApi(response, 'fallback')
    expect(erro.message).toBe('nome obrigatório email inválido')
  })

  it('expõe propriedades extras do ProblemDetail, como projetoId', async () => {
    const response = new Response(
      JSON.stringify({ title: 'Repositório já ligado a outro projeto', status: 409, projetoId: 'p-1', instance: '/x' }),
      { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
    )

    const erro = await lerErroApi(response, 'fallback')

    expect(erro.status).toBe(409)
    expect(erro.title).toBe('Repositório já ligado a outro projeto')
    expect(erro.propriedades).toEqual({ projetoId: 'p-1' })
  })

  it('deixa propriedades vazio quando o corpo só tem campos padrão', async () => {
    const response = new Response(JSON.stringify({ title: 'GitHub indisponível', status: 502, detail: 'x' }), {
      status: 502,
    })

    const erro = await lerErroApi(response, 'fallback')

    expect(erro.status).toBe(502)
    expect(erro.title).toBe('GitHub indisponível')
    expect(erro.propriedades).toEqual({})
  })

  it('mantém propriedades vazio no HTML do proxy e no JSON inválido', async () => {
    const html = await lerErroApi(new Response('<!doctype html>', { status: 404, headers: { 'Content-Type': 'text/html' } }), 'f')
    const invalido = await lerErroApi(new Response('{', { status: 500, headers: { 'Content-Type': 'application/json' } }), 'f')

    expect(html.propriedades).toEqual({})
    expect(invalido.propriedades).toEqual({})
  })

  it('403 mantém status, title e githubRepoId', async () => {
    const response = new Response(JSON.stringify({ title: 'Repositório fora da instalação', status: 403, githubRepoId: 99 }), {
      status: 403,
    })

    const erro = await lerErroApi(response, 'fallback')

    expect(erro.status).toBe(403)
    expect(erro.title).toBe('Repositório fora da instalação')
    expect(erro.propriedades).toEqual({ githubRepoId: 99 })
  })
})
