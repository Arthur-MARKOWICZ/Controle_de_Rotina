// Rede de segurança da issue #213: fixa o comportamento atual antes da quebra do arquivo.
import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as capacidadeOverrideApi from '../capacidade/api/capacidadeOverrideApi'
import * as capacidadeResolvidaApi from '../capacidade/api/capacidadeResolvidaApi'
import * as execucaoApi from '../execucao/api/execucaoApi'
import type { ExecucaoResponse, ItemExecucaoResponse } from '../execucao/api/execucaoApi'
import * as planoApi from '../planner/api/planoApi'
import type { PlanoResponse } from '../planner/api/planoApi'
import * as projetoApi from '../projeto/api/projetoApi'
import * as reservaApi from '../projeto/api/reservaProjetoApi'
import * as tarefaApi from '../tarefa/api/tarefaApi'
import { usePlanoDoDia } from './usePlanoDoDia'

const toastMocks = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
const confirmMocks = vi.hoisted(() => ({ confirm: vi.fn().mockResolvedValue(true) }))

vi.mock('../feedback/ToastProvider', () => ({ useToast: () => toastMocks }))
vi.mock('../feedback/useConfirmDialog', () => ({
  useConfirmDialog: () => ({ confirm: confirmMocks.confirm, dialog: null }),
}))
vi.mock('../layout/QuickAddContext', () => ({
  useQuickAdd: () => ({ abrir: vi.fn(), assinarCriada: () => () => undefined }),
}))
vi.mock('../xp/XpProgressContext', () => ({
  useXpProgress: () => ({
    progresso: { xpTotal: 0, nivel: 1, xpNoNivel: 0, xpParaProximoNivel: 10 },
    aplicarProgresso: vi.fn(),
  }),
}))
vi.mock('../planner/api/planoApi', () => ({
  buscarPlano: vi.fn(),
  gerarPlano: vi.fn(),
  aprovarPlano: vi.fn(),
  aceitarProposta: vi.fn(),
  descartarProposta: vi.fn(),
  adicionarBloco: vi.fn(),
  adicionarBlocoHabito: vi.fn(),
  removerBloco: vi.fn(),
  listarDatasDaProposta: vi.fn().mockResolvedValue([]),
}))
vi.mock('../capacidade/api/capacidadeResolvidaApi', () => ({
  consultarCapacidadeResolvida: vi.fn(),
}))
vi.mock('../capacidade/api/capacidadeOverrideApi', () => ({
  listarCapacidadesOverride: vi.fn(),
  criarCapacidadeOverride: vi.fn(),
  atualizarCapacidadeOverride: vi.fn(),
}))
vi.mock('../capacidade/api/capacidadeSemanalApi', () => ({
  listarCapacidadesSemanais: vi.fn(),
  criarCapacidadeSemanal: vi.fn(),
  atualizarCapacidadeSemanal: vi.fn(),
}))
vi.mock('../tarefa/api/tarefaApi', () => ({ listarTarefas: vi.fn() }))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../execucao/api/execucaoApi')>()
  return {
    ...actual,
    listarExecucoes: vi.fn(),
    iniciarExecucao: vi.fn(),
    concluirExecucao: vi.fn(),
    abortarExecucao: vi.fn(),
  }
})
vi.mock('../projeto/api/projetoApi', () => ({
  listarProjetos: vi.fn().mockResolvedValue({
    content: [],
    page: { size: 100, number: 0, totalElements: 0, totalPages: 0 },
  }),
}))
vi.mock('../projeto/api/reservaProjetoApi', () => ({
  listarReservas: vi.fn().mockResolvedValue([]),
}))
vi.mock('../planner/data', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../planner/data')>()
  return { ...actual, dataHojeIso: () => '2026-10-20' }
})

const blocoTarefa = {
  id: 'b-1',
  duracaoMinutos: 60,
  ordem: 1,
  tarefa: {
    id: 't-1',
    titulo: 'Estudar Spring',
    prioridade: 'ALTA' as const,
    status: 'PENDENTE' as const,
    duracaoMinutos: 60,
    prazo: '2026-10-22T15:00:00Z',
  },
}

const blocoHabito = {
  id: 'b-2',
  duracaoMinutos: 30,
  ordem: 2,
  origem: 'HABITO' as const,
  habitoId: 'h-1',
  habito: { id: 'h-1', titulo: 'Meditar' },
}

const planoRascunho = {
  id: 'p-1',
  data: '2026-10-20',
  versao: 1,
  status: 'RASCUNHO',
  temConflito: false,
  mensagem: null,
  propostaId: null,
  propostaPendente: false,
  geradoEm: '2026-10-20T09:00:00Z',
  createdAt: '2026-10-20T09:00:00Z',
  updatedAt: '2026-10-20T09:00:00Z',
  blocos: [blocoTarefa, blocoHabito],
} as unknown as PlanoResponse

const planoAprovado: PlanoResponse = { ...planoRascunho, status: 'APROVADO', versao: 2 }
const planoComProposta: PlanoResponse = {
  ...planoRascunho,
  propostaId: 'prop-1',
  propostaPendente: true,
}

const itemEmAndamento = {
  bloco: { id: 'b-1', duracaoMinutos: 60, ordem: 1 },
  tarefaResumo: null,
  execucao: {
    id: 'e-1',
    blocoPlanoId: 'b-1',
    status: 'EM_ANDAMENTO',
    iniciadoEm: '2026-10-20T10:00:00Z',
    concluidoEm: null,
    abortadoEm: null,
  },
} as unknown as ItemExecucaoResponse

const itemSemExecucao = {
  ...itemEmAndamento,
  execucao: { ...itemEmAndamento.execucao, id: null, status: 'NAO_INICIADO' },
} as unknown as ItemExecucaoResponse

const concluida = {
  id: 'e-1',
  blocoPlanoId: 'b-1',
  status: 'CONCLUIDA',
  iniciadoEm: '2026-10-20T10:00:00Z',
  concluidoEm: '2026-10-20T11:00:00Z',
  abortadoEm: null,
  xp: {
    ganhoNesteRequest: 10,
    eventos: [],
    progresso: { xpTotal: 10, nivel: 2, xpNoNivel: 0, xpParaProximoNivel: 20 },
  },
} as unknown as ExecucaoResponse

const paginaVazia = {
  content: [],
  page: { size: 100, number: 0, totalElements: 0, totalPages: 0 },
}

async function hookCarregado(plano: PlanoResponse, itens: ItemExecucaoResponse[] = []) {
  vi.mocked(planoApi.buscarPlano).mockResolvedValue(plano)
  vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({ planoAprovado: null, itens })
  const utils = renderHook(() => usePlanoDoDia())
  await waitFor(() => expect(utils.result.current.carregando).toBe(false))
  return utils
}

function adiado<T>() {
  let resolve!: (v: T) => void
  let reject!: (e: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

const falha = (titulo = 'Falhou') => new ApiError(500, titulo, titulo)

async function tentarDeNovo() {
  const [, opcoes] = toastMocks.error.mock.calls.at(-1)!
  expect(opcoes.action.label).toBe('Tentar de novo')
  await act(async () => opcoes.action.onClick())
}

const planoSoTarefa = { ...planoRascunho, blocos: [blocoTarefa] } as PlanoResponse

describe('usePlanoDoDia — caracterização', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    confirmMocks.confirm.mockResolvedValue(true)
    vi.mocked(planoApi.listarDatasDaProposta).mockResolvedValue([])
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue(paginaVazia)
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue(paginaVazia)
    vi.mocked(reservaApi.listarReservas).mockResolvedValue([])
    vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockResolvedValue([
      { data: '2026-10-20', horas: 4, origem: 'SEMANAL', minutosOcupados: 0 },
    ])
    vi.mocked(capacidadeOverrideApi.listarCapacidadesOverride).mockResolvedValue([])
  })

  describe('tentar de novo', () => {
    it('deveGerarNovamente', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.gerarPlano)
        .mockRejectedValueOnce(falha())
        .mockResolvedValue({ ...planoRascunho, versao: 9 })

      await act(() => result.current.handleGerar())
      await tentarDeNovo()

      expect(result.current.plano?.versao).toBe(9)
    })

    it('deveCarregarODiaDaPropostaNovamente', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.buscarPlano)
        .mockRejectedValueOnce(falha())
        .mockResolvedValue({ ...planoRascunho, data: '2026-10-21' })

      await act(() => result.current.handleSelecionarDiaProposta('2026-10-21'))
      expect(result.current.dataSelecionada).toBe('2026-10-20')
      expect(result.current.trocandoDia).toBe(false)
      await tentarDeNovo()

      expect(result.current.dataSelecionada).toBe('2026-10-21')
    })

    it('deveSalvarCapacidadeDeHojeNovamente', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(capacidadeOverrideApi.criarCapacidadeOverride)
        .mockRejectedValueOnce(falha())
        .mockResolvedValue({} as never)

      await act(() => result.current.handleSalvarCapacidadeHoje(2))
      await tentarDeNovo()

      expect(capacidadeOverrideApi.criarCapacidadeOverride).toHaveBeenCalledTimes(2)
      expect(result.current.ctaGerarAposCapacidade).toBe(true)
    })

    it.each([
      ['aceitar', 'handleAceitarProposta', 'aceitarProposta'],
      ['descartar', 'handleDescartarProposta', 'descartarProposta'],
    ] as const)('devePedirConfirmacaoEChamarDeNovoAo%s', async (_nome, acao, api) => {
      const { result } = await hookCarregado(planoComProposta)
      vi.mocked(planoApi[api])
        .mockRejectedValueOnce(falha())
        .mockResolvedValue(planoAprovado as never)

      await act(() => result.current[acao]())
      await tentarDeNovo()

      expect(planoApi[api]).toHaveBeenCalledTimes(2)
      expect(confirmMocks.confirm).toHaveBeenCalledTimes(2)
    })

    it('deveAprovarNovamente', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.aprovarPlano)
        .mockRejectedValueOnce(falha())
        .mockResolvedValue(planoAprovado)

      await act(() => result.current.handleAprovar())
      await tentarDeNovo()

      expect(result.current.plano?.status).toBe('APROVADO')
    })

    it('deveRecarregarODiaQuandoExecucoesDoPlanoAprovadoFalham', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.aprovarPlano).mockResolvedValue(planoAprovado)
      vi.mocked(execucaoApi.listarExecucoes)
        .mockRejectedValueOnce(falha())
        .mockResolvedValue({ planoAprovado: null, itens: [itemEmAndamento] })

      await act(() => result.current.handleAprovar())
      expect(result.current.plano?.status).toBe('APROVADO')
      expect(result.current.itensExecucao).toEqual([])
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoAprovado)
      await tentarDeNovo()

      expect(result.current.itensExecucao).toEqual([itemEmAndamento])
    })

    it.each([
      ['TAREFA', 'adicionarBloco', 't-9'],
      ['HABITO', 'adicionarBlocoHabito', 'h-9'],
    ] as const)('deveAdicionarNovamente %s', async (tipo, api, id) => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi[api])
        .mockRejectedValueOnce(falha())
        .mockResolvedValue({ ...planoRascunho, versao: 7 })

      await act(() => result.current.handleAdicionarOmitido({ tipo, id, titulo: 'X' } as never))
      expect(result.current.tarefaEmAdicao).toBeNull()
      await tentarDeNovo()

      expect(planoApi[api]).toHaveBeenLastCalledWith('p-1', id)
      expect(result.current.plano?.versao).toBe(7)
    })

    it('deveRestaurarOBlocoERemoverNovamente', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.removerBloco).mockRejectedValueOnce(falha()).mockResolvedValue(undefined as never)

      await act(() => result.current.handleRemover('b-1'))
      expect(result.current.plano?.blocos.map((b) => b.id)).toEqual(['b-1', 'b-2'])
      expect(result.current.pendentes.size).toBe(0)
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoRascunho, blocos: [blocoHabito] } as PlanoResponse)
      await tentarDeNovo()

      expect(planoApi.removerBloco).toHaveBeenCalledTimes(2)
      expect(result.current.plano?.blocos.map((b) => b.id)).toEqual(['b-2'])
    })

    it.each([
      ['iniciar', 'iniciarExecucao', itemSemExecucao],
      ['concluir', 'concluirExecucao', itemEmAndamento],
      ['abortar', 'abortarExecucao', itemEmAndamento],
    ] as const)('deveRestaurarOItemERepetir %s', async (nome, api, item) => {
      const { result } = await hookCarregado(planoAprovado, [item])
      vi.mocked(execucaoApi[api]).mockRejectedValueOnce(falha()).mockResolvedValue(concluida)
      const acao = { iniciar: 'handleIniciar', concluir: 'handleConcluir', abortar: 'handleAbortar' } as const

      await act(async () => {
        await result.current[acao[nome]](item)
      })
      expect(result.current.itensExecucao).toEqual([item])
      expect(result.current.pendentes.size).toBe(0)
      await tentarDeNovo()

      expect(execucaoApi[api]).toHaveBeenCalledTimes(2)
      expect(result.current.itensExecucao[0].execucao.status).toBe('CONCLUIDA')
    })
  })

  describe('resposta velha é descartada', () => {
    it('deveIgnorarDiaAnteriorQuandoOutroDiaJaCarregou', async () => {
      const { result } = await hookCarregado(planoRascunho)
      const velho = adiado<PlanoResponse>()
      vi.mocked(planoApi.buscarPlano)
        .mockReturnValueOnce(velho.promise)
        .mockResolvedValue({ ...planoRascunho, data: '2026-10-22' })

      act(() => void result.current.handleSelecionarDiaProposta('2026-10-21'))
      await act(() => result.current.handleSelecionarDiaProposta('2026-10-22'))
      await act(async () => velho.resolve({ ...planoRascunho, data: '2026-10-21' }))

      expect(result.current.dataSelecionada).toBe('2026-10-22')
      expect(result.current.plano?.data).toBe('2026-10-22')
      expect(result.current.trocandoDia).toBe(false)
    })

    it('naoDeveMostrarErroDeDiaJaSubstituido', async () => {
      const { result } = await hookCarregado(planoRascunho)
      const velho = adiado<PlanoResponse>()
      vi.mocked(planoApi.buscarPlano)
        .mockReturnValueOnce(velho.promise)
        .mockResolvedValue({ ...planoRascunho, data: '2026-10-22' })

      act(() => void result.current.handleSelecionarDiaProposta('2026-10-21'))
      await act(() => result.current.handleSelecionarDiaProposta('2026-10-22'))
      await act(async () => velho.reject(falha()))

      expect(toastMocks.error).not.toHaveBeenCalled()
    })

    it('deveIgnorarGeracaoQuandoCapacidadeDeHojeEMaisNova', async () => {
      const { result } = await hookCarregado(planoRascunho)
      const velho = adiado<PlanoResponse>()
      vi.mocked(planoApi.gerarPlano).mockReturnValue(velho.promise)
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoRascunho, versao: 5 })

      act(() => void result.current.handleGerar())
      await act(() => result.current.handleSalvarCapacidadeHoje(2))
      await act(async () => velho.resolve({ ...planoRascunho, versao: 3 }))

      expect(result.current.plano?.versao).toBe(5)
      expect(result.current.gerando).toBe(false)
    })

    it('deveIgnorarAdicaoQuandoGeracaoEMaisNova', async () => {
      const { result } = await hookCarregado(planoRascunho)
      const velho = adiado<PlanoResponse>()
      vi.mocked(planoApi.adicionarBloco).mockReturnValue(velho.promise)
      vi.mocked(planoApi.gerarPlano).mockResolvedValue({ ...planoRascunho, versao: 8 })

      act(() => void result.current.handleAdicionarOmitido({ tipo: 'TAREFA', id: 't-9', titulo: 'X' } as never))
      await act(() => result.current.handleGerar())
      await act(async () => velho.resolve({ ...planoRascunho, versao: 2 }))

      expect(result.current.plano?.versao).toBe(8)
    })
  })

  describe('remoção', () => {
    it('deveReconciliarUmaSoVezQuandoDuasRemocoesEstaoEmVoo', async () => {
      const { result } = await hookCarregado(planoRascunho)
      const primeira = adiado<void>()
      const segunda = adiado<void>()
      vi.mocked(planoApi.removerBloco)
        .mockReturnValueOnce(primeira.promise as never)
        .mockReturnValueOnce(segunda.promise as never)
      vi.mocked(planoApi.buscarPlano).mockClear()

      act(() => void result.current.handleRemover('b-1'))
      act(() => void result.current.handleRemover('b-2'))
      await act(async () => primeira.resolve())
      expect(planoApi.buscarPlano).not.toHaveBeenCalled()
      await act(async () => segunda.resolve())

      expect(planoApi.buscarPlano).toHaveBeenCalledTimes(1)
    })

    it('deveManterListaOtimistaQuandoReconciliacaoFalha', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.removerBloco).mockResolvedValue(undefined as never)
      vi.mocked(planoApi.buscarPlano).mockRejectedValue(falha())

      await act(() => result.current.handleRemover('b-1'))

      expect(result.current.plano?.blocos.map((b) => b.id)).toEqual(['b-2'])
      expect(toastMocks.error).not.toHaveBeenCalled()
    })
  })

  describe('cargas secundárias com falha', () => {
    it('deveUsarMensagemPadraoQuandoCargaInicialFalhaSemError', async () => {
      vi.mocked(planoApi.buscarPlano).mockRejectedValue('x')
      const { result } = renderHook(() => usePlanoDoDia())

      await waitFor(() => expect(result.current.carregando).toBe(false))

      expect(result.current.erro).toBe('Não foi possível carregar o plano.')
      expect(result.current.plano).toBeNull()
    })

    it('deveZerarDatasExplicacaoEElegiveisSemAvisar', async () => {
      vi.mocked(planoApi.listarDatasDaProposta).mockRejectedValue(falha())
      vi.mocked(reservaApi.listarReservas).mockRejectedValue(falha())
      vi.mocked(tarefaApi.listarTarefas).mockRejectedValue(falha())

      const { result } = await hookCarregado(planoComProposta)

      await waitFor(() => expect(result.current.datasProposta).toEqual([]))
      expect(result.current.explicacaoReservas).toBeNull()
      expect(result.current.elegiveis).toEqual([])
      expect(result.current.carregandoElegiveis).toBe(false)
      expect(toastMocks.error).not.toHaveBeenCalled()
    })

    it('deveRecarregarSoAsExecucoesDePlanoAprovado', async () => {
      const { result } = await hookCarregado(planoAprovado)
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({ planoAprovado: null, itens: [itemEmAndamento] })

      await act(() => result.current.recarregarExecucoes())

      expect(result.current.itensExecucao).toEqual([itemEmAndamento])
    })

    it('naoDeveListarExecucoesDeRascunho', async () => {
      const { result } = await hookCarregado(planoSoTarefa)

      await act(() => result.current.recarregarExecucoes())

      expect(execucaoApi.listarExecucoes).not.toHaveBeenCalled()
    })
  })
})
