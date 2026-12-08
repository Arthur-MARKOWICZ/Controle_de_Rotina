import { render, screen, waitFor } from '@testing-library/react'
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
    buscarHistoricoMetrica: vi.fn().mockResolvedValue([]),
  }
})

const metrica: HabitoResponse = {
  id: 'h-m',
  titulo: 'Ler',
  descricao: null,
  tipo: 'METRICA',
  duracaoMinutos: null,
  unidade: 'páginas',
  metaDiaria: 20,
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
const aoAtualizar = vi.fn()

function renderDrawer(path: string) {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/habitos" element={<Outlet context={{ aoCriar, aoAtualizar }} />}>
            <Route path="nova" element={<HabitoDrawer />} />
            <Route path=":id" element={<HabitoDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

async function preencherBase(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText('Título'), 'Ler')
  await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
}

describe('HabitoDrawer — hábito por quantidade', () => {
  beforeEach(() => {
    aoCriar.mockReset()
    aoAtualizar.mockReset()
    vi.mocked(habitoApi.criarHabito).mockReset()
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.atualizarHabito).mockReset()
  })

  it('cria por quantidade sem duração e com tipo, unidade e meta', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(metrica)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherBase(user)
    await user.click(screen.getByRole('radio', { name: /por quantidade/i }))
    expect(screen.queryByLabelText(/duração/i)).not.toBeInTheDocument()
    await user.type(screen.getByLabelText('Unidade'), 'páginas')
    await user.type(screen.getByLabelText('Meta diária'), '20')
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalled())
    const body = vi.mocked(habitoApi.criarHabito).mock.calls[0][0]
    expect(body).toMatchObject({ tipo: 'METRICA', unidade: 'páginas', metaDiaria: 20 })
    expect(body).not.toHaveProperty('duracaoMinutos')
    expect(aoCriar).toHaveBeenCalledWith(metrica)
  })

  it('criar por tempo segue enviando duração e tipo TEMPO', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue({ ...metrica, tipo: 'TEMPO' })
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherBase(user)
    expect(screen.getByLabelText(/duração/i)).toBeInTheDocument()
    expect(screen.queryByLabelText('Unidade')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalled())
    const body = vi.mocked(habitoApi.criarHabito).mock.calls[0][0]
    expect(body).toMatchObject({ tipo: 'TEMPO', duracaoMinutos: 30 })
    expect(body).not.toHaveProperty('metaDiaria')
  })

  it.each([[''], ['0'], ['100001']])('meta %j não chama a API e mostra a mensagem', async (meta) => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherBase(user)
    await user.click(screen.getByRole('radio', { name: /por quantidade/i }))
    await user.type(screen.getByLabelText('Unidade'), 'páginas')
    if (meta) {
      await user.type(screen.getByLabelText('Meta diária'), meta)
    }
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText('Informe uma meta entre 1 e 100000.')).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('400 do servidor mostra a mensagem e mantém o formulário preenchido', async () => {
    vi.mocked(habitoApi.criarHabito).mockRejectedValue(new ApiError(400, 'Meta diária inválida'))
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherBase(user)
    await user.click(screen.getByRole('radio', { name: /por quantidade/i }))
    await user.type(screen.getByLabelText('Unidade'), 'páginas')
    await user.type(screen.getByLabelText('Meta diária'), '20')
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText('Meta diária inválida')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Ler')
    expect(screen.getByLabelText('Unidade')).toHaveValue('páginas')
    expect(screen.getByLabelText('Meta diária')).toHaveValue(20)
    expect(aoCriar).not.toHaveBeenCalled()
  })

  it('unidade em branco não chama a API', async () => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await preencherBase(user)
    await user.click(screen.getByRole('radio', { name: /por quantidade/i }))
    await user.type(screen.getByLabelText('Meta diária'), '20')
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText(/informe a unidade/i)).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('editar mostra o tipo fixo, unidade e meta editáveis, e salva sem duração', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(metrica)
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...metrica, metaDiaria: 30 })
    const user = userEvent.setup()
    renderDrawer('/habitos/h-m')

    expect(await screen.findByText(/por quantidade \(não pode ser alterado\)/i)).toBeInTheDocument()
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Unidade')).toHaveValue('páginas')
    const meta = screen.getByLabelText('Meta diária')
    await user.clear(meta)
    await user.type(meta, '30')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => expect(habitoApi.atualizarHabito).toHaveBeenCalled())
    const [, body] = vi.mocked(habitoApi.atualizarHabito).mock.calls[0]
    expect(body).toMatchObject({ unidade: 'páginas', metaDiaria: 30 })
    expect(body).not.toHaveProperty('duracaoMinutos')
    expect(body).not.toHaveProperty('tipo')
  })

  it('o detalhe de métrica usa o histórico de métrica; o de tempo não', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(metrica)
    renderDrawer('/habitos/h-m')

    expect(await screen.findByText('Nenhum registro ainda.')).toBeInTheDocument()
    expect(habitoApi.buscarHistoricoMetrica).toHaveBeenCalledWith('h-m')
  })

  it('o detalhe de hábito TEMPO não consulta o histórico de métrica', async () => {
    vi.mocked(habitoApi.buscarHistoricoMetrica).mockClear()
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue({
      ...metrica,
      tipo: 'TEMPO',
      duracaoMinutos: 30,
      unidade: null,
      metaDiaria: null,
    })
    renderDrawer('/habitos/h-m')

    await screen.findByText(/por tempo \(não pode ser alterado\)/i)
    expect(habitoApi.buscarHistoricoMetrica).not.toHaveBeenCalled()
  })
})
