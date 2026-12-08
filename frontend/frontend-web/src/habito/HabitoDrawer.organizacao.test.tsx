import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ToastProvider } from '../feedback/ToastProvider'
import * as habitoApi from './api/habitoApi'
import type { HabitoResponse } from './api/habitoApi'
import { HabitoDrawer } from './HabitoDrawer'

vi.mock('../execucao/SessaoAtivaContext', () => ({
  useSessaoAtiva: () => ({ sessao: null }),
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
    criarHabito: vi.fn(),
    buscarHabito: vi.fn(),
    atualizarHabito: vi.fn(),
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
  streakAtual: 1,
  melhorStreak: 3,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

function renderDrawer(path = '/habitos/nova') {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route
            path="/habitos"
            element={<Outlet context={{ aoCriar: vi.fn(), aoAtualizar: vi.fn() }} />}
          >
            <Route path="nova" element={<HabitoDrawer />} />
            <Route path=":id" element={<HabitoDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

const organizacao = () => screen.getByText('Organização (opcional)').closest('details')!

describe('HabitoDrawer: Organização e foco inicial', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.criarHabito).mockReset()
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.buscarHistoricoHabito).mockReset().mockResolvedValue([])
  })

  it('criar: foca o Título e a seção Organização começa recolhida', () => {
    renderDrawer()
    expect(screen.getByLabelText('Título')).toHaveFocus()
    expect(organizacao()).not.toHaveAttribute('open')
  })

  it('criar só com Título, dias e duração, sem abrir Organização', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalledTimes(1))
    expect(vi.mocked(habitoApi.criarHabito).mock.calls[0][0]).toMatchObject({
      titulo: 'Correr',
      descricao: null,
      tagIds: [],
      objetivoIds: [],
    })
  })

  it('descrição digitada e recolhida ainda vai no envio', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    renderDrawer()

    await user.click(screen.getByText('Organização (opcional)'))
    await user.type(screen.getByLabelText(/descrição/i), 'Nota')
    await user.click(screen.getByText('Organização (opcional)'))
    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalledTimes(1))
    expect(vi.mocked(habitoApi.criarHabito).mock.calls[0][0]).toMatchObject({ descricao: 'Nota' })
  })

  it('editar: não força foco no Título e mantém Organização recolhida sem valores', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
    renderDrawer('/habitos/h-1')

    await screen.findByDisplayValue('Correr')
    expect(screen.getByLabelText('Título')).not.toHaveFocus()
    expect(organizacao()).not.toHaveAttribute('open')
  })

  it('editar com descrição abre a seção com o valor', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue({ ...habito, descricao: 'Treino leve' })
    renderDrawer('/habitos/h-1')

    expect(await screen.findByDisplayValue('Treino leve')).toBeInTheDocument()
    expect(organizacao()).toHaveAttribute('open')
  })

  it('descrição inválida com a seção recolhida: abre, mostra a mensagem, foca e não envia', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await user.click(screen.getByText('Organização (opcional)')) // abre para colar o valor
    fireEvent.change(screen.getByLabelText(/descrição/i), { target: { value: 'x'.repeat(2001) } })
    await user.click(screen.getByText('Organização (opcional)')) // recolhe
    expect(organizacao()).not.toHaveAttribute('open')

    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(organizacao()).toHaveAttribute('open')
    expect(screen.getByLabelText(/descrição/i)).toHaveAccessibleDescription(/no máximo 2000/)
    expect(screen.getByLabelText(/descrição/i)).toHaveFocus()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('item do resumo de erros abre a seção recolhida e foca a descrição', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await user.click(screen.getByText('Organização (opcional)'))
    fireEvent.change(screen.getByLabelText(/descrição/i), { target: { value: 'x'.repeat(2001) } })
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))
    await user.click(screen.getByText('Organização (opcional)')) // recolhe depois do erro
    expect(organizacao()).not.toHaveAttribute('open')

    await user.click(screen.getByRole('button', { name: 'Descrição' }))

    expect(organizacao()).toHaveAttribute('open')
    expect(screen.getByLabelText(/descrição/i)).toHaveFocus()
  })
})
