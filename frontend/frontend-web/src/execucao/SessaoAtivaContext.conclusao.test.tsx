import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { definirDuracaoConclusaoPadrao } from '../conclusao/useConclusaoAnimada'
import { ToastProvider } from '../feedback/ToastProvider'
import { execucaoConcluida, simularMovimentoReduzido } from '../test/conclusaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import * as execucaoApi from './api/execucaoApi'
import type { ItemExecucaoResponse } from './api/execucaoApi'
import { SessaoAtivaProvider } from './SessaoAtivaContext'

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
  return { ...actual, buscarSessaoAtiva: vi.fn(), concluirExecucao: vi.fn(), abortarExecucao: vi.fn() }
})

const itemHabito: ItemExecucaoResponse = {
  bloco: { id: 'b-h', duracaoMinutos: 30, ordem: 1 },
  tarefaResumo: null,
  habitoResumo: { id: 'h-1', titulo: 'Ler', horarioPreferencial: null, streakAtual: 0 },
  execucao: {
    id: 'e-h',
    blocoPlanoId: 'b-h',
    status: 'EM_ANDAMENTO',
    iniciadoEm: '2026-10-20T11:00:00Z',
    concluidoEm: null,
    abortadoEm: null,
  },
}

function renderProvider() {
  render(
    <MemoryRouter>
      <ToastProvider>
        <XpProgressProvider>
          <SessaoAtivaProvider>
            <p>filho</p>
          </SessaoAtivaProvider>
        </XpProgressProvider>
      </ToastProvider>
    </MemoryRouter>,
  )
}

const dock = () => document.querySelector('section.bloco-ativo')

describe('SessaoAtivaContext: animação do Finalizar (#111)', () => {
  const eventos: CustomEvent[] = []
  const ouvinte = (e: Event) => eventos.push(e as CustomEvent)

  beforeEach(() => {
    definirDuracaoConclusaoPadrao(250)
    simularMovimentoReduzido(false)
    eventos.length = 0
    window.addEventListener('sessao-ativa:atualizada', ouvinte)
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(itemHabito)
    vi.mocked(execucaoApi.concluirExecucao).mockReset()
    vi.mocked(execucaoApi.abortarExecucao).mockReset()
  })
  afterEach(() => {
    window.removeEventListener('sessao-ativa:atualizada', ouvinte)
    definirDuracaoConclusaoPadrao(0)
    vi.unstubAllGlobals()
  })

  it('anima em verde com "+25 XP" e só depois limpa a sessão e avisa a Home com o XP', async () => {
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(25))
    const user = userEvent.setup()
    renderProvider()
    await user.click(await screen.findByRole('button', { name: /concluir ler/i }))

    await waitFor(() => expect(dock()).toHaveClass('conclusao--meta'))
    expect(document.querySelector('.conclusao__xp')).toHaveTextContent('+25 XP')
    expect(screen.queryByLabelText(/Meta batida|Parcial/)).not.toBeInTheDocument()
    expect(eventos).toHaveLength(0)
    await waitFor(() => expect(dock()).toBeNull())
    expect(eventos).toHaveLength(1)
    expect(eventos[0].detail.xp.ganhoNesteRequest).toBe(25)
  })

  it('sem xp anima sem chip e avisa com xp nulo', async () => {
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(null))
    const user = userEvent.setup()
    renderProvider()
    await user.click(await screen.findByRole('button', { name: /concluir ler/i }))

    await waitFor(() => expect(dock()).toHaveClass('conclusao--meta'))
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    await waitFor(() => expect(eventos).toHaveLength(1))
    expect(eventos[0].detail.xp).toBeNull()
  })

  it('durante a animação Concluir e Abortar ficam desabilitados e há uma só conclusão', async () => {
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(25))
    const user = userEvent.setup()
    renderProvider()
    await user.click(await screen.findByRole('button', { name: /concluir ler/i }))

    await waitFor(() => expect(dock()).toHaveClass('conclusao--meta'))
    expect(screen.getByRole('button', { name: /concluir ler/i })).toBeDisabled()
    expect(screen.getByRole('button', { name: /abortar ler/i })).toBeDisabled()
    await waitFor(() => expect(dock()).toBeNull())
    expect(execucaoApi.concluirExecucao).toHaveBeenCalledTimes(1)
  })

  it.each([
    ['409', new ApiError(409, 'Execução já concluída')],
    ['500', new ApiError(500, 'Erro interno do servidor')],
    ['HTML do proxy', new ApiError(200, 'Resposta inválida da API (não é JSON).')],
  ])('erro %s mantém a sessão, sem animação, com a mensagem', async (_nome, erro) => {
    vi.mocked(execucaoApi.concluirExecucao).mockRejectedValue(erro)
    const user = userEvent.setup()
    renderProvider()
    await user.click(await screen.findByRole('button', { name: /concluir ler/i }))

    expect(await screen.findByText(erro.message)).toBeInTheDocument()
    expect(dock()).not.toBeNull()
    expect(dock()).not.toHaveClass('conclusao')
    expect(eventos).toHaveLength(0)
    expect(screen.getByRole('button', { name: /concluir ler/i })).not.toBeDisabled()
  })

  it('com movimento reduzido mostra o estado final sem classe de movimento e o toast é status', async () => {
    simularMovimentoReduzido(true)
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(25))
    const user = userEvent.setup()
    renderProvider()
    await user.click(await screen.findByRole('button', { name: /concluir ler/i }))

    await waitFor(() => expect(dock()).toHaveClass('conclusao--reduzido'))
    expect(dock()).not.toHaveClass('conclusao--movimento')
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(screen.getByRole('status')).toHaveTextContent('+25 XP')
    await act(async () => undefined)
  })
})
