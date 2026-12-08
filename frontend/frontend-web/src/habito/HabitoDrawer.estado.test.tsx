import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import * as habitoApi from './api/habitoApi'
import type { HabitoResponse } from './api/habitoApi'
import { HabitoDrawer } from './HabitoDrawer'

const sessaoMock = vi.hoisted(() => ({ atual: null as { habitoId: string } | null }))

vi.mock('../execucao/SessaoAtivaContext', () => ({
  useSessaoAtiva: () => ({ sessao: sessaoMock.atual }),
}))

vi.mock('../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn().mockResolvedValue({
    content: [],
    page: { size: 100, number: 0, totalElements: 0, totalPages: 0 },
  }),
}))

vi.mock('../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return {
    ...actual,
    buscarHabito: vi.fn(),
    pausarHabito: vi.fn(),
    reativarHabito: vi.fn(),
    excluirHabito: vi.fn(),
    buscarHistoricoHabito: vi.fn().mockResolvedValue([]),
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

const aoAtualizar = vi.fn()

function ListaFake() {
  return <Outlet context={{ aoCriar: vi.fn(), aoAtualizar }} />
}

function renderDrawer(path = '/habitos/h-1') {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/habitos" element={<ListaFake />}>
            <Route path="nova" element={<HabitoDrawer />} />
            <Route path=":id" element={<HabitoDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

async function abrir(h: HabitoResponse = habito) {
  vi.mocked(habitoApi.buscarHabito).mockResolvedValue(h)
  renderDrawer()
  await screen.findByLabelText('Título')
}

describe('HabitoDrawer: estado, pausar/reativar e zona de risco', () => {
  beforeEach(() => {
    sessaoMock.atual = null
    aoAtualizar.mockReset()
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.pausarHabito).mockReset()
    vi.mocked(habitoApi.reativarHabito).mockReset()
    vi.mocked(habitoApi.excluirHabito).mockReset()
  })

  it('hábito ativo mostra badge Ativo, sequência 5/12 e sem a linha antiga', async () => {
    await abrir()

    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Ativo')
    const bloco = screen.getByRole('region', { name: 'Estado' })
    expect(bloco).toHaveTextContent('Sequência 5 · Melhor 12')
    expect(screen.queryByText(/Sequência atual:/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pausar' })).toBeEnabled()
  })

  it('sequência 0 é exibida como 0', async () => {
    await abrir({ ...habito, streakAtual: 0, melhorStreak: 0 })
    expect(screen.getByRole('region', { name: 'Estado' })).toHaveTextContent('Sequência 0 · Melhor 0')
  })

  it('hábito pausado mostra badge Pausado e Reativar', async () => {
    await abrir({ ...habito, status: 'PAUSADO' })
    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Pausado')
    expect(screen.getByRole('button', { name: 'Reativar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
  })

  it('hábito excluído mostra badge Excluído, sem Pausar, Reativar, Excluir nem zona de risco', async () => {
    await abrir({ ...habito, deletada: true, deletedAt: '2026-02-01T10:00:00Z' })
    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Excluído')
    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reativar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir hábito' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Zona de risco' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Restaurar' })).toBeInTheDocument()
  })

  it('modo criar não tem badge, Estado nem Zona de risco', async () => {
    renderDrawer('/habitos/nova')
    await screen.findByLabelText('Título')
    expect(screen.queryByTestId('habito-status-badge')).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Estado' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Zona de risco' })).not.toBeInTheDocument()
  })

  it('pausar muda para PAUSADO, vira Reativar, avisa a lista e mostra toast', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockResolvedValue({ ...habito, status: 'PAUSADO' })

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    expect(await screen.findByRole('button', { name: 'Reativar' })).toBeInTheDocument()
    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Pausado')
    expect(aoAtualizar).toHaveBeenCalledWith(expect.objectContaining({ status: 'PAUSADO' }))
    expect(screen.getByText('Hábito pausado')).toBeInTheDocument()
  })

  it('reativar volta para ATIVO', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, status: 'PAUSADO' })
    vi.mocked(habitoApi.reativarHabito).mockResolvedValue({ ...habito, status: 'ATIVO' })

    await user.click(screen.getByRole('button', { name: 'Reativar' }))

    expect(await screen.findByRole('button', { name: 'Pausar' })).toBeInTheDocument()
    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Ativo')
    expect(screen.getByText('Hábito reativado')).toBeInTheDocument()
  })

  it('409 mostra a mensagem do servidor e mantém o status', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockRejectedValue(new ApiError(409, 'Hábito já está pausado'))

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    expect(await screen.findByText('Hábito já está pausado')).toBeInTheDocument()
    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Ativo')
    expect(aoAtualizar).not.toHaveBeenCalled()
  })

  it('falha de rede mostra "Não foi possível pausar o hábito." e mantém o status', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockRejectedValue(new TypeError('Failed to fetch'))

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    expect(await screen.findByText('Não foi possível pausar o hábito.')).toBeInTheDocument()
    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Ativo')
  })

  it('pausar preserva o título digitado e o aviso de alterações não salvas', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockResolvedValue({ ...habito, status: 'PAUSADO' })
    await user.type(screen.getByLabelText('Título'), ' longa')

    await user.click(screen.getByRole('button', { name: 'Pausar' }))

    await screen.findByRole('button', { name: 'Reativar' })
    expect(screen.getByLabelText('Título')).toHaveValue('Correr longa')
    expect(screen.getByText(/Alterações não salvas/)).toBeInTheDocument()
  })

  it('duplo clique em Pausar chama a API uma vez', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.pausarHabito).mockReturnValue(new Promise(() => {}))

    const botao = screen.getByRole('button', { name: 'Pausar' })
    await user.click(botao)
    await user.click(botao)

    expect(habitoApi.pausarHabito).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('button', { name: 'Pausando…' })).toHaveAttribute('aria-busy', 'true')
  })

  it('sessão do mesmo hábito desabilita Pausar com dica ligada por aria-describedby', async () => {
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

  it('Excluir só existe na zona de risco', async () => {
    await abrir()
    const zona = screen.getByRole('region', { name: 'Zona de risco' })
    expect(screen.getAllByRole('button', { name: 'Excluir hábito' })).toHaveLength(1)
    expect(zona).toContainElement(screen.getByRole('button', { name: 'Excluir hábito' }))
  })

  it('confirmar a exclusão exclui e avisa a lista; cancelar não exclui', async () => {
    const user = userEvent.setup()
    await abrir()

    await user.click(screen.getByRole('button', { name: 'Excluir hábito' }))
    await user.click(await screen.findByRole('button', { name: 'Cancelar' }))
    expect(habitoApi.excluirHabito).not.toHaveBeenCalled()

    vi.mocked(habitoApi.excluirHabito).mockResolvedValue(undefined)
    await user.click(screen.getByRole('button', { name: 'Excluir hábito' }))
    await user.click(await screen.findByRole('button', { name: 'Excluir' }))
    await waitFor(() => expect(habitoApi.excluirHabito).toHaveBeenCalledWith('h-1'))
    expect(aoAtualizar).toHaveBeenCalledWith(expect.objectContaining({ deletada: true }))
  })

  it('erro ao excluir mostra o alerta', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.excluirHabito).mockRejectedValue(new ApiError(500, 'Falha ao excluir'))

    await user.click(screen.getByRole('button', { name: 'Excluir hábito' }))
    await user.click(await screen.findByRole('button', { name: 'Excluir' }))

    expect(await screen.findByText('Falha ao excluir')).toBeInTheDocument()
    expect(aoAtualizar).not.toHaveBeenCalled()
  })
})
