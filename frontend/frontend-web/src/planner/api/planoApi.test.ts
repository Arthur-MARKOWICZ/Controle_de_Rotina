import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import * as apiClient from '../../auth/session/apiClient'
import {
  aceitarProposta,
  adicionarBloco,
  adicionarBlocoHabito,
  aprovarPlano,
  buscarPlano,
  descartarProposta,
  dividirBloco,
  gerarPlano,
  listarDatasDaProposta,
  removerBloco,
  type PlanoResponse,
} from './planoApi'

vi.mock('../../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../auth/session/apiClient')>()
  return {
    ...actual,
    apiFetch: vi.fn(),
  }
})

const plano: PlanoResponse = {
  id: 'p-1',
  data: '2026-10-20',
  versao: 1,
  status: 'RASCUNHO',
  temConflito: false,
  mensagem: 'Sem tempo neste dia. Nada planejado.',
  propostaId: null,
  propostaPendente: false,
  geradoEm: '2026-10-20T09:00:00Z',
  createdAt: '2026-10-20T09:00:00Z',
  updatedAt: '2026-10-20T09:00:00Z',
  blocos: [],
}

describe('planoApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('busca plano do dia via GET /planos?data=', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(plano), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    const resultado = await buscarPlano({ data: '2026-10-20' })

    const [url] = vi.mocked(apiClient.apiFetch).mock.calls[0]
    expect(url).toContain('/planos?')
    expect(url).toContain('data=2026-10-20')
    expect(resultado).toEqual(plano)
  })

  it('inclui versao opcional na query', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(plano), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await buscarPlano({ data: '2026-10-20', versao: 2 })

    const [url] = vi.mocked(apiClient.apiFetch).mock.calls[0]
    expect(url).toContain('versao=2')
  })

  it('retorna null quando não há plano (404)', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 404 }))

    const resultado = await buscarPlano({ data: '2026-10-20' })

    expect(resultado).toBeNull()
  })

  it('propaga ApiError com detalhe da API', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(
        JSON.stringify({
          title: 'Bad Request',
          detail: 'data é obrigatória.',
        }),
        { status: 400, headers: { 'Content-Type': 'application/json' } },
      ),
    )

    try {
      await buscarPlano({ data: '2026-10-20' })
      expect.fail('deveria ter lançado ApiError')
    } catch (error) {
      expect(error).toBeInstanceOf(ApiError)
      expect(error).toMatchObject({
        status: 400,
        message: 'data é obrigatória.',
      })
    }
  })

  it('gera plano via POST /planos/gerar?data=', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(plano), {
        status: 201,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    const resultado = await gerarPlano('2026-10-20')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/planos/gerar?data=2026-10-20', {
      method: 'POST',
    })
    expect(resultado).toEqual(plano)
  })

  it('aprova plano via POST /planos/{id}/aprovar', async () => {
    const aprovado = { ...plano, status: 'APROVADO' as const }
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(aprovado), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    const resultado = await aprovarPlano('p-1')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/planos/p-1/aprovar', {
      method: 'POST',
    })
    expect(resultado.status).toBe('APROVADO')
  })

  it('aceita proposta via POST /planos/propostas/{id}/aceitar', async () => {
    const aceito = { ...plano, status: 'APROVADO' as const, propostaPendente: false }
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(aceito), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await aceitarProposta('prop-1')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/planos/propostas/prop-1/aceitar', {
      method: 'POST',
    })
  })

  it('descarta proposta via POST /planos/propostas/{id}/descartar', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

    await descartarProposta('prop-1')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/planos/propostas/prop-1/descartar', {
      method: 'POST',
    })
  })

  it('adiciona bloco via POST /planos/{id}/blocos', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(plano), {
        status: 201,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await adicionarBloco('p-1', 't-2')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/planos/p-1/blocos', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ tarefaId: 't-2' }),
    })
  })

  it('remove bloco via DELETE /planos/{id}/blocos/{blocoId}', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 204 }))

    await removerBloco('p-1', 'b-1')

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/planos/p-1/blocos/b-1', {
      method: 'DELETE',
    })
  })

  it('propaga 401 quando o refresh falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Não autorizado', detail: 'Sessão expirada.' }), {
        status: 401,
      }),
    )
    await expect(gerarPlano('2026-10-20')).rejects.toMatchObject({ status: 401 })
  })

  it('propaga 409 de versão ao aprovar', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Conflito', detail: 'Versão desatualizada.' }), {
        status: 409,
      }),
    )
    await expect(aprovarPlano('p-1')).rejects.toMatchObject({
      status: 409,
      message: 'Versão desatualizada.',
    })
  })

  it('propaga 500', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Erro interno' }), { status: 500 }),
    )
    await expect(gerarPlano('2026-10-20')).rejects.toMatchObject({ status: 500 })
  })

  it('rejeita HTML da SPA e JSON inválido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html><html><div id="root"></div></html>', {
        status: 200,
        headers: { 'Content-Type': 'text/html' },
      }),
    )
    await expect(gerarPlano('2026-10-20')).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )
    await expect(gerarPlano('2026-10-20')).rejects.toThrow()
  })
})

describe('dividirBloco', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('faz POST em /planos/{id}/blocos/{blocoId}/dividir e devolve o plano', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(plano), { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )

    expect(await dividirBloco('p-1', 'b-1')).toEqual(plano)
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/planos/p-1/blocos/b-1/dividir', { method: 'POST' })
  })

  it.each([400, 401, 404, 409, 500])('propaga %i como ApiError', async (status) => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Bloco não pode ser dividido', detail: 'Não dá.' }), { status }),
    )

    await expect(dividirBloco('p-1', 'b-1')).rejects.toMatchObject({ status, message: 'Não dá.' })
  })

  it('rejeita HTML do proxy', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
    )

    await expect(dividirBloco('p-1', 'b-1')).rejects.toBeInstanceOf(ApiError)
  })
})

describe('listarDatasDaProposta', () => {
  const responder = (porData: Record<string, string>) =>
    vi.mocked(apiClient.apiFetch).mockImplementation(async (url) => {
      const data = new URL(String(url), 'http://x').searchParams.get('data')!
      return porData[data]
        ? new Response(JSON.stringify({ ...plano, data, propostaId: porData[data] }), {
            headers: { 'Content-Type': 'application/json' },
          })
        : new Response(null, { status: 404 })
    })

  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('deveDevolverSoOsDiasDaPropostaAtravessandoAViradaDoAno', async () => {
    responder({ '2026-12-31': 'pr-1', '2027-01-01': 'pr-2', '2027-01-02': 'pr-1' })

    await expect(listarDatasDaProposta('2026-12-31', 'pr-1', 4)).resolves.toEqual(['2026-12-31', '2027-01-02'])
    expect(apiClient.apiFetch).toHaveBeenCalledTimes(4)
  })

  it('deveOlharNoMaximo14DiasPorPadrao', async () => {
    responder({})

    await expect(listarDatasDaProposta('2026-10-20', 'pr-1')).resolves.toEqual([])
    expect(apiClient.apiFetch).toHaveBeenCalledTimes(14)
  })

  it('devePropagarOErroEPararNoPrimeiroDiaQueFalha', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response(null, { status: 500 }))

    await expect(listarDatasDaProposta('2026-10-20', 'pr-1')).rejects.toMatchObject({ status: 500 })
    expect(apiClient.apiFetch).toHaveBeenCalledTimes(1)
  })
})

describe('erros das ações do plano', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it.each([
    ['gerar', () => gerarPlano('2026-10-20')],
    ['aceitar proposta', () => aceitarProposta('pr-1')],
    ['descartar proposta', () => descartarProposta('pr-1')],
    ['adicionar tarefa', () => adicionarBloco('p-1', 't-1')],
    ['adicionar hábito', () => adicionarBlocoHabito('p-1', 'h-1')],
    ['remover bloco', () => removerBloco('p-1', 'b-1')],
  ])('deveLancarApiErrorComStatusEDetalheAo %s', async (_nome, acao) => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ detail: 'Plano mudou.' }), {
        status: 409,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )

    const erro = await acao().catch((e: unknown) => e)

    expect(erro).toBeInstanceOf(ApiError)
    expect(erro).toMatchObject({ status: 409, message: 'Plano mudou.' })
  })

  it('deveAdicionarHabitoEnviandoSoOHabitoId', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify(plano), { headers: { 'Content-Type': 'application/json' } }),
    )

    await expect(adicionarBlocoHabito('p-1', 'h-1')).resolves.toEqual(plano)
    expect(apiClient.apiFetch).toHaveBeenCalledWith(
      '/planos/p-1/blocos',
      expect.objectContaining({ method: 'POST', body: JSON.stringify({ habitoId: 'h-1' }) }),
    )
  })
})
