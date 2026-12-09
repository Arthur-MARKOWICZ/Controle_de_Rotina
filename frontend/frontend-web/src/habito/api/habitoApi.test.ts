import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import * as apiClient from '../../auth/session/apiClient'
import {
  atualizarHabito,
  buscarHistoricoHabito,
  buscarPanoramaHabitos,
  buscarHistoricoMetrica,
  definirValorMetrica,
  lancarMetrica,
  type MetricaDia,
  buscarHabito,
  concluirHabitoDireto,
  criarHabito,
  excluirHabito,
  iniciarHabitoAvulso,
  listarHabitos,
  listarHabitosDoDia,
  pausarHabito,
  reativarHabito,
  restaurarHabito,
  type HabitoResponse,
} from './habitoApi'

vi.mock('../../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../auth/session/apiClient')>()
  return {
    ...actual,
    apiFetch: vi.fn(),
  }
})

const habito: HabitoResponse = {
  id: 'h-1',
  titulo: 'Correr',
  descricao: null,
  duracaoMinutos: 30,
  diasSemana: ['SEGUNDA', 'QUARTA'],
  horarioPreferencial: '07:00:00',
  status: 'ATIVO',
  streakAtual: 4,
  melhorStreak: 10,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

const pagina = {
  content: [habito],
  page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
}

function jsonRes(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function problemRes(status: number, title: string, detail: string) {
  return new Response(JSON.stringify({ title, detail, status }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

describe('habitoApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('lista hábitos via GET /habitos (2xx)', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes(pagina))

    const resultado = await listarHabitos({ status: 'ATIVO', page: 0, size: 20 })

    const [url] = vi.mocked(apiClient.apiFetch).mock.calls[0]
    expect(url).toContain('/habitos?')
    expect(url).toContain('status=ATIVO')
    expect(resultado.content[0].titulo).toBe('Correr')
  })

  it('propaga 400 com detail do ProblemDetail', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(400, 'Requisição inválida', 'título é obrigatório.'),
    )

    await expect(
      criarHabito({ titulo: '', duracaoMinutos: 30, diasSemana: ['SEGUNDA'] }),
    ).rejects.toMatchObject({
      status: 400,
      message: 'título é obrigatório.',
    })
    await expect(
      criarHabito({ titulo: '', duracaoMinutos: 30, diasSemana: ['SEGUNDA'] }),
    ).rejects.toBeInstanceOf(ApiError)
  })

  it('propaga 401 quando o refresh da sessão falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(401, 'Não autorizado', 'Não autenticado. Faça login novamente.'),
    )

    await expect(listarHabitos()).rejects.toMatchObject({
      status: 401,
      message: 'Não autenticado. Faça login novamente.',
    })
  })

  it('propaga 404 ao buscar hábito inexistente', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(404, 'Não encontrado', 'Hábito não encontrado.'),
    )

    await expect(buscarHabito('h-sumiu')).rejects.toMatchObject({
      status: 404,
      message: 'Hábito não encontrado.',
    })
  })

  it('propaga 409 quando o hábito já está pausado', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(409, 'Conflito', 'Hábito já está pausado.'),
    )

    await expect(pausarHabito('h-1')).rejects.toMatchObject({
      status: 409,
      message: 'Hábito já está pausado.',
    })
  })

  it('propaga 500 com title quando não há detail', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Erro interno' }), {
        status: 500,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )

    await expect(reativarHabito('h-1')).rejects.toMatchObject({
      status: 500,
      message: 'Erro interno',
    })
  })

  it('rejeita HTML da SPA no lugar de JSON (proxy)', async () => {
    vi.mocked(apiClient.apiFetch).mockImplementation(
      async () =>
        new Response('<!doctype html><html><body><div id="root"></div></body></html>', {
          status: 200,
          headers: { 'Content-Type': 'text/html' },
        }),
    )

    await expect(listarHabitosDoDia('2026-11-11')).rejects.toMatchObject({
      status: 200,
      message: expect.stringMatching(/SPA|HTML/i),
    })
  })

  it('rejeita JSON inválido na resposta', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('não-é-json', {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await expect(listarHabitosDoDia()).rejects.toMatchObject({
      message: 'Resposta inválida da API (não é JSON).',
    })
  })

  it('cria, atualiza, exclui e restaura hábito', async () => {
    vi.mocked(apiClient.apiFetch)
      .mockResolvedValueOnce(jsonRes(habito, 201))
      .mockResolvedValueOnce(jsonRes({ ...habito, titulo: 'Correr 5km' }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(jsonRes(habito))

    await criarHabito({ titulo: 'Correr', duracaoMinutos: 30, diasSemana: ['SEGUNDA'] })
    await atualizarHabito('h-1', { titulo: 'Correr 5km' })
    await excluirHabito('h-1')
    await restaurarHabito('h-1')

    expect(vi.mocked(apiClient.apiFetch).mock.calls[0][0]).toBe('/habitos')
    expect(vi.mocked(apiClient.apiFetch).mock.calls[1][0]).toBe('/habitos/h-1')
    expect(vi.mocked(apiClient.apiFetch).mock.calls[2]).toEqual(['/habitos/h-1', { method: 'DELETE' }])
    expect(vi.mocked(apiClient.apiFetch).mock.calls[3][0]).toBe('/habitos/h-1/restore')
  })

  it('inicia e conclui hábito avulso com data', async () => {
    const execucao = {
      id: 'e-1',
      blocoPlanoId: 'b-1',
      status: 'EM_ANDAMENTO',
      iniciadoEm: '2026-11-11T15:00:00Z',
      concluidoEm: null,
      abortadoEm: null,
    }
    vi.mocked(apiClient.apiFetch)
      .mockResolvedValueOnce(jsonRes(execucao, 201))
      .mockResolvedValueOnce(jsonRes({ ...execucao, status: 'CONCLUIDO' }))

    await iniciarHabitoAvulso('h-1', '2026-11-11')
    await concluirHabitoDireto('h-1', '2026-11-11')

    expect(vi.mocked(apiClient.apiFetch).mock.calls[0][0]).toBe('/habitos/h-1/iniciar?data=2026-11-11')
    expect(vi.mocked(apiClient.apiFetch).mock.calls[1][0]).toBe(
      '/habitos/h-1/concluir-direto?data=2026-11-11',
    )
  })
})

describe('habitoApi — minutos no concluir direto e histórico', () => {
  const execucao = {
    id: 'e-1',
    blocoPlanoId: 'b-1',
    status: 'CONCLUIDO',
    iniciadoEm: '2026-11-11T15:00:00Z',
    concluidoEm: '2026-11-11T15:00:00Z',
    abortadoEm: null,
  }
  const dia = {
    data: '2026-11-11',
    minutosDedicados: 25,
    metaMinutos: 30,
    suficiente: false,
    origem: 'TIMER',
  }

  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('envia minutos no body JSON do concluir direto', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes(execucao))

    await concluirHabitoDireto('h-1', '2026-11-11', 20)

    const [url, init] = vi.mocked(apiClient.apiFetch).mock.calls[0]
    expect(url).toBe('/habitos/h-1/concluir-direto?data=2026-11-11')
    expect(init).toMatchObject({ method: 'POST', body: JSON.stringify({ minutos: 20 }) })
  })

  it('não envia body quando minutos não vem (compatível com clientes antigos)', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes(execucao))

    await concluirHabitoDireto('h-1')

    expect(vi.mocked(apiClient.apiFetch).mock.calls[0]).toEqual([
      '/habitos/h-1/concluir-direto',
      { method: 'POST' },
    ])
  })

  it('propaga 400 de minutos inválidos com a mensagem do servidor', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Minutos informados inválidos', status: 400 }), {
        status: 400,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )

    await expect(concluirHabitoDireto('h-1', undefined, 0)).rejects.toMatchObject({
      status: 400,
      message: 'Minutos informados inválidos',
    })
  })

  it('busca histórico com período (2xx)', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes([dia]))

    const resultado = await buscarHistoricoHabito('h-1', '2026-10-01', '2026-11-11')

    expect(vi.mocked(apiClient.apiFetch).mock.calls[0][0]).toBe(
      '/habitos/h-1/historico?dataDe=2026-10-01&dataAte=2026-11-11',
    )
    expect(resultado).toEqual([dia])
  })

  it('busca histórico sem query quando não há período', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes([]))

    expect(await buscarHistoricoHabito('h-1')).toEqual([])
    expect(vi.mocked(apiClient.apiFetch).mock.calls[0][0]).toBe('/habitos/h-1/historico')
  })

  it('propaga 400 de intervalo inválido no histórico', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(400, 'Intervalo inválido', 'dataAte deve ser maior ou igual a dataDe.'),
    )

    await expect(buscarHistoricoHabito('h-1', '2026-11-11', '2026-11-01')).rejects.toMatchObject({
      status: 400,
      message: 'dataAte deve ser maior ou igual a dataDe.',
    })
  })

  it('propaga 401 no histórico quando o refresh falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(401, 'Não autorizado', 'Não autenticado. Faça login novamente.'),
    )

    await expect(buscarHistoricoHabito('h-1')).rejects.toMatchObject({ status: 401 })
  })

  it('propaga 404 de hábito de outro usuário no histórico', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Hábito não encontrado', status: 404 }), {
        status: 404,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )

    await expect(buscarHistoricoHabito('h-x')).rejects.toMatchObject({
      status: 404,
      message: 'Hábito não encontrado',
    })
  })

  it('propaga 409 do concluir direto repetido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(409, 'Conflito', 'Execução já concluída.'),
    )

    await expect(concluirHabitoDireto('h-1', '2026-11-11', 30)).rejects.toMatchObject({
      status: 409,
      message: 'Execução já concluída.',
    })
  })

  it('usa mensagem padrão no 500 sem title/detail do histórico', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes({}, 500))

    await expect(buscarHistoricoHabito('h-1')).rejects.toMatchObject({
      status: 500,
      message: 'Não foi possível carregar o histórico.',
    })
  })

  it('propaga falha de rede/timeout do histórico', async () => {
    vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(buscarHistoricoHabito('h-1')).rejects.toThrow('Failed to fetch')
  })

  it('rejeita HTML do proxy no histórico', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html><html></html>', {
        status: 200,
        headers: { 'Content-Type': 'text/html' },
      }),
    )

    await expect(buscarHistoricoHabito('h-1')).rejects.toMatchObject({
      message: expect.stringMatching(/SPA|HTML/i),
    })
  })
})

describe('habitoApi — métrica', () => {
  const metrica: MetricaDia = {
    habitoId: 'h-1',
    data: '2026-11-11',
    valor: 17,
    metaDia: 20,
    estado: 'PARCIAL',
    superou: false,
    xpDoDia: 9,
    xpAnterior: 6,
    streakAtual: 2,
    melhorStreak: 4,
    progresso: { xpTotal: 100, nivel: 2, xpNoNivel: 10, xpParaProximoNivel: 90 },
  }

  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('lança POST /habitos/{id}/metrica/lancamentos com delta (2xx)', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes(metrica))

    const resultado = await lancarMetrica('h-1', 5)

    const [url, init] = vi.mocked(apiClient.apiFetch).mock.calls[0]
    expect(url).toBe('/habitos/h-1/metrica/lancamentos')
    expect(init?.method).toBe('POST')
    expect(JSON.parse(String(init?.body))).toEqual({ delta: 5 })
    expect(resultado.valor).toBe(17)
  })

  it('define o valor exato com PUT /habitos/{id}/metrica/dia (2xx)', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes({ ...metrica, valor: 25 }))

    const resultado = await definirValorMetrica('h-1', 25)

    const [url, init] = vi.mocked(apiClient.apiFetch).mock.calls[0]
    expect(url).toBe('/habitos/h-1/metrica/dia')
    expect(init?.method).toBe('PUT')
    expect(JSON.parse(String(init?.body))).toEqual({ valor: 25 })
    expect(resultado.valor).toBe(25)
  })

  it('propaga 400 com a mensagem do título ao lançar', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Delta inválido', status: 400 }), {
        status: 400,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )

    await expect(lancarMetrica('h-1', 0)).rejects.toMatchObject({
      status: 400,
      message: 'Delta inválido',
    })
  })

  it('propaga 401 quando o refresh falhou', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      problemRes(401, 'Não autorizado', 'Não autenticado. Faça login novamente.'),
    )

    await expect(lancarMetrica('h-1', 1)).rejects.toMatchObject({ status: 401 })
  })

  it('propaga 404 de hábito de outro usuário ao definir valor', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Hábito não encontrado', status: 404 }), {
        status: 404,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )

    await expect(definirValorMetrica('h-x', 3)).rejects.toMatchObject({
      status: 404,
      message: 'Hábito não encontrado',
    })
  })

  it('propaga 409 quando o hábito não é de métrica', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response(JSON.stringify({ title: 'Hábito não é de métrica', status: 409 }), {
        status: 409,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )

    await expect(lancarMetrica('h-1', 1)).rejects.toMatchObject({
      status: 409,
      message: 'Hábito não é de métrica',
    })
  })

  it('usa a mensagem padrão em 500 sem detalhe', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes({}, 500))

    await expect(lancarMetrica('h-1', 1)).rejects.toMatchObject({
      status: 500,
      message: 'Não foi possível registrar o lançamento.',
    })
  })

  it('propaga falha de rede/timeout sem engolir o erro', async () => {
    vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(definirValorMetrica('h-1', 3)).rejects.toThrow('Failed to fetch')
  })

  it('explica HTML do proxy na resposta do lançamento', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html><html></html>', { status: 200 }),
    )

    await expect(lancarMetrica('h-1', 1)).rejects.toBeInstanceOf(ApiError)
  })

  it('rejeita JSON inválido na resposta', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(new Response('{nao-json', { status: 200 }))

    await expect(definirValorMetrica('h-1', 1)).rejects.toMatchObject({
      message: 'Resposta inválida da API (não é JSON).',
    })
  })

  it('busca o histórico de métrica com e sem período (2xx)', async () => {
    const dia = { data: '2026-11-10', valor: 25, metaDia: 20, estado: 'COMPLETO', superou: true, xp: 10 }
    vi.mocked(apiClient.apiFetch).mockImplementation(async () => jsonRes([dia]))

    expect(await buscarHistoricoMetrica('h-1')).toEqual([dia])
    expect(vi.mocked(apiClient.apiFetch).mock.calls[0][0]).toBe('/habitos/h-1/metrica/historico')

    await buscarHistoricoMetrica('h-1', '2026-10-01', '2026-11-11')
    expect(vi.mocked(apiClient.apiFetch).mock.calls[1][0]).toBe(
      '/habitos/h-1/metrica/historico?dataDe=2026-10-01&dataAte=2026-11-11',
    )
  })

  it('propaga 400 de intervalo inválido e 404 no histórico de métrica', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      problemRes(400, 'Intervalo inválido', 'dataAte deve ser maior ou igual a dataDe.'),
    )
    await expect(buscarHistoricoMetrica('h-1', '2026-11-11', '2026-11-01')).rejects.toMatchObject({
      status: 400,
      message: 'dataAte deve ser maior ou igual a dataDe.',
    })

    vi.mocked(apiClient.apiFetch).mockResolvedValueOnce(
      new Response(JSON.stringify({ title: 'Hábito não encontrado', status: 404 }), {
        status: 404,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    )
    await expect(buscarHistoricoMetrica('h-x')).rejects.toMatchObject({ status: 404 })
  })

  it('explica HTML do proxy no histórico de métrica', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html><html></html>', { status: 200 }),
    )

    await expect(buscarHistoricoMetrica('h-1')).rejects.toBeInstanceOf(ApiError)
  })

  it('envia tipo, unidade e meta na criação sem duracaoMinutos', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes({ ...habito, tipo: 'METRICA' }, 201))

    await criarHabito({
      titulo: 'Ler',
      diasSemana: ['SEGUNDA'],
      tipo: 'METRICA',
      unidade: 'páginas',
      metaDiaria: 20,
    })

    const body = JSON.parse(String(vi.mocked(apiClient.apiFetch).mock.calls[0][1]?.body))
    expect(body).toMatchObject({ tipo: 'METRICA', unidade: 'páginas', metaDiaria: 20 })
    expect(body).not.toHaveProperty('duracaoMinutos')
  })
})

describe('habitoApi — panorama', () => {
  const item = {
    id: 'h-1',
    titulo: 'Correr',
    tipo: 'TEMPO',
    aderencia14d: 33,
    aderenciaAnterior14d: null,
    streakAtual: 0,
    melhorStreak: 4,
    diasSemCumprimento: 9,
    classificacao: 'PARADO',
  }

  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('busca o panorama (2xx) em /habitos/panorama', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes([item]))

    expect(await buscarPanoramaHabitos()).toEqual([item])
    expect(vi.mocked(apiClient.apiFetch).mock.calls[0][0]).toBe('/habitos/panorama')
  })

  it('devolve lista vazia quando não há hábitos ativos', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes([]))
    expect(await buscarPanoramaHabitos()).toEqual([])
  })

  it.each([
    [400, 'Requisição inválida'],
    [401, 'Não autorizado'],
    [404, 'Não encontrado'],
    [409, 'Conflito'],
  ])('propaga o %i do servidor com a mensagem do ProblemDetail', async (status, detalhe) => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(problemRes(status, 'Erro', detalhe))

    await expect(buscarPanoramaHabitos()).rejects.toMatchObject({ status, message: detalhe })
  })

  it('usa a mensagem padrão no 500 sem corpo útil', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(jsonRes({}, 500))

    await expect(buscarPanoramaHabitos()).rejects.toMatchObject({
      status: 500,
      message: 'Não foi possível carregar o histórico dos hábitos.',
    })
  })

  it('propaga falha de rede/timeout', async () => {
    vi.mocked(apiClient.apiFetch).mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(buscarPanoramaHabitos()).rejects.toThrow('Failed to fetch')
  })

  it('rejeita HTML do proxy', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html><html></html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
    )

    await expect(buscarPanoramaHabitos()).rejects.toMatchObject({ message: expect.stringMatching(/SPA|HTML/i) })
  })

  it('rejeita JSON inválido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('{nao-e-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )

    await expect(buscarPanoramaHabitos()).rejects.toBeInstanceOf(Error)
  })
})
