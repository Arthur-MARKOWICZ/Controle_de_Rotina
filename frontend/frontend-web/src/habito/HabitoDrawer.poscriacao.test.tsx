import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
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
    buscarHistoricoHabito: vi.fn().mockResolvedValue([]),
  }
})

const habito: HabitoResponse = {
  id: 'h-9',
  titulo: 'Correr',
  descricao: null,
  duracaoMinutos: 30,
  diasSemana: ['SEGUNDA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 0,
  melhorStreak: 0,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

const aoCriar = vi.fn()

function Url() {
  const l = useLocation()
  return <div data-testid="url">{l.pathname + l.search}</div>
}

function ListaFake() {
  const navigate = useNavigate()
  return (
    <>
      <Url />
      <button onClick={() => navigate('/habitos/nova?tags=saude', { state: { daLista: true } })}>
        abrir-da-lista
      </button>
      <Outlet context={{ aoCriar, aoAtualizar: vi.fn() }} />
    </>
  )
}

function renderDrawer(path: string) {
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

async function preencherEEnviar(user: ReturnType<typeof userEvent.setup>, vezes = 1) {
  await user.type(screen.getByLabelText('Título'), 'Correr')
  await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
  const botao = screen.getByRole('button', { name: /criar hábito/i })
  for (let i = 0; i < vezes; i++) {
    await user.click(botao)
  }
}

const url = () => screen.getByTestId('url').textContent

describe('HabitoDrawer: pós-criação', () => {
  beforeEach(() => {
    aoCriar.mockReset()
    vi.mocked(habitoApi.criarHabito).mockReset()
    vi.mocked(habitoApi.buscarHabito).mockReset().mockResolvedValue(habito)
  })

  it('criar mostra o toast, chama aoCriar e fecha o drawer', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherEEnviar(user)

    expect(await screen.findByText('Hábito criado')).toBeInTheDocument()
    expect(aoCriar).toHaveBeenCalledWith(habito)
    await waitFor(() => expect(url()).toBe('/habitos'))
    expect(screen.queryByRole('button', { name: /criar hábito/i })).not.toBeInTheDocument()
    expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
  })

  it('aberto da lista: volta com ?tags= preservado', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos?tags=saude')

    await user.click(screen.getByText('abrir-da-lista'))
    await preencherEEnviar(user)

    await waitFor(() => expect(url()).toBe('/habitos?tags=saude'))
  })

  it('aberto direto na URL: fecha em /habitos?tags= preservado', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova?tags=saude')

    await preencherEEnviar(user)

    await waitFor(() => expect(url()).toBe('/habitos?tags=saude'))
  })

  it('"Abrir" leva a /habitos/<id>?tags= em modo edição', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova?tags=saude')

    await preencherEEnviar(user)
    await user.click(await screen.findByRole('button', { name: 'Abrir' }))

    await waitFor(() => expect(url()).toBe('/habitos/h-9?tags=saude'))
    expect(await screen.findByText('Editar hábito')).toBeInTheDocument()
  })

  it('duplo clique envia um único POST', async () => {
    vi.mocked(habitoApi.criarHabito).mockReturnValue(new Promise(() => {}))
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherEEnviar(user, 2)

    expect(habitoApi.criarHabito).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('button', { name: /salvando/i })).toBeDisabled()
  })

  it('409 mantém o drawer, os valores e a mensagem; sem toast nem aoCriar', async () => {
    vi.mocked(habitoApi.criarHabito).mockRejectedValue(
      new ApiError(409, 'Já existe um hábito com esse título.'),
    )
    const user = userEvent.setup()
    renderDrawer('/habitos/nova?tags=saude')

    await preencherEEnviar(user)

    expect(await screen.findByText('Já existe um hábito com esse título.')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Correr')
    expect(screen.getByText('Novo hábito')).toBeInTheDocument()
    expect(screen.queryByText('Hábito criado')).not.toBeInTheDocument()
    expect(aoCriar).not.toHaveBeenCalled()
    expect(url()).toBe('/habitos/nova?tags=saude')
  })

  it('500 mantém o drawer e não mostra o toast', async () => {
    vi.mocked(habitoApi.criarHabito).mockRejectedValue(new ApiError(500, 'Erro interno.'))
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherEEnviar(user)

    expect(await screen.findByText('Erro interno.')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Correr')
    expect(screen.queryByText('Hábito criado')).not.toBeInTheDocument()
    expect(aoCriar).not.toHaveBeenCalled()
  })

  it('falha de rede mantém o drawer com mensagem genérica e sem toast', async () => {
    vi.mocked(habitoApi.criarHabito).mockRejectedValue(new TypeError('Failed to fetch'))
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherEEnviar(user)

    expect(await screen.findByText(/não foi possível salvar o hábito/i)).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Correr')
    expect(screen.queryByText('Hábito criado')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /criar hábito/i })).toBeEnabled()
  })
})
