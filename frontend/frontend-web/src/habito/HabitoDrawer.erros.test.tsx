import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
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

function ListaFake() {
  return <Outlet context={{ aoCriar: vi.fn(), aoAtualizar: vi.fn() }} />
}

function renderDrawer(path = '/habitos/nova') {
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

const salvar = (user: ReturnType<typeof userEvent.setup>) =>
  user.click(screen.getByRole('button', { name: /criar hábito/i }))

describe('HabitoDrawer: validação por campo', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.criarHabito).mockReset()
    vi.mocked(habitoApi.buscarHabito).mockReset()
  })

  it('título vazio mostra a mensagem no campo e não chama a API', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await salvar(user)

    expect(screen.getByLabelText('Título')).toHaveAccessibleDescription('Informe o título.')
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('duração 20 mostra a mensagem de múltiplo de 15 no campo', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: 'Outro' }))
    await user.clear(screen.getByLabelText('Duração (minutos)'))
    await user.type(screen.getByLabelText('Duração (minutos)'), '20')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await salvar(user)

    expect(screen.getByLabelText('Duração (minutos)')).toHaveAccessibleDescription(/múltiplo de 15/)
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('foca o primeiro campo inválido', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await salvar(user)

    expect(screen.getByLabelText('Título')).toHaveFocus()
  })

  it('só dias inválidos: foca o primeiro atalho', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await salvar(user)

    expect(screen.getByRole('button', { name: /todos os dias/i })).toHaveFocus()
  })

  it('resumo no plural lista os campos na ordem e é um alert', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await salvar(user)

    const resumo = screen.getByRole('alert')
    expect(within(resumo).getByText('2 campos precisam de atenção')).toBeInTheDocument()
    const itens = within(resumo).getAllByRole('listitem').map((li) => li.textContent)
    expect(itens).toEqual(['Título', 'Dias da semana'])
  })

  it('resumo no singular', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await salvar(user)

    expect(screen.getByText('1 campo precisa de atenção')).toBeInTheDocument()
  })

  it('item do resumo foca o campo', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await salvar(user)
    await user.click(within(screen.getByRole('alert')).getByRole('button', { name: 'Dias da semana' }))

    expect(screen.getByRole('button', { name: /todos os dias/i })).toHaveFocus()
  })

  it('corrigir o campo remove só o seu erro e o resumo some com o último', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await salvar(user)
    await user.type(screen.getByLabelText('Título'), 'C')

    expect(screen.getByText('1 campo precisa de atenção')).toBeInTheDocument()
    expect(screen.queryByText('Informe o título.')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /dias úteis/i }))

    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByText(/pelo menos um dia/i)).not.toBeInTheDocument()
  })

  it('mensagens de campo não duplicam o anúncio (um único alert)', async () => {
    const user = userEvent.setup()
    renderDrawer()

    await salvar(user)

    expect(screen.getAllByRole('alert')).toHaveLength(1)
  })

  it('salvar válido não mostra mensagens nem resumo', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await salvar(user)

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalledTimes(1))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(document.querySelector('[aria-invalid]')).toBeNull()
  })

  it('409 de título duplicado na criação mostra a mensagem e mantém o título digitado', async () => {
    vi.mocked(habitoApi.criarHabito).mockRejectedValue(
      new ApiError(409, 'Já existe um hábito com este título.', 'Hábito já existe', { titulo: 'Ler' }),
    )
    const user = userEvent.setup()
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Ler')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await salvar(user)

    expect(await screen.findByText('Já existe um hábito com este título.')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Ler')
    expect(screen.getByRole('button', { name: /criar hábito/i })).toBeEnabled()
  })

  it.each([
    [409, 'Título duplicado'],
    [500, 'Erro interno'],
  ])('%i do servidor aparece no alerta final e não marca campos', async (status, msg) => {
    vi.mocked(habitoApi.criarHabito).mockRejectedValue(new ApiError(status, msg))
    const user = userEvent.setup()
    renderDrawer()

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await salvar(user)

    expect(await screen.findByText(msg)).toBeInTheDocument()
    expect(document.querySelector('[aria-invalid]')).toBeNull()
    expect(screen.queryByText(/precisa(m)? de atenção/)).not.toBeInTheDocument()
  })
})
