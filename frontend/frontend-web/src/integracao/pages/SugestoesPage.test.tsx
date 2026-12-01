import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as projetoApi from '../../projeto/api/projetoApi'
import * as integracaoApi from '../integracaoGithubApi'
import { SugestoesPendentesProvider } from '../SugestoesPendentesContext'
import { SugestoesPage } from './SugestoesPage'

vi.mock('../../projeto/api/projetoApi', () => ({
  listarProjetos: vi.fn(),
}))

vi.mock('../integracaoGithubApi', () => ({
  listarSugestoesGithub: vi.fn(),
  aceitarSugestaoGithub: vi.fn(),
  descartarSugestaoGithub: vi.fn(),
}))

const sugestaoP1 = {
  id: 's-1',
  projetoId: 'p-1',
  projetoNome: 'TCC',
  titulo: 'Corrigir bug do login',
  corpo: '',
  githubIssueId: 99,
  githubIssueNumero: 12,
  githubRepo: 'dono/app',
  url: 'https://github.com/dono/app/issues/12',
  status: 'PENDENTE' as const,
  createdAt: '2026-03-01T00:00:00Z',
  updatedAt: '2026-03-01T00:00:00Z',
}

const sugestaoP2 = {
  ...sugestaoP1,
  id: 's-2',
  projetoId: 'p-2',
  projetoNome: 'Side',
  titulo: 'Documentar API',
  githubIssueNumero: 3,
  githubRepo: 'dono/side',
  url: 'https://github.com/dono/side/issues/3',
}

const sugestaoUrlRuim = {
  ...sugestaoP1,
  id: 's-3',
  titulo: 'Issue suspeita',
  url: 'https://evil.example/dono/app/issues/99',
  githubIssueNumero: 99,
}

function renderPage(path = '/sugestoes') {
  return render(
    <ToastProvider>
      <SugestoesPendentesProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/sugestoes" element={<SugestoesPage />} />
            <Route path="/tarefas/:id" element={<p>tarefa criada</p>} />
          </Routes>
        </MemoryRouter>
      </SugestoesPendentesProvider>
    </ToastProvider>,
  )
}

describe('SugestoesPage', () => {
  beforeEach(() => {
    vi.mocked(integracaoApi.listarSugestoesGithub).mockReset()
    vi.mocked(integracaoApi.aceitarSugestaoGithub).mockReset()
    vi.mocked(integracaoApi.descartarSugestaoGithub).mockReset()
    vi.mocked(projetoApi.listarProjetos).mockReset()
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({
      content: [
        {
          id: 'p-1',
          nome: 'TCC',
          descricao: null,
          status: 'ATIVO',
          ordem: 0,
          tags: [],
          objetivos: [],
          githubRepoId: null,
          githubRepo: null,
          bloqueada: false,
          esperas: [],
          tagMatchScore: null,
          createdAt: '2026-01-01T00:00:00Z',
          updatedAt: '2026-01-01T00:00:00Z',
        },
        {
          id: 'p-2',
          nome: 'Side',
          descricao: null,
          status: 'ATIVO',
          ordem: 1,
          tags: [],
          objetivos: [],
          githubRepoId: null,
          githubRepo: null,
          bloqueada: false,
          esperas: [],
          tagMatchScore: null,
          createdAt: '2026-01-01T00:00:00Z',
          updatedAt: '2026-01-01T00:00:00Z',
        },
      ],
      page: { size: 100, number: 0, totalElements: 2, totalPages: 1 },
    })
    vi.mocked(integracaoApi.listarSugestoesGithub).mockResolvedValue([sugestaoP1, sugestaoP2])
  })

  it('lista sugestões com projetoNome e aceita com defaults', async () => {
    const user = userEvent.setup()
    vi.mocked(integracaoApi.aceitarSugestaoGithub).mockResolvedValue({
      id: 't-1',
      titulo: sugestaoP1.titulo,
    } as Awaited<ReturnType<typeof integracaoApi.aceitarSugestaoGithub>>)

    renderPage()
    expect(await screen.findByText('Corrigir bug do login')).toBeInTheDocument()
    const cards = screen.getAllByRole('listitem')
    expect(within(cards[0]!).getByText('TCC')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /abrir issue dono\/app#12/i })).toHaveAttribute(
      'href',
      'https://github.com/dono/app/issues/12',
    )

    await user.click(within(cards[0]!).getByRole('button', { name: /^aceitar$/i }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByLabelText(/duração/i)).toHaveValue(30)
    expect(within(dialog).getByLabelText(/prioridade/i)).toHaveValue('MEDIA')
    await user.click(within(dialog).getByRole('button', { name: /^aceitar$/i }))

    await waitFor(() => {
      expect(integracaoApi.aceitarSugestaoGithub).toHaveBeenCalledWith('s-1', {
        duracaoMinutos: 30,
        prioridade: 'MEDIA',
      })
    })
    expect(screen.queryByText('Corrigir bug do login')).not.toBeInTheDocument()
    expect(screen.queryByText('tarefa criada')).not.toBeInTheDocument()
    expect(await screen.findByText(/sugestão aceita/i)).toBeInTheDocument()
  })

  it('empty state quando não há pendentes', async () => {
    vi.mocked(integracaoApi.listarSugestoesGithub).mockResolvedValue([])
    renderPage()
    const empty = await screen.findByText(/nenhuma sugestão pendente/i)
    expect(empty).toBeInTheDocument()
    expect(empty.closest('.sugestoes-empty')).toHaveTextContent(
      /issues novas do GitHub ligadas aos seus projetos aparecem aqui/i,
    )
  })

  it('filtro ?projetoId= restringe a listagem', async () => {
    vi.mocked(integracaoApi.listarSugestoesGithub).mockImplementation(async (projetoId) => {
      if (projetoId === 'p-1') {
        return [sugestaoP1]
      }
      return [sugestaoP1, sugestaoP2]
    })

    renderPage('/sugestoes?projetoId=p-1')
    expect(await screen.findByText('Corrigir bug do login')).toBeInTheDocument()
    expect(screen.queryByText('Documentar API')).not.toBeInTheDocument()
    expect(integracaoApi.listarSugestoesGithub).toHaveBeenCalledWith('p-1')
  })

  it('URL não-GitHub não oferece link externo', async () => {
    vi.mocked(integracaoApi.listarSugestoesGithub).mockResolvedValue([sugestaoUrlRuim])
    renderPage()
    expect(await screen.findByText('Issue suspeita')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /abrir issue/i })).not.toBeInTheDocument()
    expect(screen.getByText('dono/app#99')).toBeInTheDocument()
  })

  it('cancelar descarte mantém o item', async () => {
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByText('Corrigir bug do login')).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: /descartar/i })[0]!)
    const confirm = await screen.findByRole('dialog')
    await user.click(within(confirm).getByRole('button', { name: /cancelar/i }))

    expect(integracaoApi.descartarSugestaoGithub).not.toHaveBeenCalled()
    expect(screen.getByText('Corrigir bug do login')).toBeInTheDocument()
  })

  it('409 ao aceitar informa e atualiza a lista', async () => {
    const user = userEvent.setup()
    vi.mocked(integracaoApi.aceitarSugestaoGithub).mockRejectedValue(
      new ApiError(409, 'Esta sugestão já foi aceita ou descartada.', 'Sugestão já processada'),
    )
    vi.mocked(integracaoApi.listarSugestoesGithub)
      .mockResolvedValueOnce([sugestaoP1, sugestaoP2])
      .mockResolvedValueOnce([sugestaoP2])

    renderPage()
    expect(await screen.findByText('Corrigir bug do login')).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: /^aceitar$/i })[0]!)
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: /^aceitar$/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/já foi aceita|já processada/i)
    await waitFor(() => {
      expect(screen.queryByText('Corrigir bug do login')).not.toBeInTheDocument()
    })
    expect(screen.getByText('Documentar API')).toBeInTheDocument()
  })

  it('404 ao descartar informa e atualiza a lista', async () => {
    const user = userEvent.setup()
    vi.mocked(integracaoApi.descartarSugestaoGithub).mockRejectedValue(
      new ApiError(404, 'Sugestão não encontrada.', 'Sugestão não encontrada'),
    )
    vi.mocked(integracaoApi.listarSugestoesGithub)
      .mockResolvedValueOnce([sugestaoP1, sugestaoP2])
      .mockResolvedValueOnce([sugestaoP2])

    renderPage()
    expect(await screen.findByText('Corrigir bug do login')).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: /descartar/i })[0]!)
    const confirm = await screen.findByRole('dialog')
    await user.click(within(confirm).getByRole('button', { name: /^descartar$/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/não encontrada/i)
    await waitFor(() => {
      expect(screen.queryByText('Corrigir bug do login')).not.toBeInTheDocument()
    })
  })

  it('falha de carga exibe erro sem mutar estado', async () => {
    vi.mocked(integracaoApi.listarSugestoesGithub).mockRejectedValue(
      new ApiError(500, 'Falha ao carregar.', 'Erro interno'),
    )
    renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent(/falha ao carregar/i)
    expect(screen.queryByRole('button', { name: /^aceitar$/i })).not.toBeInTheDocument()
    expect(integracaoApi.aceitarSugestaoGithub).not.toHaveBeenCalled()
    expect(integracaoApi.descartarSugestaoGithub).not.toHaveBeenCalled()
  })

  it('descarte confirmado remove o item', async () => {
    const user = userEvent.setup()
    vi.mocked(integracaoApi.descartarSugestaoGithub).mockResolvedValue()

    renderPage()
    expect(await screen.findByText('Corrigir bug do login')).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: /descartar/i })[0]!)
    const confirm = await screen.findByRole('dialog')
    await user.click(within(confirm).getByRole('button', { name: /^descartar$/i }))

    await waitFor(() => {
      expect(integracaoApi.descartarSugestaoGithub).toHaveBeenCalledWith('s-1')
    })
    expect(screen.queryByText('Corrigir bug do login')).not.toBeInTheDocument()
    expect(await screen.findByText(/sugestão descartada/i)).toBeInTheDocument()
  })
})
