import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { definirDuracaoConclusaoPadrao } from '../conclusao/useConclusaoAnimada'
import { ToastProvider } from '../feedback/ToastProvider'
import { dataHojeIso } from '../planner/data'
import { simularMovimentoReduzido } from '../test/conclusaoFixtures'
import * as xpContext from '../xp/XpProgressContext'
import type { XpProgresso } from '../xp/types'
import * as habitoApi from './api/habitoApi'
import type { HabitoDoDia, MetricaDia } from './api/habitoApi'
import { HabitoDoDiaLista } from './HabitoDoDiaLista'

vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return {
    ...actual,
    lancarMetrica: vi.fn(),
    definirValorMetrica: vi.fn(),
    listarHabitosDoDia: vi.fn(),
  }
})

const aplicarProgresso = vi.fn()
const hoje = dataHojeIso()

function usarProgresso(progresso: XpProgresso | null) {
  vi.spyOn(xpContext, 'useXpProgress').mockReturnValue({
    progresso,
    nomeUsuario: null,
    aplicarProgresso,
  })
}

function habito(valor: number, xpDoDia: number): HabitoDoDia {
  return {
    id: 'h-m',
    titulo: 'Ler',
    tipo: 'METRICA',
    duracaoMinutos: null,
    unidade: 'págs',
    metaDiaria: 20,
    valor,
    estado: valor >= 20 ? 'COMPLETO' : valor > 0 ? 'PARCIAL' : 'VAZIO',
    superou: valor > 20,
    xpDoDia,
    horarioPreferencial: null,
    streakAtual: 1,
    cumprido: valor > 0,
    noPlanoAprovado: false,
    execucaoAvulsa: null,
    execucaoNoPlano: null,
  }
}

function resposta(valor: number, xpAnterior: number, xpDoDia: number, nivel = 1): MetricaDia {
  return {
    habitoId: 'h-m',
    data: hoje,
    valor,
    metaDia: 20,
    estado: valor >= 20 ? 'COMPLETO' : valor > 0 ? 'PARCIAL' : 'VAZIO',
    superou: valor > 20,
    xpDoDia,
    xpAnterior,
    streakAtual: 1,
    melhorStreak: 1,
    progresso: { xpTotal: xpDoDia, nivel, xpNoNivel: xpDoDia, xpParaProximoNivel: 100 },
  }
}

function renderItem(h: HabitoDoDia) {
  return render(
    <ToastProvider>
      <MemoryRouter>
        <HabitoDoDiaLista habitos={[h]} data={hoje} onAtualizado={vi.fn()} />
      </MemoryRouter>
    </ToastProvider>,
  )
}

const card = () => screen.getByRole('listitem', { name: 'Ler' })

describe('HabitoMetricaItem: chip de XP e celebração (#111)', () => {
  beforeEach(() => {
    definirDuracaoConclusaoPadrao(5000)
    vi.mocked(habitoApi.lancarMetrica).mockReset()
    aplicarProgresso.mockReset()
    usarProgresso(null)
  })

  afterEach(() => {
    definirDuracaoConclusaoPadrao(null)
    vi.unstubAllGlobals()
  })

  it('lançamento que sobe o XP mostra o chip com a variação, sem toast e sem celebração', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(15, 5, 8))
    const user = userEvent.setup()
    renderItem(habito(10, 5))

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))

    expect(await screen.findByText('+3 XP', { selector: '.conclusao__xp' })).toBeInTheDocument()
    expect(card()).toHaveClass('conclusao--xp-solto')
    expect(card()).not.toHaveClass('conclusao--ativa')
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('cruzar a meta (18 → 23) celebra e o card continua na lista', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(23, 9, 10))
    const user = userEvent.setup()
    renderItem(habito(18, 9))

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))

    await screen.findByText('+1 XP', { selector: '.conclusao__xp' })
    expect(card()).toHaveClass('conclusao--ativa', 'conclusao--meta')
    expect(card()).not.toHaveClass('conclusao--recolhe')
    expect(screen.getByText('Superou +3')).toBeInTheDocument()
  })

  it('continuar acima da meta (23 → 24) não celebra de novo e não mostra chip sem ganho', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(24, 10, 10))
    const user = userEvent.setup()
    renderItem(habito(23, 10))

    await user.click(screen.getByRole('button', { name: /adicionar 1 a ler/i }))

    expect(await screen.findByRole('button', { name: /24\/20 págs/ })).toBeInTheDocument()
    expect(card().className).not.toMatch(/conclusao/)
    expect(document.querySelector('.conclusao__xp')).toBeNull()
  })

  it('desfazer (−1) não mostra chip nem celebra', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(11, 6, 5))
    const user = userEvent.setup()
    renderItem(habito(12, 6))

    await user.click(screen.getByRole('button', { name: /desfazer 1 de ler/i }))

    expect(await screen.findByRole('button', { name: /11\/20 págs/ })).toBeInTheDocument()
    expect(card().className).not.toMatch(/conclusao/)
    expect(document.querySelector('.conclusao__xp')).toBeNull()
  })

  it('desfazer abaixo da meta e cruzar de novo celebra uma vez só no segundo cruzamento', async () => {
    vi.mocked(habitoApi.lancarMetrica)
      .mockResolvedValueOnce(resposta(19, 10, 10))
      .mockResolvedValueOnce(resposta(20, 10, 10))
    const user = userEvent.setup()
    renderItem(habito(20, 10))

    await user.click(screen.getByRole('button', { name: /desfazer 1 de ler/i }))
    await screen.findByRole('button', { name: /19\/20 págs/ })
    expect(card().className).not.toMatch(/conclusao--ativa/)

    await user.click(screen.getByRole('button', { name: /adicionar 1 a ler/i }))
    await screen.findByRole('button', { name: /20\/20 págs/ })
    expect(card()).toHaveClass('conclusao--ativa', 'conclusao--meta')
  })

  it('subida de nível mostra o toast "Nível N!" além do chip', async () => {
    usarProgresso({ xpTotal: 95, nivel: 1, xpNoNivel: 95, xpParaProximoNivel: 5 })
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(15, 5, 8, 2))
    const user = userEvent.setup()
    renderItem(habito(10, 5))

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))

    expect(await screen.findByText('Nível 2!')).toBeInTheDocument()
    expect(screen.getByText('+3 XP', { selector: '.conclusao__xp' })).toBeInTheDocument()
  })

  it('movimento reduzido: cruzar a meta mostra o estado final sem chip flutuante', async () => {
    simularMovimentoReduzido(true)
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(23, 9, 10))
    const user = userEvent.setup()
    renderItem(habito(18, 9))

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))

    expect(await screen.findByText('Superou +3')).toBeInTheDocument()
    expect(card()).toHaveClass('conclusao--reduzido')
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(document.querySelector('.conclusao__varredura')).toBeNull()
  })

  it('movimento reduzido: lançamento comum não mostra chip', async () => {
    simularMovimentoReduzido(true)
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(15, 5, 8))
    const user = userEvent.setup()
    renderItem(habito(10, 5))

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))

    expect(await screen.findByRole('button', { name: /15\/20 págs/ })).toBeInTheDocument()
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(card().className).not.toMatch(/conclusao/)
  })

  it.each([
    ['500', new ApiError(500, 'Erro interno')],
    ['timeout', new Error('Tempo esgotado')],
    ['HTML do proxy', new ApiError(200, 'Resposta HTML da SPA em vez de JSON')],
  ])('falha (%s) reverte o contador sem chip, celebração nem toast de nível', async (_n, erro) => {
    usarProgresso({ xpTotal: 95, nivel: 1, xpNoNivel: 95, xpParaProximoNivel: 5 })
    vi.mocked(habitoApi.lancarMetrica).mockRejectedValue(erro)
    const user = userEvent.setup()
    renderItem(habito(18, 9))

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))

    expect(await screen.findByRole('button', { name: /18\/20 págs/ })).toBeInTheDocument()
    expect(card().className).not.toMatch(/conclusao/)
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(screen.queryByText(/Nível \d+!/)).not.toBeInTheDocument()
    expect(aplicarProgresso).not.toHaveBeenCalled()
  })

  it('o efeito some sozinho depois da duração', async () => {
    definirDuracaoConclusaoPadrao(200)
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(15, 5, 8))
    const user = userEvent.setup()
    renderItem(habito(10, 5))

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))
    await screen.findByText('+3 XP', { selector: '.conclusao__xp' })
    await act(async () => {
      await new Promise((r) => setTimeout(r, 300))
    })

    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(card().className).not.toMatch(/conclusao/)
  })
})
