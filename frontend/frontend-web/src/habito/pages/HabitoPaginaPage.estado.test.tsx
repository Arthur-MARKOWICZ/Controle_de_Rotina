import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as habitoApi from '../api/habitoApi'
import type { HabitoResponse } from '../api/habitoApi'
import { HabitoPaginaPage } from './HabitoPaginaPage'

const sessaoMock = vi.hoisted(() => ({ atual: null as { habitoId: string } | null }))

vi.mock('../../execucao/SessaoAtivaContext', () => ({
  useSessaoAtiva: () => ({ sessao: sessaoMock.atual }),
}))

vi.mock('../../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn().mockResolvedValue({
    content: [],
    page: { size: 100, number: 0, totalElements: 0, totalPages: 0 },
  }),
}))

vi.mock('../../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

vi.mock('../api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/habitoApi')>()
  return {
    ...actual,
    buscarHabito: vi.fn(),
    pausarHabito: vi.fn(),
    reativarHabito: vi.fn(),
    excluirHabito: vi.fn(),
    buscarHistoricoHabito: vi.fn(),
  }
})

const habito: HabitoResponse = {
  id: 'h-1',
  titulo: 'Correr',
  descricao: null,
  duracaoMinutos: 30,
  diasSemana: ['SEGUNDA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 5,
  melhorStreak: 12,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

function Url() {
  const l = useLocation()
  return <p data-testid="url">{l.pathname + l.search}</p>
}

async function abrir(h: HabitoResponse = habito) {
  vi.mocked(habitoApi.buscarHabito).mockResolvedValue(h)
  render(
    <ToastProvider>
      <MemoryRouter initialEntries={['/habitos/h-1']}>
        <Routes>
          <Route path="/habitos" element={<Url />} />
          <Route path="/habitos/:id" element={<HabitoPaginaPage />} />
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
  await screen.findByRole('heading', { level: 1, name: h.titulo })
}

const badge = () => screen.getByTestId('habito-status-badge')

describe('HabitoPaginaPage: estado, pausar/reativar, histórico e zona de risco', () => {
  beforeEach(() => {
    sessaoMock.atual = null
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.pausarHabito).mockReset()
    vi.mocked(habitoApi.reativarHabito).mockReset()
    vi.mocked(habitoApi.excluirHabito).mockReset()
    vi.mocked(habitoApi.buscarHistoricoHabito).mockReset().mockResolvedValue([])
  })

  it('sequência 0 é exibida como 0', async () => {
    await abrir({ ...habito, streakAtual: 0, melhorStreak: 0 })
    expect(screen.getByText(/Sequência/)).toHaveTextContent('Sequência 0 · Melhor 0')
  })

  it('hábito pausado mostra badge Pausado e Reativar, sem Pausar', async () => {
    await abrir({ ...habito, status: 'PAUSADO' })
    expect(badge()).toHaveTextContent('Pausado')
    expect(screen.getByRole('button', { name: 'Reativar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
  })

  it('pausar muda o badge para Pausado, vira Reativar e mostra toast', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockResolvedValue({ ...habito, status: 'PAUSADO' })

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    expect(await screen.findByRole('button', { name: 'Reativar' })).toBeInTheDocument()
    expect(badge()).toHaveTextContent('Pausado')
    expect(screen.getByText('Hábito pausado')).toBeInTheDocument()
  })

  it('reativar volta para Ativo', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, status: 'PAUSADO' })
    vi.mocked(habitoApi.reativarHabito).mockResolvedValue(habito)

    await user.click(screen.getByRole('button', { name: 'Reativar' }))

    expect(await screen.findByRole('button', { name: 'Pausar' })).toBeInTheDocument()
    expect(badge()).toHaveTextContent('Ativo')
    expect(screen.getByText('Hábito reativado')).toBeInTheDocument()
  })

  it('409 ao pausar mostra a mensagem do servidor e mantém o badge', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockRejectedValue(new ApiError(409, 'Hábito já está pausado'))

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    expect(await screen.findByText('Hábito já está pausado')).toBeInTheDocument()
    expect(badge()).toHaveTextContent('Ativo')
  })

  it('falha de rede ao pausar mostra a mensagem padrão e mantém o badge', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockRejectedValue(new TypeError('Failed to fetch'))

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    expect(await screen.findByText('Não foi possível pausar o hábito.')).toBeInTheDocument()
    expect(badge()).toHaveTextContent('Ativo')
  })

  it('pausar com seção em edição preserva o que foi digitado', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockResolvedValue({ ...habito, status: 'PAUSADO' })
    await user.click(screen.getByRole('button', { name: 'Editar como medir' }))
    await user.type(screen.getByLabelText('Título'), ' longa')

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    await screen.findByRole('button', { name: 'Reativar' })
    expect(badge()).toHaveTextContent('Pausado')
    expect(screen.getByLabelText('Título')).toHaveValue('Correr longa')
  })

  it('duplo clique em Pausar chama a API uma vez', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockReturnValue(new Promise(() => {}))

    await user.click(screen.getByRole('button', { name: 'Pausar' }))
    await user.click(screen.getByRole('button', { name: 'Pausando…' }))

    expect(habitoApi.pausarHabito).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('button', { name: 'Pausando…' })).toHaveAttribute('aria-busy', 'true')
  })

  it('sessão do mesmo hábito desabilita Pausar com a dica ligada por aria-describedby', async () => {
    const user = userEvent.setup()
    sessaoMock.atual = { habitoId: 'h-1' }
    await abrir()

    const botao = screen.getByRole('button', { name: 'Pausar' })
    expect(botao).toBeDisabled()
    expect(botao).toHaveAccessibleDescription('Finalize a sessão para pausar')
    await user.click(botao)
    expect(habitoApi.pausarHabito).not.toHaveBeenCalled()
  })

  it('sessão de outro hábito mantém Pausar habilitado e sem dica', async () => {
    sessaoMock.atual = { habitoId: 'outro' }
    await abrir()
    expect(screen.getByRole('button', { name: 'Pausar' })).toBeEnabled()
    expect(screen.queryByText('Finalize a sessão para pausar')).not.toBeInTheDocument()
  })

  it('Reativar não é bloqueado por sessão do mesmo hábito', async () => {
    sessaoMock.atual = { habitoId: 'h-1' }
    await abrir({ ...habito, status: 'PAUSADO' })
    expect(screen.getByRole('button', { name: 'Reativar' })).toBeEnabled()
  })

  async function excluirPeloMenu(user: ReturnType<typeof userEvent.setup>) {
    await user.click(screen.getByRole('button', { name: 'Mais ações do hábito' }))
    await user.click(screen.getByRole('menuitem', { name: 'Excluir hábito' }))
  }

  it('Excluir só existe no menu ⋯, sem botão solto nem zona de risco', async () => {
    const user = userEvent.setup()
    await abrir()
    expect(screen.queryByRole('button', { name: 'Excluir hábito' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Zona de risco' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Mais ações do hábito' }))
    expect(screen.getAllByRole('menuitem', { name: 'Excluir hábito' })).toHaveLength(1)
  })

  it('cancelar a exclusão não exclui e a página permanece', async () => {
    const user = userEvent.setup()
    await abrir()

    await excluirPeloMenu(user)
    await user.click(await screen.findByRole('button', { name: 'Cancelar' }))

    expect(habitoApi.excluirHabito).not.toHaveBeenCalled()
    expect(badge()).toHaveTextContent('Ativo')
    expect(screen.queryByTestId('url')).not.toBeInTheDocument()
  })

  it('confirmar a exclusão exclui e volta para /habitos', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.excluirHabito).mockResolvedValue(undefined)

    await excluirPeloMenu(user)
    await user.click(await screen.findByRole('button', { name: 'Excluir' }))

    await waitFor(() => expect(habitoApi.excluirHabito).toHaveBeenCalledWith('h-1'))
    expect(await screen.findByTestId('url')).toHaveTextContent('/habitos')
  })

  it('erro ao excluir mostra o alerta e permanece na página', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.excluirHabito).mockRejectedValue(new ApiError(500, 'Falha ao excluir'))

    await excluirPeloMenu(user)
    await user.click(await screen.findByRole('button', { name: 'Excluir' }))

    expect(await screen.findByText('Falha ao excluir')).toBeInTheDocument()
    expect(screen.queryByTestId('url')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Mais ações do hábito' }))
    expect(screen.getByRole('menuitem', { name: 'Excluir hábito' })).not.toHaveAttribute('aria-disabled')
  })

  it('mostra o histórico do hábito e consulta com o id', async () => {
    vi.mocked(habitoApi.buscarHistoricoHabito).mockResolvedValue([
      { data: '2026-11-10', minutosDedicados: 30, metaMinutos: 30, suficiente: true, origem: 'INFORMADO' },
    ])
    await abrir()

    expect(await screen.findByText('Meta atingida')).toBeInTheDocument()
    expect(habitoApi.buscarHistoricoHabito).toHaveBeenCalledWith('h-1')
  })

  it('erro no histórico mostra "Tentar de novo" sem derrubar as demais seções', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.buscarHistoricoHabito).mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
    await abrir()

    expect(await screen.findByText(/não foi possível carregar o histórico/i)).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Agenda' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Editar agenda' }))
    fireEvent.change(screen.getByLabelText(/horário preferencial/i), { target: { value: '06:00' } })
    expect(screen.getByRole('button', { name: 'Salvar agenda' })).toBeEnabled()

    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    await waitFor(() => expect(habitoApi.buscarHistoricoHabito).toHaveBeenCalledTimes(2))
  })
})
