import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as habitoApi from '../habito/api/habitoApi'
import * as projetoApi from '../projeto/api/projetoApi'
import * as tarefaApi from '../tarefa/api/tarefaApi'
import { habito, pagina, projeto } from '../test/paletaFixtures'
import { tarefa } from '../test/revisaoFixtures'
import { carregarItensPaleta, normalizar } from './buscaPaleta'

vi.mock('../tarefa/api/tarefaApi', () => ({ listarTarefas: vi.fn() }))
vi.mock('../projeto/api/projetoApi', () => ({ listarProjetos: vi.fn() }))
vi.mock('../habito/api/habitoApi', () => ({ listarHabitos: vi.fn(), listarHabitosDoDia: vi.fn() }))

const t1 = tarefa({ id: 't-1' })
const p1 = projeto({ id: 'p-1' })
const h1 = habito({ id: 'h-1' })

beforeEach(() => {
  vi.mocked(tarefaApi.listarTarefas).mockReset().mockResolvedValue(pagina([t1]))
  vi.mocked(projetoApi.listarProjetos).mockReset().mockResolvedValue(pagina([p1]))
  vi.mocked(habitoApi.listarHabitos).mockReset().mockResolvedValue(pagina([h1]))
  vi.mocked(habitoApi.listarHabitosDoDia).mockReset().mockResolvedValue([])
})

describe('normalizar', () => {
  it('deveIgnorarAcentosEMaiusculas', () => {
    expect(normalizar('Relatório ÀÇÃO')).toBe('relatorio acao')
  })
})

describe('carregarItensPaleta', () => {
  it('deveCarregarAsTresListasSomenteNoEscopoDaBusca', async () => {
    const itens = await carregarItensPaleta()

    expect(itens).toEqual({ tarefas: [t1], projetos: [p1], habitos: [h1], feitosHoje: new Set(), incompleto: false })
    const filtroTarefas = vi.mocked(tarefaApi.listarTarefas).mock.calls[0][0]
    expect([...(filtroTarefas?.status ?? [])].sort()).toEqual(['ATRASADA', 'EM_PROGRESSO', 'PENDENTE'])
    expect(filtroTarefas?.incluirDeletadas).toBeFalsy()
    expect(filtroTarefas?.somenteRaizes).toBeFalsy()
    expect(filtroTarefas?.size).toBe(100)
    expect(vi.mocked(projetoApi.listarProjetos).mock.calls[0][0]).toMatchObject({ status: 'ATIVO', size: 100 })
    expect(vi.mocked(habitoApi.listarHabitos).mock.calls[0]?.[0]?.incluirDeletadas).toBeFalsy()
  })

  it('deveDevolverListasVaziasSemMarcarIncompleto', async () => {
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue(pagina([], 0))
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue(pagina([], 0))
    vi.mocked(habitoApi.listarHabitos).mockResolvedValue(pagina([], 0))

    await expect(carregarItensPaleta()).resolves.toEqual({
      tarefas: [],
      projetos: [],
      habitos: [],
      feitosHoje: new Set(),
      incompleto: false,
    })
  })

  it('deveJuntarTodasAsPaginas', async () => {
    const t2 = tarefa({ id: 't-2' })
    const t3 = tarefa({ id: 't-3' })
    vi.mocked(tarefaApi.listarTarefas).mockImplementation(async (filtro) =>
      pagina([[t1, t2, t3][filtro?.page ?? 0]], 3, filtro?.page ?? 0),
    )

    const itens = await carregarItensPaleta()

    expect(itens.tarefas.map((t) => t.id)).toEqual(['t-1', 't-2', 't-3'])
    expect(tarefaApi.listarTarefas).toHaveBeenCalledTimes(3)
  })

  it('deveDeduplicarPorIdOItemRepetidoEntrePaginas', async () => {
    const t2 = tarefa({ id: 't-2' })
    vi.mocked(tarefaApi.listarTarefas).mockImplementation(async (filtro) =>
      pagina(filtro?.page ? [t1, t2] : [t1], 2, filtro?.page ?? 0),
    )

    const itens = await carregarItensPaleta()

    expect(itens.tarefas.map((t) => t.id)).toEqual(['t-1', 't-2'])
  })

  it('deveMarcarIncompletoQuandoAListaDoDiaFalha', async () => {
    vi.mocked(habitoApi.listarHabitosDoDia).mockRejectedValue(new ApiError(500, 'x'))

    await expect(carregarItensPaleta()).resolves.toMatchObject({ feitosHoje: null, incompleto: true })
  })

  it.each([
    ['erro 500', new ApiError(500, 'falhou')],
    ['401 sem refresh', new ApiError(401, 'sessão expirada')],
    ['HTML do proxy', new SyntaxError(`Unexpected token '<', "<!doctype"... is not valid JSON`)],
  ])('deveManterOsOutrosTiposQuandoUmaListaFalha: %s', async (_nome, erro) => {
    vi.mocked(projetoApi.listarProjetos).mockRejectedValue(erro)

    await expect(carregarItensPaleta()).resolves.toEqual({
      tarefas: [t1],
      projetos: [],
      habitos: [h1],
      feitosHoje: new Set(),
      incompleto: true,
    })
  })

  it('deveResolverVazioEIncompletoQuandoTodasFalham', async () => {
    vi.mocked(tarefaApi.listarTarefas).mockRejectedValue(new ApiError(500, 'x'))
    vi.mocked(projetoApi.listarProjetos).mockRejectedValue(new ApiError(500, 'x'))
    vi.mocked(habitoApi.listarHabitos).mockRejectedValue(new ApiError(500, 'x'))

    await expect(carregarItensPaleta()).resolves.toEqual({
      tarefas: [],
      projetos: [],
      habitos: [],
      feitosHoje: new Set(),
      incompleto: true,
    })
  })
})
