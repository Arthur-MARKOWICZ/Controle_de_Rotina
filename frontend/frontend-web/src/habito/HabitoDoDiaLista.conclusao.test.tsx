import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { definirDuracaoConclusaoPadrao } from '../conclusao/useConclusaoAnimada'
import * as execucaoApi from '../execucao/api/execucaoApi'
import { ToastProvider } from '../feedback/ToastProvider'
import { execucaoConcluida, simularMovimentoReduzido } from '../test/conclusaoFixtures'
import * as habitoApi from './api/habitoApi'
import type { HabitoDoDia } from './api/habitoApi'
import { HabitoDoDiaLista } from './HabitoDoDiaLista'

vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return {
    ...actual,
    listarHabitosDoDia: vi.fn(),
    iniciarHabitoAvulso: vi.fn(),
    concluirHabitoDireto: vi.fn(),
  }
})
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../execucao/api/execucaoApi')>()
  return { ...actual, concluirExecucao: vi.fn(), abortarExecucao: vi.fn() }
})

const pendente: HabitoDoDia = {
  id: 'h-1',
  titulo: 'Correr',
  duracaoMinutos: 30,
  horarioPreferencial: null,
  streakAtual: 2,
  cumprido: false,
  noPlanoAprovado: false,
  execucaoAvulsa: null,
  execucaoNoPlano: null,
}

const emAndamento: HabitoDoDia = {
  ...pendente,
  execucaoAvulsa: {
    blocoId: 'b-1',
    execucaoId: 'e-1',
    status: 'EM_ANDAMENTO',
    iniciadoEm: '2026-11-11T07:00:00Z',
  },
}

function renderLista(habito: HabitoDoDia, onAtualizado = vi.fn()) {
  render(
    <ToastProvider>
      <MemoryRouter>
        <HabitoDoDiaLista habitos={[habito]} data="2026-11-11" onAtualizado={onAtualizado} />
      </MemoryRouter>
    </ToastProvider>,
  )
  return onAtualizado
}

async function concluirDireto(minutos: string) {
  const user = userEvent.setup()
  await user.click(screen.getByRole('button', { name: /concluir direto correr/i }))
  const campo = screen.getByLabelText('Minutos dedicados')
  await user.clear(campo)
  await user.type(campo, minutos)
  await user.click(screen.getByRole('button', { name: 'Concluir' }))
}

const item = () => document.querySelector('li.habito-do-dia__item')

describe('HabitoDoDiaLista: animação de conclusão (#111)', () => {
  beforeEach(() => {
    definirDuracaoConclusaoPadrao(250)
    simularMovimentoReduzido(false)
    vi.mocked(habitoApi.listarHabitosDoDia).mockReset().mockResolvedValue([])
    vi.mocked(habitoApi.concluirHabitoDireto).mockReset()
    vi.mocked(execucaoApi.concluirExecucao).mockReset()
  })
  afterEach(() => {
    definirDuracaoConclusaoPadrao(0)
    vi.unstubAllGlobals()
  })

  it('concluir direto com 25 de 30 mostra "Parcial 25/30 min" e só recarrega depois da animação', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(10))
    const onAtualizado = renderLista(pendente)
    await concluirDireto('25')

    expect(await screen.findByLabelText('Parcial 25/30 min')).toBeInTheDocument()
    expect(item()).toHaveClass('conclusao--parcial')
    expect(item()).not.toHaveClass('conclusao--meta')
    expect(screen.getAllByText('+10 XP').length).toBe(2)
    expect(onAtualizado).not.toHaveBeenCalled()
    await waitFor(() => expect(onAtualizado).toHaveBeenCalledTimes(1))
  })

  it('30 de 30 mostra "Meta batida"', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(25))
    renderLista(pendente)
    await concluirDireto('30')

    expect(await screen.findByLabelText('Meta batida')).toBeInTheDocument()
    expect(item()).toHaveClass('conclusao--meta')
  })

  it('cancelar o diálogo de minutos não anima nem envia', async () => {
    const user = userEvent.setup()
    const onAtualizado = renderLista(pendente)
    await user.click(screen.getByRole('button', { name: /concluir direto correr/i }))
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(habitoApi.concluirHabitoDireto).not.toHaveBeenCalled()
    expect(item()).not.toHaveClass('conclusao')
    expect(onAtualizado).not.toHaveBeenCalled()
  })

  it('concluir a sessão em andamento anima em verde, sem selo', async () => {
    vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue(execucaoConcluida(25))
    const user = userEvent.setup()
    renderLista(emAndamento)
    await user.click(screen.getByRole('button', { name: /concluir correr/i }))

    await waitFor(() => expect(item()).toHaveClass('conclusao--meta'))
    expect(screen.queryByLabelText(/Meta batida|Parcial/)).not.toBeInTheDocument()
  })

  it('400 mantém o hábito pendente, sem animação, com a mensagem do servidor', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockRejectedValue(
      new ApiError(400, 'Minutos informados inválidos'),
    )
    const onAtualizado = renderLista(pendente)
    await concluirDireto('25')

    expect(await screen.findByText('Minutos informados inválidos')).toBeInTheDocument()
    expect(item()).not.toHaveClass('conclusao')
    expect(onAtualizado).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: /concluir direto correr/i })).not.toBeDisabled()
  })

  it('500 ao concluir a sessão mantém o card sem animação', async () => {
    vi.mocked(execucaoApi.concluirExecucao).mockRejectedValue(new ApiError(500, 'Erro interno'))
    const user = userEvent.setup()
    renderLista(emAndamento)
    await user.click(screen.getByRole('button', { name: /concluir correr/i }))

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    expect(item()).not.toHaveClass('conclusao')
  })

  it('falha de rede no concluir direto mantém o card sem animação', async () => {
    vi.mocked(habitoApi.concluirHabitoDireto).mockRejectedValue(new TypeError('Failed to fetch'))
    renderLista(pendente)
    await concluirDireto('30')

    expect(await screen.findByText('Failed to fetch')).toBeInTheDocument()
    expect(item()).not.toHaveClass('conclusao')
  })

  it('com movimento reduzido o selo aparece de uma vez, sem classe de movimento', async () => {
    simularMovimentoReduzido(true)
    vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(10))
    renderLista(pendente)
    await concluirDireto('25')

    expect(await screen.findByLabelText('Parcial 25/30 min')).toBeInTheDocument()
    expect(item()).toHaveClass('conclusao--reduzido')
    expect(item()).not.toHaveClass('conclusao--movimento')
    expect(screen.getByRole('status')).toHaveTextContent('+10 XP')
  })
})
