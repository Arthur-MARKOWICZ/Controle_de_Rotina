import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import * as execucaoApi from '../execucao/api/execucaoApi'
import { ToastProvider } from '../feedback/ToastProvider'
import { XpProgressProvider } from '../xp/XpProgressContext'
import type { HabitoDoDia, HabitoResponse } from './api/habitoApi'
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

const ler: HabitoResponse = {
  id: 'h-ler',
  titulo: 'Ler',
  descricao: null,
  tipo: 'METRICA',
  duracaoMinutos: null,
  unidade: 'páginas',
  metaDiaria: 20,
  diasSemana: ['QUARTA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 3,
  melhorStreak: 5,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

const doDia = (valor: number, streakAtual = 3): HabitoDoDia => ({
  id: 'h-ler',
  titulo: 'Ler',
  tipo: 'METRICA',
  duracaoMinutos: null,
  unidade: 'páginas',
  metaDiaria: 20,
  valor,
  estado: valor >= 20 ? 'COMPLETO' : valor > 0 ? 'PARCIAL' : 'VAZIO',
  superou: valor > 20,
  xpDoDia: valor > 0 ? 6 : 0,
  horarioPreferencial: null,
  streakAtual,
  cumprido: valor > 0,
  noPlanoAprovado: false,
  execucaoAvulsa: null,
  execucaoNoPlano: null,
})

const cb = { onPausar: vi.fn(), onReativar: vi.fn(), onExcluir: vi.fn(), onRestaurar: vi.fn() }

function renderCard(
  habito: HabitoResponse = ler,
  extra: {
    feitoHoje?: boolean
    metricaDoDia?: HabitoDoDia | null
    metricaBloqueada?: boolean
    foraDoDia?: boolean
  } = {},
) {
  return render(
    <ToastProvider>
      <XpProgressProvider>
        <MemoryRouter>
          <SessaoAtivaProvider>
            <ul>
              <HabitoCard
                habito={habito}
                acaoId={null}
                feitoHoje={extra.feitoHoje}
                metricaDoDia={extra.metricaDoDia}
                metricaBloqueada={extra.metricaBloqueada}
                foraDoDia={extra.foraDoDia}
                dataDoDia="2026-11-11"
                {...cb}
              />
            </ul>
          </SessaoAtivaProvider>
        </MemoryRouter>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

describe('HabitoCard: contador de métrica', () => {
  beforeEach(() => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(null)
  })

  it('elegível mostra o contador, selo Parcial e Editar só no menu', async () => {
    const user = userEvent.setup()
    renderCard(ler, { metricaDoDia: doDia(12), feitoHoje: true })

    expect(await screen.findByRole('group', { name: 'Progresso de hoje de Ler' })).toBeInTheDocument()
    expect(screen.getByText('Parcial')).toBeInTheDocument()
    expect(screen.queryByText('✓ Feito hoje')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ler' }).closest('li')).not.toHaveClass('habito-card--feito')
    expect(screen.queryByRole('link', { name: 'Editar' })).not.toBeInTheDocument()
    expect(document.querySelectorAll('li li')).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Mais ações de Ler' }))
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
  })

  it('valor 0 não mostra selo e o contador continua visível', async () => {
    renderCard(ler, { metricaDoDia: doDia(0) })

    expect(await screen.findByRole('button', { name: /0\/20 páginas/ })).toBeInTheDocument()
    expect(screen.queryByText('Parcial')).not.toBeInTheDocument()
    expect(screen.queryByText('Alvo batido')).not.toBeInTheDocument()
  })

  it('alvo batido mantém o contador e o selo', async () => {
    renderCard(ler, { metricaDoDia: doDia(20) })

    expect(await screen.findByText('Alvo batido')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).toBeEnabled()
  })

  it('pausado não mostra contador e oferece Reativar', async () => {
    renderCard({ ...ler, status: 'PAUSADO' }, { metricaDoDia: doDia(12) })

    expect(await screen.findByRole('button', { name: 'Reativar' })).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: /progresso de hoje/i })).not.toBeInTheDocument()
  })

  it('excluído não mostra contador e oferece Restaurar', async () => {
    renderCard(
      { ...ler, deletada: true, deletedAt: '2026-11-01T00:00:00Z' },
      { metricaDoDia: doDia(12) },
    )

    expect(await screen.findByRole('button', { name: 'Restaurar' })).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: /progresso de hoje/i })).not.toBeInTheDocument()
  })

  it('fora do dia mostra Editar, o texto e nenhum contador', async () => {
    renderCard(ler, { foraDoDia: true })

    expect(await screen.findByText('Não agendado para hoje')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: /progresso de hoje/i })).not.toBeInTheDocument()
  })

  it('falha do do-dia bloqueia o contador em —/N e mantém Editar', async () => {
    renderCard(ler, { metricaBloqueada: true })

    expect(await screen.findByText('—/20 páginas')).toBeInTheDocument()
    expect(screen.queryByText('0/20 páginas')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).toBeDisabled()
  })

  it('hábito TEMPO cumprido continua com Feito hoje', async () => {
    renderCard(
      {
        ...ler,
        tipo: 'TEMPO',
        duracaoMinutos: 30,
        unidade: null,
        metaDiaria: null,
      },
      { feitoHoje: true },
    )

    expect(await screen.findByText('✓ Feito hoje')).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: /progresso de hoje/i })).not.toBeInTheDocument()
  })
})
