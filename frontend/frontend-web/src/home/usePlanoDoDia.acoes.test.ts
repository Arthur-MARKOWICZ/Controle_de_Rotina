import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as capacidadeOverrideApi from '../capacidade/api/capacidadeOverrideApi'
import * as capacidadeResolvidaApi from '../capacidade/api/capacidadeResolvidaApi'
import * as execucaoApi from '../execucao/api/execucaoApi'
import type { ExecucaoResponse, ItemExecucaoResponse } from '../execucao/api/execucaoApi'
import * as planoApi from '../planner/api/planoApi'
import type { PlanoResponse } from '../planner/api/planoApi'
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

describe('usePlanoDoDia — ações do plano e da execução', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    confirmMocks.confirm.mockResolvedValue(true)
    vi.mocked(planoApi.listarDatasDaProposta).mockResolvedValue([])
    vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockResolvedValue([
      { data: '2026-10-20', horas: 4, origem: 'SEMANAL', minutosOcupados: 0 },
    ] as never)
    vi.mocked(capacidadeOverrideApi.listarCapacidadesOverride).mockResolvedValue([])
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue(paginaVazia as never)
  })

  describe('concluir', () => {
    it('deveSomarXpEAvisarNivelQuandoConcluirRetornaXp', async () => {
      vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(concluida)
      const { result } = await hookCarregado(planoAprovado, [itemEmAndamento])

      await act(async () => {
        await result.current.handleConcluir(itemEmAndamento)
      })

      expect(execucaoApi.concluirExecucao).toHaveBeenCalledWith('e-1')
      expect(toastMocks.success).toHaveBeenCalledWith('+10 XP')
      expect(toastMocks.success).toHaveBeenCalledWith('Nível 2!')
      expect(result.current.xpGanhoSessao).toBe(10)
    })

    it('naoDeveChamarApiQuandoItemNaoTemExecucaoId', async () => {
      const { result } = await hookCarregado(planoAprovado, [itemSemExecucao])

      await act(async () => {
        await result.current.handleConcluir(itemSemExecucao)
      })

      expect(execucaoApi.concluirExecucao).not.toHaveBeenCalled()
      expect(result.current.xpGanhoSessao).toBe(0)
    })

    it('deveRestaurarItemEMostrarErroQuandoConcluirFalha', async () => {
      vi.mocked(execucaoApi.concluirExecucao).mockRejectedValue(new ApiError(500, 'Falha', 'Erro'))
      const { result } = await hookCarregado(planoAprovado, [itemEmAndamento])

      await act(async () => {
        await result.current.handleConcluir(itemEmAndamento)
      })

      expect(toastMocks.error).toHaveBeenCalledWith('Falha', expect.anything())
      expect(result.current.itensExecucao[0].execucao.status).toBe('EM_ANDAMENTO')
      expect(result.current.xpGanhoSessao).toBe(0)
    })

    it('naoDeveSomarXpDeSessaoQuandoGanhoEZero', async () => {
      const { result } = await hookCarregado(planoAprovado)

      act(() => result.current.somarXpGanhoSessao(0))
      expect(result.current.xpGanhoSessao).toBe(0)

      act(() => result.current.somarXpGanhoSessao(5))
      expect(result.current.xpGanhoSessao).toBe(5)
    })
  })

  describe('abortar', () => {
    it('deveAbortarQuandoUsuarioConfirma', async () => {
      vi.mocked(execucaoApi.abortarExecucao).mockResolvedValue({
        ...concluida,
        status: 'ABORTADA',
        xp: null,
      } as unknown as ExecucaoResponse)
      const { result } = await hookCarregado(planoAprovado, [itemEmAndamento])

      await act(async () => {
        await result.current.handleAbortar(itemEmAndamento)
      })

      expect(execucaoApi.abortarExecucao).toHaveBeenCalledWith('e-1')
    })

    it('naoDeveAbortarQuandoUsuarioCancelaAConfirmacao', async () => {
      confirmMocks.confirm.mockResolvedValue(false)
      const { result } = await hookCarregado(planoAprovado, [itemEmAndamento])

      await act(async () => {
        await result.current.handleAbortar(itemEmAndamento)
      })

      expect(execucaoApi.abortarExecucao).not.toHaveBeenCalled()
      expect(result.current.itensExecucao[0].execucao.status).toBe('EM_ANDAMENTO')
    })

    it('naoDeveAbortarNemPerguntarQuandoItemNaoTemExecucaoId', async () => {
      const { result } = await hookCarregado(planoAprovado, [itemSemExecucao])

      await act(async () => {
        await result.current.handleAbortar(itemSemExecucao)
      })

      expect(confirmMocks.confirm).not.toHaveBeenCalled()
      expect(execucaoApi.abortarExecucao).not.toHaveBeenCalled()
    })

    it('deveMostrarErroQuandoAbortarFalha', async () => {
      vi.mocked(execucaoApi.abortarExecucao).mockRejectedValue(new Error('rede caiu'))
      const { result } = await hookCarregado(planoAprovado, [itemEmAndamento])

      await act(async () => {
        await result.current.handleAbortar(itemEmAndamento)
      })

      expect(toastMocks.error).toHaveBeenCalledWith('rede caiu', expect.anything())
      expect(result.current.itensExecucao[0].execucao.status).toBe('EM_ANDAMENTO')
    })
  })

  describe('proposta', () => {
    it('deveAceitarPropostaEAplicarPlanoAprovado', async () => {
      vi.mocked(planoApi.aceitarProposta).mockResolvedValue(planoAprovado)
      const { result } = await hookCarregado(planoComProposta)

      await act(async () => {
        await result.current.handleAceitarProposta()
      })

      expect(planoApi.aceitarProposta).toHaveBeenCalledWith('prop-1')
      expect(result.current.plano?.status).toBe('APROVADO')
      expect(result.current.resolvendoProposta).toBe(false)
    })

    it('naoDeveAceitarPropostaQuandoUsuarioCancela', async () => {
      confirmMocks.confirm.mockResolvedValue(false)
      const { result } = await hookCarregado(planoComProposta)

      await act(async () => {
        await result.current.handleAceitarProposta()
      })

      expect(planoApi.aceitarProposta).not.toHaveBeenCalled()
      expect(result.current.plano?.status).toBe('RASCUNHO')
    })

    it('deveMostrarErroENaoMudarPlanoQuandoAceitarPropostaFalha', async () => {
      vi.mocked(planoApi.aceitarProposta).mockRejectedValue(
        new ApiError(409, 'Proposta expirada', 'Conflito'),
      )
      const { result } = await hookCarregado(planoComProposta)

      await act(async () => {
        await result.current.handleAceitarProposta()
      })

      expect(toastMocks.error).toHaveBeenCalledWith('Proposta expirada', expect.anything())
      expect(result.current.plano?.status).toBe('RASCUNHO')
    })

    it('naoDeveAceitarNemDescartarSemPropostaPendente', async () => {
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleAceitarProposta()
        await result.current.handleDescartarProposta()
      })

      expect(confirmMocks.confirm).not.toHaveBeenCalled()
      expect(planoApi.aceitarProposta).not.toHaveBeenCalled()
      expect(planoApi.descartarProposta).not.toHaveBeenCalled()
    })

    it('deveDescartarPropostaERecarregarODia', async () => {
      vi.mocked(planoApi.descartarProposta).mockResolvedValue(undefined)
      const { result } = await hookCarregado(planoComProposta)
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoAprovado)

      await act(async () => {
        await result.current.handleDescartarProposta()
      })

      expect(planoApi.descartarProposta).toHaveBeenCalledWith('prop-1')
      expect(result.current.plano?.status).toBe('APROVADO')
    })

    it('deveMostrarErroQuandoDescartarPropostaFalha', async () => {
      vi.mocked(planoApi.descartarProposta).mockRejectedValue(new Error('indisponível'))
      const { result } = await hookCarregado(planoComProposta)

      await act(async () => {
        await result.current.handleDescartarProposta()
      })

      expect(toastMocks.error).toHaveBeenCalledWith('indisponível', expect.anything())
      expect(result.current.plano?.propostaPendente).toBe(true)
    })
  })

  describe('remover e desfazer', () => {
    it('deveRemoverBlocoDeTarefaEReadicionarAoDesfazer', async () => {
      vi.mocked(planoApi.removerBloco).mockResolvedValue(undefined)
      vi.mocked(planoApi.adicionarBloco).mockResolvedValue(planoRascunho)
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleRemover('b-1')
      })
      const desfazer = toastMocks.success.mock.calls[0][1].action.onClick as () => void
      await act(async () => {
        desfazer()
      })

      expect(planoApi.removerBloco).toHaveBeenCalledWith('p-1', 'b-1')
      expect(planoApi.adicionarBloco).toHaveBeenCalledWith('p-1', 't-1')
    })

    it('deveReadicionarHabitoAoDesfazerRemocaoDeBlocoDeHabito', async () => {
      vi.mocked(planoApi.removerBloco).mockResolvedValue(undefined)
      vi.mocked(planoApi.adicionarBlocoHabito).mockResolvedValue(planoRascunho)
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleRemover('b-2')
      })
      const desfazer = toastMocks.success.mock.calls[0][1].action.onClick as () => void
      await act(async () => {
        desfazer()
      })

      expect(planoApi.adicionarBlocoHabito).toHaveBeenCalledWith('p-1', 'h-1')
      expect(planoApi.adicionarBloco).not.toHaveBeenCalled()
    })

    it('naoDeveRemoverQuandoBlocoNaoExisteNoPlano', async () => {
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleRemover('inexistente')
      })

      expect(planoApi.removerBloco).not.toHaveBeenCalled()
      expect(result.current.plano?.blocos).toHaveLength(2)
    })

    it('naoDeveRemoverQuandoPlanoJaFoiAprovado', async () => {
      const { result } = await hookCarregado(planoAprovado)

      await act(async () => {
        await result.current.handleRemover('b-1')
      })

      expect(planoApi.removerBloco).not.toHaveBeenCalled()
    })

    it('deveRemoverMenorPrioridadeQuandoHaBlocos', async () => {
      vi.mocked(planoApi.removerBloco).mockResolvedValue(undefined)
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleRemoverMenorPrioridade()
      })

      expect(planoApi.removerBloco).toHaveBeenCalledTimes(1)
    })
  })

  describe('adicionar item omitido', () => {
    const omitidoHabito = {
      tipo: 'HABITO',
      id: 'h-9',
      titulo: 'Ler',
      duracaoMinutos: 20,
      motivo: 'SEM_CAPACIDADE',
    } as unknown as planoApi.ItemNaoAlocadoResponse

    it('deveAdicionarHabitoOmitidoAoPlano', async () => {
      vi.mocked(planoApi.adicionarBlocoHabito).mockResolvedValue(planoRascunho)
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleAdicionarOmitido(omitidoHabito)
      })

      expect(planoApi.adicionarBlocoHabito).toHaveBeenCalledWith('p-1', 'h-9')
    })

    it('deveAdicionarTarefaOmitidaAoPlano', async () => {
      vi.mocked(planoApi.adicionarBloco).mockResolvedValue(planoRascunho)
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleAdicionarOmitido({ ...omitidoHabito, tipo: 'TAREFA', id: 't-9' })
      })

      expect(planoApi.adicionarBloco).toHaveBeenCalledWith('p-1', 't-9')
    })

    it('deveMostrarErroQuandoAdicionarHabitoOmitidoFalha', async () => {
      vi.mocked(planoApi.adicionarBlocoHabito).mockRejectedValue(new ApiError(409, 'Já no plano', 'x'))
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleAdicionarOmitido(omitidoHabito)
      })

      expect(toastMocks.error).toHaveBeenCalledWith('Já no plano', expect.anything())
      expect(result.current.tarefaEmAdicao).toBeNull()
    })

    it('naoDeveAdicionarOmitidoQuandoPlanoJaFoiAprovado', async () => {
      const { result } = await hookCarregado(planoAprovado)

      await act(async () => {
        await result.current.handleAdicionarOmitido(omitidoHabito)
      })

      expect(planoApi.adicionarBlocoHabito).not.toHaveBeenCalled()
    })

    it('naoDeveAdicionarQuandoNenhumaTarefaFoiSelecionada', async () => {
      const { result } = await hookCarregado(planoRascunho)

      await act(async () => {
        await result.current.handleAdicionar({ preventDefault: vi.fn() } as never)
      })

      expect(planoApi.adicionarBloco).not.toHaveBeenCalled()
    })
  })

  describe('capacidade de hoje', () => {
    it('deveCriarOverrideQuandoNaoHaOverrideAtivo', async () => {
      vi.mocked(capacidadeOverrideApi.criarCapacidadeOverride).mockResolvedValue({} as never)
      const { result } = await hookCarregado(planoAprovado)

      await act(async () => {
        await result.current.handleSalvarCapacidadeHoje(6)
      })

      expect(capacidadeOverrideApi.criarCapacidadeOverride).toHaveBeenCalledWith({
        data: '2026-10-20',
        horas: 6,
      })
      expect(result.current.ajustarCapacidadeAberto).toBe(false)
      expect(result.current.ctaGerarAposCapacidade).toBe(true)
    })

    it('deveAtualizarOverrideQuandoJaExisteUmAtivoParaOMesmoDia', async () => {
      vi.mocked(capacidadeOverrideApi.listarCapacidadesOverride).mockResolvedValue([
        { id: 'o-1', data: '2026-10-20', horas: 2, ativo: true },
      ] as never)
      vi.mocked(capacidadeOverrideApi.atualizarCapacidadeOverride).mockResolvedValue({} as never)
      const { result } = await hookCarregado(planoAprovado)

      await act(async () => {
        await result.current.handleSalvarCapacidadeHoje(5)
      })

      expect(capacidadeOverrideApi.atualizarCapacidadeOverride).toHaveBeenCalledWith('o-1', {
        horas: 5,
      })
      expect(capacidadeOverrideApi.criarCapacidadeOverride).not.toHaveBeenCalled()
    })

    it('deveMostrarErroQuandoSalvarCapacidadeDeHojeFalha', async () => {
      vi.mocked(capacidadeOverrideApi.criarCapacidadeOverride).mockRejectedValue(
        new ApiError(400, 'Horas inválidas', 'Requisição inválida'),
      )
      const { result } = await hookCarregado(planoAprovado)

      await act(async () => {
        await result.current.handleSalvarCapacidadeHoje(99)
      })

      expect(toastMocks.error).toHaveBeenCalledWith('Horas inválidas', expect.anything())
      expect(result.current.salvandoCapacidadeHoje).toBe(false)
      expect(result.current.ctaGerarAposCapacidade).toBe(false)
    })
  })

  describe('selecionar dia da proposta', () => {
    it('naoDeveRecarregarQuandoODiaJaEstaSelecionado', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.buscarPlano).mockClear()

      await act(async () => {
        await result.current.handleSelecionarDiaProposta('2026-10-20')
      })

      expect(planoApi.buscarPlano).not.toHaveBeenCalled()
    })

    it('deveMostrarErroQuandoCarregarOutroDiaFalha', async () => {
      const { result } = await hookCarregado(planoRascunho)
      vi.mocked(planoApi.buscarPlano).mockRejectedValue(new Error('timeout'))

      await act(async () => {
        await result.current.handleSelecionarDiaProposta('2026-10-21')
      })

      expect(toastMocks.error).toHaveBeenCalledWith('timeout', expect.anything())
      expect(result.current.trocandoDia).toBe(false)
      expect(result.current.dataSelecionada).toBe('2026-10-20')
    })
  })
})
