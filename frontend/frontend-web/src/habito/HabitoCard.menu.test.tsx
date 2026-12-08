import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import * as execucaoApi from '../execucao/api/execucaoApi'
import type { ItemExecucaoResponse } from '../execucao/api/execucaoApi'
import { ToastProvider } from '../feedback/ToastProvider'
import { XpProgressProvider } from '../xp/XpProgressContext'
import type { HabitoResponse } from './api/habitoApi'
import { HabitoCard } from './HabitoCard'

vi.mock('../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))
vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn().mockResolvedValue(null) }))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../execucao/api/execucaoApi')>()
  return { ...actual, buscarSessaoAtiva: vi.fn(), concluirExecucao: vi.fn(), abortarExecucao: vi.fn() }
})
vi.mock('../planner/data', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../planner/data')>()
  return { ...actual, dataHojeIso: () => '2026-11-11' }
})

const ativo: HabitoResponse = {
  id: 'h-1',
  titulo: 'Ler',
  descricao: null,
  duracaoMinutos: 30,
  diasSemana: ['SEGUNDA', 'QUARTA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 2,
  melhorStreak: 5,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

const cb = { onPausar: vi.fn(), onReativar: vi.fn(), onExcluir: vi.fn(), onRestaurar: vi.fn() }

function renderCard(habito: HabitoResponse = ativo, extra: { feitoHoje?: boolean; acaoId?: string | null } = {}) {
  return render(
    <ToastProvider>
      <XpProgressProvider>
        <SessaoAtivaProvider>
          <MemoryRouter>
            <ul>
              <HabitoCard habito={habito} acaoId={extra.acaoId ?? null} feitoHoje={extra.feitoHoje} {...cb} />
            </ul>
          </MemoryRouter>
        </SessaoAtivaProvider>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

const menu = () => screen.findByRole('button', { name: 'Mais ações de Ler' })

describe('HabitoCard: menu de ações (H-12)', () => {
  beforeEach(() => {
    Object.values(cb).forEach((fn) => fn.mockReset())
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(null)
  })

  it('ativo hoje: Iniciar, Concluir e menu; Editar/Pausar/Excluir só dentro do menu', async () => {
    const user = userEvent.setup()
    renderCard()

    await menu()
    expect(screen.getByRole('button', { name: 'Iniciar Ler' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Concluir Ler' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Editar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()

    await user.click(await menu())
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pausar' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Excluir' })).toBeInTheDocument()
  })

  it.each([['Enter', '{Enter}'], ['espaço', ' ']])('abre o menu com %s no botão focado', async (_n, tecla) => {
    const user = userEvent.setup()
    renderCard()

    ;(await menu()).focus()
    await user.keyboard(tecla)

    expect(screen.getByRole('button', { name: 'Pausar' })).toBeInTheDocument()
  })

  it('pausar pelo menu chama onPausar e fecha o menu', async () => {
    const user = userEvent.setup()
    renderCard()

    await user.click(await menu())
    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    expect(cb.onPausar).toHaveBeenCalledWith('h-1')
    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
  })

  it('Esc fecha o menu e devolve o foco ao botão', async () => {
    const user = userEvent.setup()
    renderCard()

    await user.click(await menu())
    await user.keyboard('{Escape}')

    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
    expect(await menu()).toHaveFocus()
  })

  it('sessão ativa do hábito: Pausar do menu desabilitado com dica e sem chamar onPausar', async () => {
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({
      bloco: { id: 'b-1', duracaoMinutos: 30, ordem: 1 },
      tarefaResumo: null,
      habitoResumo: { id: 'h-1', titulo: 'Ler', horarioPreferencial: null, streakAtual: 0 },
      execucao: {
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: '2026-11-11T10:00:00Z',
        concluidoEm: null,
        abortadoEm: null,
      },
    } as ItemExecucaoResponse)
    const user = userEvent.setup()
    renderCard()

    expect(await screen.findByRole('button', { name: 'Pausar sessão de Ler' })).toBeInTheDocument()
    await user.click(await menu())
    const pausar = screen.getByRole('button', { name: 'Pausar' })
    expect(pausar).toBeDisabled()
    expect(pausar).toHaveAttribute('title', 'Indisponível com sessão ativa')
    await user.click(pausar)
    expect(cb.onPausar).not.toHaveBeenCalled()
  })

  it('métrica: Editar visível, sem Iniciar/Concluir', async () => {
    renderCard({ ...ativo, tipo: 'METRICA', metaDiaria: 5, unidade: 'pág', duracaoMinutos: null })

    await menu()
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Iniciar Ler' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Concluir Ler' })).not.toBeInTheDocument()
  })

  it('fora do dia: Editar visível, sem Iniciar/Concluir', async () => {
    renderCard({ ...ativo, diasSemana: ['DOMINGO'] })

    await menu()
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Iniciar Ler' })).not.toBeInTheDocument()
  })

  it('pausado: Reativar visível; menu com Editar e Excluir, sem Pausar', async () => {
    const user = userEvent.setup()
    renderCard({ ...ativo, status: 'PAUSADO' })

    await user.click(await screen.findByRole('button', { name: 'Reativar' }))
    expect(cb.onReativar).toHaveBeenCalledWith('h-1')
    await user.click(await menu())
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Excluir' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
  })

  it('excluído: Restaurar visível; menu só com Ver', async () => {
    const user = userEvent.setup()
    renderCard({ ...ativo, deletada: true, deletedAt: '2026-11-01T00:00:00Z' })

    await user.click(await screen.findByRole('button', { name: 'Restaurar' }))
    expect(cb.onRestaurar).toHaveBeenCalledWith('h-1')
    await user.click(await menu())
    expect(screen.getByRole('link', { name: 'Ver' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
  })

  it('feito hoje: selo em texto, borda verde, só Editar e menu', async () => {
    renderCard(ativo, { feitoHoje: true })

    const selo = await screen.findByText('✓ Feito hoje')
    expect(selo.closest('li')).toHaveClass('habito-card--feito')
    expect(screen.queryByRole('button', { name: 'Iniciar Ler' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Concluir Ler' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Editar' })).toBeInTheDocument()
  })

  it('sem feitoHoje não mostra selo nem borda verde', async () => {
    renderCard()

    await menu()
    expect(screen.queryByText(/feito hoje/i)).not.toBeInTheDocument()
    expect(document.querySelector('.habito-card--feito')).toBeNull()
  })

  it('ação pendente (acaoId) desabilita Pausar e Excluir: sem chamada dupla', async () => {
    const user = userEvent.setup()
    renderCard(ativo, { acaoId: 'h-1' })

    await user.click(await menu())
    await user.click(screen.getByRole('button', { name: 'Pausando…' }))
    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    expect(cb.onPausar).not.toHaveBeenCalled()
    expect(cb.onExcluir).not.toHaveBeenCalled()
  })

  it('Excluir do menu chama onExcluir com id e título (confirmação fica na página)', async () => {
    const user = userEvent.setup()
    renderCard()

    await user.click(await menu())
    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    expect(cb.onExcluir).toHaveBeenCalledWith('h-1', 'Ler')
  })
})
