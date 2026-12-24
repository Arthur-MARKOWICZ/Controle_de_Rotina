import { renderHook, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { type ReactNode } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ToastProvider } from '../feedback/ToastProvider'
import { XpProgressProvider } from '../xp/XpProgressContext'
import * as execucaoApi from './api/execucaoApi'
import type { ItemExecucaoResponse } from './api/execucaoApi'
import { POMODORO_CICLO_STORAGE_KEY, POMODORO_STORAGE_KEY } from './pomodoroPreference'
import { SessaoAtivaProvider, useSessaoAtiva } from './SessaoAtivaContext'

vi.mock('../auth/api/meApi', () => ({
  buscarMe: vi.fn().mockResolvedValue({
    id: 'u-1',
    nome: 'Teste',
    email: 't@t.com',
    xpTotal: 0,
    nivel: 1,
    xpNoNivel: 0,
    xpParaProximoNivel: 10,
  }),
}))

vi.mock('./api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/execucaoApi')>()
  return {
    ...actual,
    buscarSessaoAtiva: vi.fn(),
    concluirExecucao: vi.fn(),
    abortarExecucao: vi.fn(),
    pausarExecucao: vi.fn(),
    retomarExecucao: vi.fn(),
  }
})

vi.mock('./pomodoroSom', () => ({
  tocarSinalPomodoro: vi.fn(),
}))

const itemAndamento: ItemExecucaoResponse = {
  bloco: { id: 'b-1', duracaoMinutos: 60, ordem: 1 },
  tarefaResumo: {
    id: 't-1',
    titulo: 'Estudar',
    prioridade: 'ALTA',
    status: 'EM_PROGRESSO',
    duracaoMinutos: 60,
  },
  execucao: {
    id: 'e-1',
    blocoPlanoId: 'b-1',
    status: 'EM_ANDAMENTO',
    iniciadoEm: new Date(Date.now() - 26 * 60_000).toISOString(),
    concluidoEm: null,
    abortadoEm: null,
    pausaAtiva: false,
    pausaIniciadaEm: null,
    segundosPausaAcumulados: 0,
  },
}

function wrapper({ children }: { children: ReactNode }) {
  return (
    <ToastProvider>
      <XpProgressProvider>
        <SessaoAtivaProvider>{children}</SessaoAtivaProvider>
      </XpProgressProvider>
    </ToastProvider>
  )
}

describe('SessaoAtivaContext Pomodoro', () => {
  beforeEach(() => {
    localStorage.clear()
    localStorage.setItem(
      POMODORO_CICLO_STORAGE_KEY,
      JSON.stringify({ execucaoId: 'e-1', ciclosFocoFeitos: 0, focoSegundosInicioCiclo: 0 }),
    )
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(itemAndamento)
    vi.mocked(execucaoApi.pausarExecucao).mockReset()
    vi.mocked(execucaoApi.retomarExecucao).mockReset()
  })

  it('Pomodoro começa desligado na barra', async () => {
    renderHook(() => useSessaoAtiva(), { wrapper })
    await waitFor(() => expect(screen.getByRole('checkbox', { name: /pomodoro/i })).toBeInTheDocument())
    expect(screen.getByRole('checkbox', { name: /pomodoro/i })).not.toBeChecked()
    expect(screen.queryByRole('button', { name: /iniciar pausa pomodoro/i })).not.toBeInTheDocument()
  })

  it('liga o Pomodoro e oferece pausa após o ciclo de foco', async () => {
    const user = userEvent.setup()
    renderHook(() => useSessaoAtiva(), { wrapper })
    await waitFor(() => expect(screen.getByRole('checkbox', { name: /pomodoro/i })).toBeInTheDocument())
    await user.click(screen.getByRole('checkbox', { name: /pomodoro/i }))
    expect(JSON.parse(localStorage.getItem(POMODORO_STORAGE_KEY) ?? '{}').ligado).toBe(true)
    expect(await screen.findByRole('button', { name: /iniciar pausa pomodoro/i })).toBeInTheDocument()
  })

  it('iniciar pausa chama a API e mostra retomar', async () => {
    const user = userEvent.setup()
    vi.mocked(execucaoApi.pausarExecucao).mockResolvedValue({
      ...itemAndamento.execucao,
      pausaAtiva: true,
      pausaIniciadaEm: new Date().toISOString(),
    })
    renderHook(() => useSessaoAtiva(), { wrapper })
    await waitFor(() => expect(screen.getByRole('checkbox', { name: /pomodoro/i })).toBeInTheDocument())
    await user.click(screen.getByRole('checkbox', { name: /pomodoro/i }))
    await user.click(await screen.findByRole('button', { name: /iniciar pausa pomodoro/i }))
    expect(execucaoApi.pausarExecucao).toHaveBeenCalledWith('e-1')
    expect(await screen.findByRole('button', { name: /retomar foco pomodoro/i })).toBeInTheDocument()
  })

  it('restaura pausa ativa a partir da sessão do servidor', async () => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({
      ...itemAndamento,
      execucao: {
        ...itemAndamento.execucao,
        pausaAtiva: true,
        pausaIniciadaEm: new Date().toISOString(),
      },
    })
    renderHook(() => useSessaoAtiva(), { wrapper })
    expect(await screen.findByRole('button', { name: /retomar foco pomodoro/i })).toBeInTheDocument()
    expect(screen.getByText('Pausa Pomodoro')).toBeInTheDocument()
  })

  it('falha ao pausar mantém a sessão em foco e mostra o erro', async () => {
    const user = userEvent.setup()
    vi.mocked(execucaoApi.pausarExecucao).mockRejectedValue(new Error('Execução já pausada'))
    renderHook(() => useSessaoAtiva(), { wrapper })
    await waitFor(() => expect(screen.getByRole('checkbox', { name: /pomodoro/i })).toBeInTheDocument())
    await user.click(screen.getByRole('checkbox', { name: /pomodoro/i }))
    await user.click(await screen.findByRole('button', { name: /iniciar pausa pomodoro/i }))
    expect(await screen.findByText(/execução já pausada/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /iniciar pausa pomodoro/i })).toBeInTheDocument()
  })

  it('pular pausa não chama o servidor', async () => {
    const user = userEvent.setup()
    renderHook(() => useSessaoAtiva(), { wrapper })
    await waitFor(() => expect(screen.getByRole('checkbox', { name: /pomodoro/i })).toBeInTheDocument())
    await user.click(screen.getByRole('checkbox', { name: /pomodoro/i }))
    await user.click(await screen.findByRole('button', { name: /pular pausa pomodoro/i }))
    expect(execucaoApi.pausarExecucao).not.toHaveBeenCalled()
    expect(screen.queryByRole('button', { name: /iniciar pausa pomodoro/i })).not.toBeInTheDocument()
  })

  it('sem ciclo salvo deriva o progresso do foco acumulado', async () => {
    const user = userEvent.setup()
    localStorage.removeItem(POMODORO_CICLO_STORAGE_KEY)
    renderHook(() => useSessaoAtiva(), { wrapper })
    await waitFor(() => expect(screen.getByRole('checkbox', { name: /pomodoro/i })).toBeInTheDocument())
    await user.click(screen.getByRole('checkbox', { name: /pomodoro/i }))
    expect(screen.queryByRole('button', { name: /iniciar pausa pomodoro/i })).not.toBeInTheDocument()
    expect(screen.getByText(/foco ·/i)).toBeInTheDocument()
  })

  it('retomar foco chama a API', async () => {
    const user = userEvent.setup()
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({
      ...itemAndamento,
      execucao: {
        ...itemAndamento.execucao,
        pausaAtiva: true,
        pausaIniciadaEm: new Date().toISOString(),
      },
    })
    vi.mocked(execucaoApi.retomarExecucao).mockResolvedValue({
      ...itemAndamento.execucao,
      pausaAtiva: false,
      pausaIniciadaEm: null,
      segundosPausaAcumulados: 30,
    })
    renderHook(() => useSessaoAtiva(), { wrapper })
    await user.click(await screen.findByRole('button', { name: /retomar foco pomodoro/i }))
    expect(execucaoApi.retomarExecucao).toHaveBeenCalledWith('e-1')
  })
})
