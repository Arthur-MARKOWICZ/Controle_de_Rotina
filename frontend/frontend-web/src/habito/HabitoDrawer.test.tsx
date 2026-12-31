import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ToastProvider } from '../feedback/ToastProvider'
import * as objetivoApi from '../objetivo/api/objetivoApi'
import type { ObjetivoResponse } from '../objetivo/api/objetivoApi'
import * as habitoApi from './api/habitoApi'
import type { HabitoResponse } from './api/habitoApi'
import { HabitoDrawer } from './HabitoDrawer'

vi.mock('../execucao/SessaoAtivaContext', () => ({
  useSessaoAtiva: () => ({ sessao: null }),
}))

vi.mock('../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn(),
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
    criarHabito: vi.fn(),
    buscarHabito: vi.fn(),
    atualizarHabito: vi.fn(),
    excluirHabito: vi.fn(),
    restaurarHabito: vi.fn(),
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
  streakAtual: 1,
  melhorStreak: 3,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

const objetivoAtivo: ObjetivoResponse = {
  id: 'o1',
  titulo: 'Correr 10 km',
  descricao: null,
  prazo: null,
  status: 'ATIVO',
  concluidoEm: null,
  arquivadoEm: null,
  createdAt: '2026-11-01T12:00:00Z',
  updatedAt: '2026-11-01T12:00:00Z',
  progresso: null,
  inicio: null,
  alvo: null,
}

const aoCriar = vi.fn()
const aoAtualizar = vi.fn()

function ListaFake() {
  return <Outlet context={{ aoCriar, aoAtualizar }} />
}

function renderDrawer(path: string) {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/habitos" element={<ListaFake />}>
            <Route path="nova" element={<HabitoDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

describe('HabitoDrawer', () => {
  beforeEach(() => {
    aoCriar.mockReset()
    aoAtualizar.mockReset()
    vi.mocked(habitoApi.criarHabito).mockReset()
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.atualizarHabito).mockReset()
    vi.mocked(habitoApi.excluirHabito).mockReset()
    vi.mocked(habitoApi.restaurarHabito).mockReset()
    vi.mocked(habitoApi.buscarHistoricoHabito).mockReset().mockResolvedValue([])
    vi.mocked(objetivoApi.listarObjetivos).mockReset()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue({
      content: [objetivoAtivo],
      page: { size: 100, number: 0, totalElements: 1, totalPages: 1 },
    })
  })

  it('cria hábito válido e notifica a lista', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => {
      expect(habitoApi.criarHabito).toHaveBeenCalled()
    })
    expect(aoCriar).toHaveBeenCalledWith(habito)
    expect(await screen.findByText('Hábito criado')).toBeInTheDocument()
  })

  it('não chama a API quando a validação falha (nenhum dia)', async () => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Meditar')
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText(/pelo menos um dia/i)).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
    expect(aoCriar).not.toHaveBeenCalled()
  })

  it('criar com "Todos os dias" envia os 7 dias', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /todos os dias/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.criarHabito).mock.calls[0][0].diasSemana).toHaveLength(7)
  })

  it('Limpar + salvar mostra a mensagem dos atalhos e não chama a API', async () => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await user.click(screen.getByRole('button', { name: /^limpar$/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText(/use os atalhos/i)).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('chip 60 envia duracaoMinutos 60 ao criar', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: '60' }))
    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.criarHabito).mock.calls[0][0].duracaoMinutos).toBe(60)
  })

  it('"Outro" = 20 não chama a API e mostra o erro de múltiplo', async () => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: 'Outro' }))
    await user.clear(screen.getByLabelText('Duração (minutos)'))
    await user.type(screen.getByLabelText('Duração (minutos)'), '20')
    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(screen.getByLabelText('Duração (minutos)')).toHaveAccessibleDescription(/múltiplo de 15/)
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  describe('seção Histórico', () => {
    it('não mostra a seção nem consulta o histórico ao criar', async () => {
      renderDrawer('/habitos/nova')

      expect(await screen.findByLabelText('Título')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Histórico' })).not.toBeInTheDocument()
      expect(habitoApi.buscarHistoricoHabito).not.toHaveBeenCalled()
    })
  })
  describe('objetivos', () => {
    it('cria hábito vinculado ao objetivo escolhido', async () => {
      vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
      const user = userEvent.setup()
      renderDrawer('/habitos/nova')

      await user.type(screen.getByLabelText('Título'), 'Correr')
      await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
      await user.click(screen.getByRole('button', { name: /escolher metas/i }))
      await user.click(await screen.findByRole('button', { name: 'Correr 10 km' }))
      await user.click(screen.getByRole('button', { name: /criar hábito/i }))

      await waitFor(() => {
        expect(habitoApi.criarHabito).toHaveBeenCalledWith(
          expect.objectContaining({ titulo: 'Correr', objetivoIds: ['o1'] }),
        )
      })
    })
  })
  describe('descarte de alterações', () => {
    it('criar mantém Criar hábito habilitado sem alterações', async () => {
      renderDrawer('/habitos/nova')
      expect(await screen.findByRole('button', { name: /criar hábito/i })).toBeEnabled()
    })
  })
})
