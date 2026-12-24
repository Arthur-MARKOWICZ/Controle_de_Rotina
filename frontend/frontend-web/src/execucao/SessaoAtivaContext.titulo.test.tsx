import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import { DocumentTitle } from '../layout/DocumentTitle'
import { execucaoConcluida } from '../test/conclusaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import * as execucaoApi from './api/execucaoApi'
import type { ItemExecucaoResponse } from './api/execucaoApi'
import { SessaoAtivaProvider } from './SessaoAtivaContext'

vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn().mockRejectedValue(new Error('sem me')) }))
vi.mock('./api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./api/execucaoApi')>()),
  buscarSessaoAtiva: vi.fn(),
  concluirExecucao: vi.fn(),
  abortarExecucao: vi.fn(),
}))

const AGORA = new Date('2026-10-20T15:00:00.000Z')
const haSegundos = (s: number) => new Date(AGORA.getTime() - s * 1000).toISOString()

function item(segundosAtras: number, pausada = false): ItemExecucaoResponse {
  return {
    bloco: { id: 'b-1', duracaoMinutos: 60, ordem: 1 },
    tarefaResumo: null,
    habitoResumo: { id: 'h-1', titulo: 'Estudar', horarioPreferencial: null, streakAtual: 0 },
    execucao: {
      id: 'e-1',
      blocoPlanoId: 'b-1',
      status: 'EM_ANDAMENTO',
      iniciadoEm: haSegundos(segundosAtras),
      concluidoEm: null,
      abortadoEm: null,
      pausaAtiva: pausada,
      pausaIniciadaEm: pausada ? haSegundos(0) : null,
      segundosPausaAcumulados: 0,
    },
  }
}

async function avancar(ms = 0) {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(ms)
  })
}

async function renderizar(rota = '/tarefas') {
  render(
    <MemoryRouter initialEntries={[rota]}>
      <DocumentTitle />
      <ToastProvider>
        <XpProgressProvider>
          <SessaoAtivaProvider>
            <Link to="/historico">ir ao histórico</Link>
          </SessaoAtivaProvider>
        </XpProgressProvider>
      </ToastProvider>
    </MemoryRouter>,
  )
  await avancar()
}

const usuario = () => userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })

describe('título da aba com sessão ativa', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.setSystemTime(AGORA)
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(item(48 * 60))
    vi.mocked(execucaoApi.concluirExecucao).mockReset()
    vi.mocked(execucaoApi.abortarExecucao).mockReset()
  })
  afterEach(() => {
    vi.useRealTimers()
  })

  it('deveMostrarTempoRestanteETituloQuandoContando', async () => {
    await renderizar()
    expect(document.title).toBe('12min · Estudar')
    await avancar(60_000)
    expect(document.title).toBe('11min · Estudar')
  })

  it('deveMostrarMinutosExcedidosQuandoPassouDoPrevisto', async () => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(item(64 * 60 + 30))
    await renderizar()
    expect(document.title).toBe('+5 min · Estudar')
  })

  it('deveMostrarPausadoSemContarQuandoSessaoPausada', async () => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(item(48 * 60, true))
    await renderizar()
    expect(document.title).toBe('Pausado · Estudar')
    await avancar(120_000)
    expect(document.title).toBe('Pausado · Estudar')
  })

  it('deveManterTempoNoTituloQuandoTrocaDeRota', async () => {
    const user = usuario()
    await renderizar()
    await user.click(screen.getByRole('link', { name: 'ir ao histórico' }))
    expect(document.title).toBe('12min · Estudar')
  })

  it('deveManterTituloDaPaginaQuandoNaoHaSessao', async () => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(null)
    await renderizar()
    expect(document.title).toBe('Tarefas · Controle de Rotina')
  })

  it('deveVoltarAoTituloDaPaginaAtualQuandoConcluida', async () => {
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(null))
    const user = usuario()
    await renderizar()
    await user.click(screen.getByRole('link', { name: 'ir ao histórico' }))
    await user.click(screen.getByRole('button', { name: /concluir estudar/i }))
    await avancar(50)
    expect(screen.queryByRole('region', { name: /agora/i })).not.toBeInTheDocument()
    expect(document.title).toBe('Histórico · Controle de Rotina')
  })

  it('deveVoltarAoTituloDaPaginaQuandoAbortada', async () => {
    vi.mocked(execucaoApi.abortarExecucao).mockResolvedValue(item(0).execucao)
    const user = usuario()
    await renderizar()
    await user.click(screen.getByRole('button', { name: /abortar estudar/i }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: /^abortar$/i }))
    await avancar(50)
    expect(document.title).toBe('Tarefas · Controle de Rotina')
  })

  it.each([
    [409, 'Execução já concluída'],
    [500, 'Erro interno do servidor'],
    [200, 'Resposta inválida da API (não é JSON).'],
  ])('deveManterTempoNoTituloQuandoConclusaoFalhaCom%s', async (status, mensagem) => {
    vi.mocked(execucaoApi.concluirExecucao).mockRejectedValue(new ApiError(status, mensagem))
    const user = usuario()
    await renderizar()
    await user.click(screen.getByRole('button', { name: /concluir estudar/i }))
    expect(await screen.findByText(mensagem)).toBeInTheDocument()
    expect(document.title).toBe('12min · Estudar')
  })
})
