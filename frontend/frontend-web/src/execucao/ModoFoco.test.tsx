import { act, fireEvent, renderHook, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { type ReactNode } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import * as tarefaApi from '../tarefa/api/tarefaApi'
import { execucaoConcluida } from '../test/conclusaoFixtures'
import { pagina } from '../test/paletaFixtures'
import { tarefa } from '../test/revisaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import * as execucaoApi from './api/execucaoApi'
import type { ExecucaoResponse, ItemExecucaoResponse } from './api/execucaoApi'
import { SessaoAtivaProvider, useSessaoAtiva } from './SessaoAtivaContext'

vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn().mockRejectedValue(new Error('sem me')) }))
vi.mock('./api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./api/execucaoApi')>()),
  buscarSessaoAtiva: vi.fn(),
  concluirExecucao: vi.fn(),
  abortarExecucao: vi.fn(),
  pausarExecucao: vi.fn(),
  retomarExecucao: vi.fn(),
}))
vi.mock('../tarefa/api/tarefaApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../tarefa/api/tarefaApi')>()),
  buscarTarefa: vi.fn(),
  listarTarefas: vi.fn(),
  atualizarTarefa: vi.fn(),
  concluirTarefaDireto: vi.fn(),
}))

const AGORA = new Date('2026-10-20T15:00:00.000Z')

const execucao: ExecucaoResponse = {
  id: 'e-1',
  blocoPlanoId: 'b-1',
  status: 'EM_ANDAMENTO',
  iniciadoEm: '2026-10-20T14:12:00.000Z', // 48 de 60 min
  concluidoEm: null,
  abortadoEm: null,
  pausaAtiva: false,
  pausaIniciadaEm: null,
  segundosPausaAcumulados: 0,
}
const pausada: ExecucaoResponse = { ...execucao, pausaAtiva: true, pausaIniciadaEm: AGORA.toISOString() }

const itemTarefa: ItemExecucaoResponse = {
  bloco: { id: 'b-1', duracaoMinutos: 60, ordem: 1 },
  tarefaResumo: {
    id: 't-1',
    titulo: 'Estudar',
    prioridade: 'ALTA',
    status: 'EM_PROGRESSO',
    duracaoMinutos: 60,
    bloqueada: false,
    esperas: [],
  },
  execucao,
}
const itemHabito: ItemExecucaoResponse = {
  bloco: itemTarefa.bloco,
  tarefaResumo: null,
  habitoResumo: { id: 'h-1', titulo: 'Ler', horarioPreferencial: null, streakAtual: 0 },
  execucao,
}

const atual = tarefa({ id: 't-1', titulo: 'Estudar', status: 'EM_PROGRESSO', parentId: 'm-1' })
const mae = tarefa({ id: 'm-1', titulo: 'Prova final', temFilhos: true })
const irma = tarefa({ id: 't-2', titulo: 'Resumir capítulo', status: 'PENDENTE', parentId: 'm-1' })

function comIrmas(...irmas: (typeof irma)[]) {
  vi.mocked(tarefaApi.buscarTarefa).mockImplementation(async (id) => (id === 'm-1' ? mae : atual))
  vi.mocked(tarefaApi.listarTarefas).mockResolvedValue(pagina([atual, ...irmas]))
}

function adiada<T>() {
  let resolver!: (valor: T) => void
  const promessa = new Promise<T>((resolve) => {
    resolver = resolve
  })
  return { promessa, resolver }
}

function wrapper({ children }: { children: ReactNode }) {
  return (
    <MemoryRouter>
      <ToastProvider>
        <XpProgressProvider>
          <SessaoAtivaProvider>{children}</SessaoAtivaProvider>
        </XpProgressProvider>
      </ToastProvider>
    </MemoryRouter>
  )
}

async function abrir() {
  const user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
  const hook = renderHook(() => useSessaoAtiva(), { wrapper })
  const botao = await screen.findByRole('button', { name: /modo foco/i })
  await user.click(botao)
  return { user, botao, result: hook.result, foco: screen.getByRole('dialog') }
}

/** Para quando o diálogo pode fechar antes de dar para consultá-lo. */
async function abrirSemEsperarDialogo() {
  const user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
  renderHook(() => useSessaoAtiva(), { wrapper })
  await user.click(await screen.findByRole('button', { name: /modo foco/i }))
}

const botaoEm = (el: HTMLElement, nome: RegExp) => within(el).getByRole('button', { name: nome })
const barra = () => screen.getByRole('region', { name: /agora/i })
const semDialogo = () => expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

beforeEach(() => {
  localStorage.clear()
  vi.useFakeTimers({ shouldAdvanceTime: true })
  vi.setSystemTime(AGORA)
  vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(itemTarefa)
  vi.mocked(execucaoApi.concluirExecucao).mockReset()
  vi.mocked(execucaoApi.abortarExecucao).mockReset()
  vi.mocked(execucaoApi.pausarExecucao).mockReset().mockResolvedValue(pausada)
  vi.mocked(execucaoApi.retomarExecucao).mockReset().mockResolvedValue(execucao)
  vi.mocked(tarefaApi.buscarTarefa).mockReset().mockResolvedValue(tarefa({ id: 't-1' }))
  vi.mocked(tarefaApi.listarTarefas).mockReset().mockResolvedValue(pagina([]))
  vi.mocked(tarefaApi.atualizarTarefa).mockReset()
  vi.mocked(tarefaApi.concluirTarefaDireto).mockReset()
})
afterEach(() => {
  vi.useRealTimers()
})

describe('ModoFoco: abrir e sair', () => {
  it('deveMostrarTituloETempoRestanteQuandoAberto', async () => {
    const { foco } = await abrir()
    expect(foco).toHaveAttribute('open')
    expect(within(foco).getByText('Estudar')).toBeInTheDocument()
    expect(within(foco).getByLabelText(/tempo restante/i)).toHaveTextContent('12min')
    for (const nome of [/^concluir/i, /^pausar/i, /^sair/i]) {
      expect(botaoEm(foco, nome)).toHaveClass('btn--touch')
    }
  })

  it('deveMostrarTempoExcedidoQuandoPassouDoPrevisto', async () => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({
      ...itemTarefa,
      execucao: { ...execucao, iniciadoEm: '2026-10-20T13:55:30.000Z' },
    })
    const { foco } = await abrir()
    expect(within(foco).getByLabelText(/tempo excedido/i)).toHaveTextContent('+5 min')
  })

  it('deveBarrarAtalhosGlobaisQuandoAberto', async () => {
    const atalho = vi.fn()
    window.addEventListener('keydown', atalho)
    const { foco } = await abrir()
    atalho.mockClear()
    const alvo = botaoEm(foco, /^sair/i)
    fireEvent.keyDown(alvo, { key: 'n' })
    fireEvent.keyDown(alvo, { key: 'k', ctrlKey: true })
    window.removeEventListener('keydown', atalho)
    expect(atalho).not.toHaveBeenCalled()
  })

  it.each(['botão Sair', 'Esc'])('deveManterSessaoEDevolverFocoQuandoSaiPor %s', async (modo) => {
    const { user, botao, foco, result } = await abrir()
    const antes = result.current.sessao
    if (modo === 'Esc') {
      act(() => {
        foco.dispatchEvent(new Event('cancel', { cancelable: true }))
      })
    } else {
      await user.click(botaoEm(foco, /^sair/i))
    }
    semDialogo()
    expect(botao).toHaveFocus()
    expect(result.current.sessao).toEqual(antes)
    expect(within(barra()).getByLabelText(/tempo restante/i)).toHaveTextContent('12min')
    for (const chamada of [
      execucaoApi.concluirExecucao,
      execucaoApi.abortarExecucao,
      execucaoApi.pausarExecucao,
      execucaoApi.retomarExecucao,
    ]) {
      expect(chamada).not.toHaveBeenCalled()
    }
  })

  it('deveFecharQuandoSessaoEncerradaEmOutroLugar', async () => {
    const { result } = await abrir()
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(null)
    await act(async () => {
      await result.current.refrescarDoDia()
    })
    semDialogo()
  })
})

describe('ModoFoco: concluir', () => {
  it('deveFecharEConcluirUmaVezQuandoCliqueDuplo', async () => {
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(25))
    const { user, foco, result } = await abrir()
    await user.dblClick(botaoEm(foco, /^concluir/i))
    semDialogo()
    await waitFor(() => expect(result.current.sessao).toBeNull())
    expect(execucaoApi.concluirExecucao).toHaveBeenCalledTimes(1)
    expect(execucaoApi.concluirExecucao).toHaveBeenCalledWith('e-1')
  })

  it.each([
    [409, 'Execução já concluída'],
    [500, 'Erro interno do servidor'],
    [200, 'Resposta inválida da API (não é JSON).'],
  ])('deveFecharEExibirErroQuandoConclusaoFalhaCom%s', async (status, mensagem) => {
    vi.mocked(execucaoApi.concluirExecucao).mockRejectedValue(new ApiError(status, mensagem))
    const { user, foco, result } = await abrir()
    await user.click(botaoEm(foco, /^concluir/i))
    semDialogo()
    expect(await screen.findByText(mensagem)).toBeInTheDocument()
    expect(result.current.sessao?.execucaoId).toBe('e-1')
    expect(barra()).toBeInTheDocument()
  })
})

describe('ModoFoco: pausar e retomar', () => {
  it('deveCongelarEIndicarPausaERetomarSemFechar', async () => {
    const { user, foco } = await abrir()
    await user.click(botaoEm(foco, /^pausar/i))
    expect(execucaoApi.pausarExecucao).toHaveBeenCalledWith('e-1')
    expect(within(foco).getAllByText(/pausado/i).length).toBeGreaterThan(0)
    await act(async () => {
      await vi.advanceTimersByTimeAsync(120_000)
    })
    expect(within(foco).getByLabelText(/tempo restante/i)).toHaveTextContent('12min')

    vi.mocked(execucaoApi.retomarExecucao).mockResolvedValue({ ...execucao, segundosPausaAcumulados: 120 })
    await user.click(botaoEm(foco, /^retomar/i))
    expect(execucaoApi.retomarExecucao).toHaveBeenCalledWith('e-1')
    await waitFor(() => expect(within(foco).queryByText(/pausado/i)).not.toBeInTheDocument())
    await act(async () => {
      await vi.advanceTimersByTimeAsync(60_000)
    })
    expect(within(foco).getByLabelText(/tempo restante/i)).toHaveTextContent('11min')
  })

  it('deveMostrarPausadoNaBarraSemPomodoroQuandoSaiPausado', async () => {
    const { user, foco } = await abrir()
    await user.click(botaoEm(foco, /^pausar/i))
    await user.click(botaoEm(foco, /^sair/i))
    expect(within(barra()).getAllByText(/pausado/i).length).toBeGreaterThan(0)
    expect(botaoEm(barra(), /^retomar$/i)).toBeInTheDocument()
    expect(within(barra()).queryByText(/pausa pomodoro|pomodoro:/i)).not.toBeInTheDocument()
    expect(within(barra()).queryByRole('button', { name: /pomodoro/i })).not.toBeInTheDocument()
  })

  it('devePausarUmaVezQuandoCliqueDuplo', async () => {
    const resposta = adiada<ExecucaoResponse>()
    vi.mocked(execucaoApi.pausarExecucao).mockReturnValue(resposta.promessa)
    const { user, foco } = await abrir()
    await user.dblClick(botaoEm(foco, /^pausar/i))
    expect(execucaoApi.pausarExecucao).toHaveBeenCalledTimes(1)
    await act(async () => resposta.resolver(pausada))
  })

  it.each([
    [409, 'Execução já pausada'],
    [500, 'Erro interno do servidor'],
    [200, 'Resposta inválida da API (não é JSON).'],
  ])('deveMostrarErroNoModoFocoEContinuarContandoQuandoPausaFalhaCom%s', async (status, mensagem) => {
    vi.mocked(execucaoApi.pausarExecucao).mockRejectedValue(new ApiError(status, mensagem))
    const { user, foco } = await abrir()
    await user.click(botaoEm(foco, /^pausar/i))
    expect(await within(foco).findByRole('alert')).toHaveTextContent(mensagem)
    expect(botaoEm(foco, /^pausar/i)).toBeEnabled()
    await act(async () => {
      await vi.advanceTimersByTimeAsync(60_000)
    })
    expect(within(foco).getByLabelText(/tempo restante/i)).toHaveTextContent('11min')
  })
})

describe('ModoFoco: subtarefas irmãs', () => {
  it('deveListarMaeEIrmasEMarcarSemEncerrarSessao', async () => {
    comIrmas(irma)
    vi.mocked(tarefaApi.atualizarTarefa).mockResolvedValue({ ...irma, status: 'FINALIZADA' })
    const { user, foco, result } = await abrir()
    expect(await within(foco).findByText('Prova final')).toBeInTheDocument()
    expect(tarefaApi.listarTarefas).toHaveBeenCalledWith(expect.objectContaining({ parentId: 'm-1' }))
    expect(within(foco).queryByRole('checkbox', { name: /estudar/i })).not.toBeInTheDocument()

    const caixa = within(foco).getByRole('checkbox', { name: /resumir capítulo/i })
    await user.click(caixa)
    await waitFor(() => expect(caixa).toBeChecked())
    expect(tarefaApi.atualizarTarefa).toHaveBeenCalledWith('t-2', { status: 'FINALIZADA' })
    expect(tarefaApi.concluirTarefaDireto).not.toHaveBeenCalled()
    expect(execucaoApi.concluirExecucao).not.toHaveBeenCalled()
    expect(result.current.sessao?.execucaoId).toBe('e-1')
  })

  it('deveImpedirMarcacaoEOcultarCanceladaQuandoIrmaBloqueadaFeitaOuCancelada', async () => {
    comIrmas(
      tarefa({ id: 't-3', titulo: 'Aguardando', status: 'PENDENTE', parentId: 'm-1', bloqueada: true }),
      tarefa({ id: 't-4', titulo: 'Já feita', status: 'FINALIZADA', parentId: 'm-1' }),
      tarefa({ id: 't-5', titulo: 'Descartada', status: 'CANCELADA', parentId: 'm-1' }),
    )
    const { user, foco } = await abrir()
    const bloqueada = await within(foco).findByRole('checkbox', { name: /aguardando/i })
    expect(bloqueada).toBeDisabled()
    expect(within(foco).getByRole('checkbox', { name: /já feita/i })).toBeChecked()
    expect(within(foco).getByRole('checkbox', { name: /já feita/i })).toBeDisabled()
    expect(within(foco).queryByText('Descartada')).not.toBeInTheDocument()
    await user.click(bloqueada)
    expect(tarefaApi.atualizarTarefa).not.toHaveBeenCalled()
  })

  it.each(['hábito', 'tarefa sem mãe', 'subtarefa sem irmãs'])(
    'deveOmitirSecaoQuandoSessaoDe %s',
    async (caso) => {
      if (caso === 'hábito') {
        vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(itemHabito)
      }
      if (caso === 'subtarefa sem irmãs') {
        comIrmas()
      }
      const { foco } = await abrir()
      await act(async () => {
        await vi.advanceTimersByTimeAsync(50)
      })
      expect(within(foco).queryByRole('checkbox')).not.toBeInTheDocument()
      expect(within(foco).queryByText(/subtarefas|prova final/i)).not.toBeInTheDocument()
      expect(within(foco).queryByRole('alert')).not.toBeInTheDocument()
      if (caso === 'hábito') {
        expect(tarefaApi.buscarTarefa).not.toHaveBeenCalled()
      }
    },
  )

  it('deveMostrarErroEManterControlesQuandoCargaFalha', async () => {
    vi.mocked(tarefaApi.buscarTarefa).mockRejectedValue(new ApiError(500, 'Não foi possível carregar a tarefa.'))
    const { user, foco } = await abrir()
    expect(await within(foco).findByRole('alert')).toHaveTextContent(/não foi possível carregar/i)
    expect(within(foco).getByLabelText(/tempo restante/i)).toHaveTextContent('12min')
    expect(botaoEm(foco, /^concluir/i)).toBeEnabled()
    await user.click(botaoEm(foco, /^pausar/i))
    expect(execucaoApi.pausarExecucao).toHaveBeenCalledWith('e-1')
  })

  it.each([
    [404, 'Tarefa não encontrada'],
    [409, 'Tarefa bloqueada por espera'],
    [200, 'Resposta inválida da API (não é JSON).'],
  ])('deveManterPendenteEMostrarErroQuandoMarcacaoFalhaCom%s', async (status, mensagem) => {
    comIrmas(irma)
    vi.mocked(tarefaApi.atualizarTarefa).mockRejectedValue(new ApiError(status, mensagem))
    const { user, foco } = await abrir()
    const caixa = await within(foco).findByRole('checkbox', { name: /resumir capítulo/i })
    await user.click(caixa)
    expect(await within(foco).findByRole('alert')).toHaveTextContent(mensagem)
    expect(caixa).not.toBeChecked()
    expect(botaoEm(foco, /^concluir/i)).toBeEnabled()
    expect(botaoEm(foco, /^pausar/i)).toBeEnabled()
  })
})

describe('ModoFoco: sessão alterada em outro lugar', () => {
  const outra = { ...itemTarefa, execucao: { ...execucao, id: 'e-2' } }

  it('deveNaoListarIrmasERessincronizarQuandoServidorEstaEmOutraExecucao', async () => {
    comIrmas(irma)
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValueOnce(itemTarefa).mockResolvedValue(outra)
    await abrirSemEsperarDialogo()
    await waitFor(() => semDialogo())
    expect(execucaoApi.buscarSessaoAtiva).toHaveBeenCalledTimes(3)
    expect(tarefaApi.buscarTarefa).not.toHaveBeenCalled()
  })

  it.each([
    ['pausar', execucao, /^pausar/i, /^retomar/i, pausada, 'pausarExecucao'],
    ['retomar', pausada, /^retomar/i, /^pausar/i, execucao, 'retomarExecucao'],
  ] as const)(
    'deveRessincronizarEManterMensagemQuando %s responde 409',
    async (_nome, antes, acao, depois, servidor, metodo) => {
      vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({ ...itemTarefa, execucao: antes })
      vi.mocked(execucaoApi[metodo]).mockRejectedValue(new ApiError(409, 'Estado mudou'))
      const { user, foco } = await abrir()
      vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({ ...itemTarefa, execucao: servidor })
      await user.click(botaoEm(foco, acao))
      await waitFor(() => expect(botaoEm(foco, depois)).toBeInTheDocument())
      expect(await within(foco).findByRole('alert')).toHaveTextContent('Estado mudou')
    },
  )

  it('deveFecharEExibirToastQuandoPausaFalhaPorSessaoEncerrada', async () => {
    vi.mocked(execucaoApi.pausarExecucao).mockRejectedValue(new ApiError(409, 'Sessão encerrada'))
    const { user, foco, result } = await abrir()
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(null)
    await user.click(botaoEm(foco, /^pausar/i))
    expect(await screen.findByText('Sessão encerrada')).toBeInTheDocument()
    semDialogo()
    expect(result.current.sessao).toBeNull()
  })

  const voltarParaAba = async () => {
    await act(async () => {
      document.dispatchEvent(new Event('visibilitychange'))
      await vi.advanceTimersByTimeAsync(0)
    })
  }

  it('deveFecharSozinhoQuandoAbaVoltaESessaoFoiEncerrada', async () => {
    await abrir()
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(null)
    await voltarParaAba()
    await waitFor(() => semDialogo())
  })

  it('deveNaoReconsultarQuandoAbaFicaOculta', async () => {
    await abrir()
    const chamadas = vi.mocked(execucaoApi.buscarSessaoAtiva).mock.calls.length
    const oculta = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
    await voltarParaAba()
    oculta.mockRestore()
    expect(execucaoApi.buscarSessaoAtiva).toHaveBeenCalledTimes(chamadas)
  })

  it('deveNaoReconsultarQuandoHaAcaoEmCurso', async () => {
    const resposta = adiada<ExecucaoResponse>()
    vi.mocked(execucaoApi.pausarExecucao).mockReturnValue(resposta.promessa)
    const { user, foco } = await abrir()
    await user.click(botaoEm(foco, /^pausar/i))
    const chamadas = vi.mocked(execucaoApi.buscarSessaoAtiva).mock.calls.length
    await voltarParaAba()
    expect(execucaoApi.buscarSessaoAtiva).toHaveBeenCalledTimes(chamadas)
    await act(async () => resposta.resolver(pausada))
  })
})

describe('ModoFoco: falha depois de sair', () => {
  it.each(['pausar', 'marcar'])('deveExibirToastQuandoSaiAntesDaRespostaDe %s', async (caso) => {
    let rejeitar!: (erro: unknown) => void
    const promessa = new Promise<never>((_, reject) => {
      rejeitar = reject
    })
    comIrmas(irma)
    vi.mocked(execucaoApi.pausarExecucao).mockReturnValue(promessa)
    vi.mocked(tarefaApi.atualizarTarefa).mockReturnValue(promessa)
    const { user, foco } = await abrir()
    await user.click(
      caso === 'pausar'
        ? botaoEm(foco, /^pausar/i)
        : await within(foco).findByRole('checkbox', { name: /resumir capítulo/i }),
    )
    await user.click(botaoEm(foco, /^sair/i))
    await act(async () => rejeitar(new ApiError(500, 'Falhou tarde')))
    expect(await screen.findByText('Falhou tarde')).toBeInTheDocument()
    semDialogo()
  })
})

describe('ModoFoco: depois de marcar', () => {
  const outraIrma = tarefa({ id: 't-6', titulo: 'Fazer exercícios', status: 'PENDENTE', parentId: 'm-1' })

  async function marcarPeloTeclado() {
    comIrmas(irma, outraIrma)
    const ouvinte = vi.fn()
    window.addEventListener('sessao-ativa:atualizada', ouvinte)
    const aberto = await abrir()
    const caixa = await within(aberto.foco).findByRole('checkbox', { name: /resumir capítulo/i })
    caixa.focus()
    await aberto.user.keyboard(' ')
    return { ...aberto, caixa, ouvinte }
  }

  it('deveAvisarAsListasEPassarOFocoParaAProximaQuandoMarca', async () => {
    vi.mocked(tarefaApi.atualizarTarefa).mockResolvedValue({ ...irma, status: 'FINALIZADA' })
    const { foco, ouvinte } = await marcarPeloTeclado()
    await waitFor(() =>
      expect(within(foco).getByRole('checkbox', { name: /fazer exercícios/i })).toHaveFocus(),
    )
    expect(ouvinte).toHaveBeenCalledTimes(1)
    window.removeEventListener('sessao-ativa:atualizada', ouvinte)
  })

  it('deveManterFocoNaCaixaENaoAvisarAsListasQuandoMarcacaoFalha', async () => {
    vi.mocked(tarefaApi.atualizarTarefa).mockRejectedValue(new ApiError(500, 'Erro interno'))
    const { foco, caixa, ouvinte } = await marcarPeloTeclado()
    expect(await within(foco).findByRole('alert')).toHaveTextContent('Erro interno')
    await waitFor(() => expect(caixa).toHaveFocus())
    expect(ouvinte).not.toHaveBeenCalled()
    window.removeEventListener('sessao-ativa:atualizada', ouvinte)
  })

  it('deveBarrarAtalhoQuandoFocoNoBody', async () => {
    const atalho = vi.fn()
    window.addEventListener('keydown', atalho)
    await abrir()
    atalho.mockClear()
    fireEvent.keyDown(document.body, { key: 'n' })
    window.removeEventListener('keydown', atalho)
    expect(atalho).not.toHaveBeenCalled()
  })
})
