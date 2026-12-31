import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { definirDuracaoConclusaoPadrao } from '../conclusao/useConclusaoAnimada'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import * as execucaoApi from '../execucao/api/execucaoApi'
import { ToastProvider } from '../feedback/ToastProvider'
import { execucaoConcluida, simularMovimentoReduzido } from '../test/conclusaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import * as habitoApi from './api/habitoApi'
import type { HabitoResponse } from './api/habitoApi'
import { HabitoCard } from './HabitoCard'

vi.mock('../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))
vi.mock('../auth/api/meApi', () => ({
  buscarMe: vi.fn().mockResolvedValue({
    id: 'u-1',
    nome: 'Teste',
    email: 't@t.com',
    xpTotal: 0,
    nivel: 1,
    xpNoNivel: 0,
    xpParaProximoNivel: 10,
    resumoEmail: false,
    emailVerificado: true,
  }),
}))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../execucao/api/execucaoApi')>()
  return { ...actual, buscarSessaoAtiva: vi.fn(), concluirExecucao: vi.fn(), abortarExecucao: vi.fn() }
})
vi.mock('../planner/data', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../planner/data')>()
  return { ...actual, dataHojeIso: () => '2026-11-11' }
})
vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return { ...actual, iniciarHabitoAvulso: vi.fn(), concluirHabitoDireto: vi.fn() }
})

const habito: HabitoResponse = {
  id: 'h-1',
  titulo: 'Correr',
  descricao: null,
  duracaoMinutos: 30,
  diasSemana: ['SEGUNDA', 'QUARTA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 4,
  melhorStreak: 10,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

function renderCard() {
  return render(
    <ToastProvider>
      <XpProgressProvider>
        <MemoryRouter>
          <SessaoAtivaProvider>
            <ul>
              <HabitoCard
                habito={habito}
                acaoId={null}
                onPausar={vi.fn()}
                onReativar={vi.fn()}
                onExcluir={vi.fn()}
                onRestaurar={vi.fn()}
              />
            </ul>
          </SessaoAtivaProvider>
        </MemoryRouter>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

async function concluirComMinutos(minutos: string) {
  const user = userEvent.setup()
  await user.click(await screen.findByRole('button', { name: /concluir correr/i }))
  const campo = screen.getByLabelText('Minutos dedicados')
  await user.clear(campo)
  await user.type(campo, minutos)
  await user.click(screen.getByRole('button', { name: 'Concluir' }))
}

describe('HabitoCard: animação de conclusão (#111)', () => {
  beforeEach(() => {
    definirDuracaoConclusaoPadrao(200)
    simularMovimentoReduzido(false)
    vi.mocked(habitoApi.concluirHabitoDireto).mockReset()
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(null)
    vi.mocked(execucaoApi.concluirExecucao).mockReset()
  })
  afterEach(() => {
    definirDuracaoConclusaoPadrao(0)
    vi.unstubAllGlobals()
  })

  it('concluir direto com 25 de 30 mostra "Parcial 25/30 min" na classe de parcial, sem anel verde', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(10))
    renderCard()
    await concluirComMinutos('25')

    const selo = await screen.findByLabelText('Parcial 25/30 min')
    expect(selo).toHaveTextContent('Parcial 25/30 min')
    const card = selo.closest('li')
    expect(card).toHaveClass('conclusao--parcial')
    expect(card).not.toHaveClass('conclusao--meta')
    expect(screen.getAllByText('+10 XP').length).toBeGreaterThan(0)
  })

  it('concluir direto com 30 de 30 mostra "Meta batida" e a classe de meta', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(25))
    renderCard()
    await concluirComMinutos('30')

    const selo = await screen.findByLabelText('Meta batida')
    expect(selo.closest('li')).toHaveClass('conclusao--meta')
    expect(screen.queryByText(/Parcial/)).not.toBeInTheDocument()
  })

  it('cancelar o diálogo de minutos não anima nem envia', async () => {
    const user = userEvent.setup()
    renderCard()
    await user.click(await screen.findByRole('button', { name: /concluir correr/i }))
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(habitoApi.concluirHabitoDireto).not.toHaveBeenCalled()
    expect(document.querySelector('.conclusao')).toBeNull()
  })

  it('Finalizar pelo timer anima em verde sem selo', async () => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({
      bloco: { id: 'b-1', duracaoMinutos: 30, ordem: 1 },
      tarefaResumo: null,
      habitoResumo: { id: 'h-1', titulo: 'Correr', horarioPreferencial: null, streakAtual: 0 },
      execucao: {
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: '2026-11-11T10:00:00Z',
        concluidoEm: null,
        abortadoEm: null,
      },
    })
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(25))
    const user = userEvent.setup()
    renderCard()

    await user.click(await screen.findByRole('button', { name: /finalizar correr/i }))

    await waitFor(() => expect(document.querySelector('li.conclusao--meta')).not.toBeNull())
    expect(screen.queryByLabelText(/Meta batida|Parcial/)).not.toBeInTheDocument()
  })

  it('400 "Minutos informados inválidos" não anima e mantém o hábito pendente', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockRejectedValue(
      new ApiError(400, 'Minutos informados inválidos'),
    )
    renderCard()
    await concluirComMinutos('25')

    expect(await screen.findByText('Minutos informados inválidos')).toBeInTheDocument()
    expect(document.querySelector('.conclusao')).toBeNull()
    expect(screen.getByRole('button', { name: /concluir correr/i })).not.toBeDisabled()
  })

  it('500 mantém o card sem animação e mostra a mensagem', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockRejectedValue(new ApiError(500, 'Erro interno'))
    renderCard()
    await concluirComMinutos('30')

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    expect(document.querySelector('.conclusao')).toBeNull()
    expect(screen.queryByLabelText('Meta batida')).not.toBeInTheDocument()
  })

  it('falha de rede mantém o card sem animação', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockRejectedValue(new TypeError('Failed to fetch'))
    renderCard()
    await concluirComMinutos('30')

    expect(await screen.findByText('Failed to fetch')).toBeInTheDocument()
    expect(document.querySelector('.conclusao')).toBeNull()
  })

  it('com movimento reduzido o selo de parcial aparece sem classe de movimento nem chip flutuante', async () => {
    simularMovimentoReduzido(true)
    vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(10))
    renderCard()
    await concluirComMinutos('25')

    const selo = await screen.findByLabelText('Parcial 25/30 min')
    const card = selo.closest('li')
    expect(card).toHaveClass('conclusao--reduzido')
    expect(card).not.toHaveClass('conclusao--movimento')
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(document.querySelector('.conclusao__varredura')).toBeNull()
    expect(screen.getAllByRole('status').some((el) => el.textContent?.includes('+10 XP'))).toBe(true)
  })
})
