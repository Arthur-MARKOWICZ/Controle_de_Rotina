import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as integracaoApi from '../../integracao/integracaoGithubApi'
import * as objetivoApi from '../../objetivo/api/objetivoApi'
import type { ObjetivoResponse } from '../../objetivo/api/objetivoApi'
import * as tarefaApi from '../../tarefa/api/tarefaApi'
import * as projetoApi from '../api/projetoApi'
import { ProjetoFormPage } from './ProjetoFormPage'
import { tarefa as tarefaFake } from '../../test/revisaoFixtures'

vi.mock('../../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn(),
}))

vi.mock('../../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

vi.mock('../api/projetoApi', () => ({
  criarProjeto: vi.fn(),
  buscarProjeto: vi.fn(),
  atualizarProjeto: vi.fn(),
  arquivarProjeto: vi.fn(),
  reativarProjeto: vi.fn(),
  listarProjetos: vi.fn(),
  criarEsperaProjeto: vi.fn(),
  excluirEsperaProjeto: vi.fn(),
  listarEsperasProjeto: vi.fn(),
}))

vi.mock('../../integracao/integracaoGithubApi', () => ({
  buscarStatusGithub: vi.fn(),
  listarRepositoriosGithub: vi.fn(),
}))

vi.mock('../../tarefa/api/tarefaApi', () => ({
  listarTarefas: vi.fn(),
}))

const objetivoAtivo: ObjetivoResponse = {
  id: 'o1',
  titulo: 'Passar na certificação',
  descricao: null,
  prazo: null,
  status: 'ATIVO',
  concluidoEm: null,
  arquivadoEm: null,
  createdAt: '2026-11-01T12:00:00Z',
  updatedAt: '2026-11-01T12:00:00Z',
  progresso: null,
}

function paginaObjetivos(content: ObjetivoResponse[]) {
  return {
    content,
    page: { size: 100, number: 0, totalElements: content.length, totalPages: 1 },
  }
}

const projetoExistente = {
  id: 'p-tcc',
  nome: 'TCC',
  descricao: 'Trabalho de conclusão',
  status: 'ATIVO' as const,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
}

function renderEditar(path = '/projetos/p-tcc') {
  const router = createMemoryRouter(
    [
      { path: '/projetos/:id', element: <ProjetoFormPage /> },
      { path: '/projetos', element: <p>Lista de projetos</p> },
      { path: '/tarefas', element: <p>Lista de tarefas</p> },
      { path: '/capacidade', element: <p>Capacidade</p> },
    ],
    { initialEntries: [path] },
  )
  render(
    <ToastProvider>
      <RouterProvider router={router} />
    </ToastProvider>,
  )
  return router
}

describe('ProjetoFormPage (F1)', () => {
  beforeEach(() => {
    vi.mocked(projetoApi.criarProjeto).mockReset()
    vi.mocked(projetoApi.buscarProjeto).mockReset()
    vi.mocked(projetoApi.atualizarProjeto).mockReset()
    vi.mocked(projetoApi.arquivarProjeto).mockReset()
    vi.mocked(projetoApi.reativarProjeto).mockReset()
    vi.mocked(projetoApi.criarEsperaProjeto).mockReset()
    vi.mocked(projetoApi.excluirEsperaProjeto).mockReset()
    vi.mocked(objetivoApi.listarObjetivos).mockReset()
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue({
      disponivel: false,
      conectado: false,
      conta: null,
      conectadoEm: null,
    })
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(paginaObjetivos([objetivoAtivo]))
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({
      content: [],
      page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
    })
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue({
      content: [],
      page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
    })
  })

  it('T1: edit não usa layout auth-page', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projetoExistente)

    renderEditar()
    expect(await screen.findByDisplayValue('TCC')).toBeInTheDocument()
    expect(document.querySelector('main.auth-page')).not.toBeInTheDocument()
    expect(document.querySelector('main.projetos-page')).toBeInTheDocument()
  })

  it('T1b: loading do edit usa Skeleton (aria-busy), não só texto', async () => {
    let resolveBusca!: (value: typeof projetoExistente) => void
    vi.mocked(projetoApi.buscarProjeto).mockReturnValue(
      new Promise((resolve) => {
        resolveBusca = resolve
      }),
    )

    renderEditar()

    const status = screen.getByRole('status')
    expect(status).toHaveAttribute('aria-busy', 'true')
    expect(screen.queryByText(/carregando projeto/i)).not.toBeInTheDocument()
    expect(document.querySelector('main.auth-page')).not.toBeInTheDocument()
    expect(document.querySelector('main.projetos-page')).toBeInTheDocument()

    resolveBusca(projetoExistente)
    expect(await screen.findByDisplayValue('TCC')).toBeInTheDocument()
  })

  it('salvar o formulário principal não envia githubRepoId nem mexe no repo ligado', async () => {
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue({
      disponivel: true,
      conectado: true,
      conta: 'fulano',
      conectadoEm: null,
    })
    const ligado = { ...projetoExistente, githubRepoId: 10, githubRepo: 'dono/app' }
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(ligado)
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue(ligado)
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockResolvedValue([{ id: 10, nome: 'dono/app', privado: true }])

    const user = userEvent.setup()
    renderEditar()

    expect(await screen.findByRole('link', { name: 'dono/app' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledTimes(1))
    expect(vi.mocked(projetoApi.atualizarProjeto).mock.calls[0][1]).not.toHaveProperty('githubRepoId')
    expect(screen.getByRole('link', { name: 'dono/app' })).toBeInTheDocument()
  })

  it('T2b: toast ao salvar e permanece no form (não volta à lista)', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projetoExistente)
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({
      ...projetoExistente,
      nome: 'TCC atualizado',
    })

    const user = userEvent.setup()
    renderEditar()

    const nome = await screen.findByLabelText(/^nome$/i)
    await user.clear(nome)
    await user.type(nome, 'TCC atualizado')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => {
      expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith('p-tcc', {
        nome: 'TCC atualizado',
        descricao: 'Trabalho de conclusão',
        tagIds: [],
        objetivoIds: [],
      })
    })

    expect(await screen.findByRole('status')).toHaveTextContent(/projeto atualizado|salvo/i)
    expect(screen.queryByText(/lista de projetos/i)).not.toBeInTheDocument()
    expect(screen.getByLabelText(/^nome$/i)).toBeInTheDocument()
  })
})

describe('ProjetoFormPage — objetivos', () => {
  beforeEach(() => {
    vi.mocked(projetoApi.buscarProjeto).mockReset()
    vi.mocked(projetoApi.atualizarProjeto).mockReset()
    vi.mocked(objetivoApi.listarObjetivos).mockReset()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(paginaObjetivos([objetivoAtivo]))
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({
      content: [],
      page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
    })
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue({
      content: [],
      page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
    })
  })

  it('vincula um objetivo ativo e envia objetivoIds no salvar', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projetoExistente)
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({
      ...projetoExistente,
      objetivos: [{ id: 'o1', titulo: 'Passar na certificação', status: 'ATIVO' }],
    })
    const user = userEvent.setup()
    renderEditar()

    await screen.findByDisplayValue('TCC')
    await user.click(screen.getByRole('button', { name: /escolher objetivos/i }))
    await user.click(await screen.findByRole('button', { name: 'Passar na certificação' }))
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => {
      expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith(
        'p-tcc',
        expect.objectContaining({ objetivoIds: ['o1'] }),
      )
    })
    expect(
      await screen.findByRole('button', { name: 'Remover objetivo Passar na certificação' }),
    ).toBeInTheDocument()
  })

  it('remover o chip e salvar desvincula com lista vazia', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue({
      ...projetoExistente,
      objetivos: [{ id: 'o1', titulo: 'Passar na certificação', status: 'ATIVO' }],
    })
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue(projetoExistente)
    const user = userEvent.setup()
    renderEditar()

    await user.click(
      await screen.findByRole('button', { name: 'Remover objetivo Passar na certificação' }),
    )
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => {
      expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith(
        'p-tcc',
        expect.objectContaining({ objetivoIds: [] }),
      )
    })
    await waitFor(() => {
      expect(
        screen.queryByRole('button', { name: 'Remover objetivo Passar na certificação' }),
      ).not.toBeInTheDocument()
    })
  })

  it('projeto ligado a objetivo arquivado mostra o chip com o status e o mantém ao salvar', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue({
      ...projetoExistente,
      objetivos: [{ id: 'o9', titulo: 'Perder 5 kg', status: 'ARQUIVADO' }],
    })
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue(projetoExistente)
    const user = userEvent.setup()
    renderEditar()

    const chip = await screen.findByRole('button', { name: 'Remover objetivo Perder 5 kg' })
    expect(chip).toHaveTextContent('Arquivado')
    await user.type(screen.getByLabelText(/^nome$/i), '!')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => {
      expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith(
        'p-tcc',
        expect.objectContaining({ objetivoIds: ['o9'] }),
      )
    })
  })

  it('409 por objetivo não ativo mostra a mensagem e mantém o formulário', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projetoExistente)
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(
      new ApiError(409, 'Só é possível vincular a um objetivo ativo.'),
    )
    const user = userEvent.setup()
    renderEditar()

    await screen.findByDisplayValue('TCC')
    await user.click(screen.getByRole('button', { name: /escolher objetivos/i }))
    await user.click(await screen.findByRole('button', { name: 'Passar na certificação' }))
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(await screen.findByText('Só é possível vincular a um objetivo ativo.')).toBeInTheDocument()
    expect(screen.getByLabelText(/^nome$/i)).toHaveValue('TCC')
  })
})

describe('ProjetoFormPage (F4 hub)', () => {
  beforeEach(() => {
    vi.mocked(projetoApi.criarProjeto).mockReset()
    vi.mocked(projetoApi.buscarProjeto).mockReset()
    vi.mocked(projetoApi.atualizarProjeto).mockReset()
    vi.mocked(projetoApi.arquivarProjeto).mockReset()
    vi.mocked(projetoApi.reativarProjeto).mockReset()
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue({
      content: [],
      page: { size: 1, number: 0, totalElements: 5, totalPages: 5 },
    })
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({
      content: [],
      page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
    })
  })

  async function abrirMenuProjeto(user: ReturnType<typeof userEvent.setup>) {
    await user.click(await screen.findByRole('button', { name: 'Mais ações do projeto' }))
  }

  it('T7: hub mostra Ver tarefas, Reservar tempo e Arquivar', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projetoExistente)

    renderEditar()

    expect(await screen.findByRole('heading', { name: 'TCC' })).toBeInTheDocument()
    expect(document.querySelector('.status-ativo')).toHaveTextContent('Ativo')
    expect(screen.getByLabelText(/^descrição/i)).toHaveValue('Trabalho de conclusão')
    expect(screen.queryByText(/atalhos para tarefas e capacidade/i)).not.toBeInTheDocument()
    expect(await screen.findByText('5 tarefas abertas')).toBeInTheDocument()

    expect(screen.getByRole('link', { name: /ver tarefas/i })).toHaveAttribute(
      'href',
      '/tarefas?projetoId=p-tcc',
    )
    expect(screen.getByRole('link', { name: /reservar tempo/i })).toHaveAttribute(
      'href',
      '/capacidade',
    )
    expect(screen.queryByRole('button', { name: /^arquivar$/i })).not.toBeInTheDocument()
    await abrirMenuProjeto(userEvent.setup())
    expect(screen.getByRole('menuitem', { name: /^arquivar$/i })).toBeInTheDocument()
    expect(screen.getByLabelText(/^nome$/i)).toBeInTheDocument()
  })

  it('T7b: Arquivar pede confirm, chama API e passa a Reativar', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projetoExistente)
    vi.mocked(projetoApi.arquivarProjeto).mockResolvedValue({
      ...projetoExistente,
      status: 'ARQUIVADO',
    })

    const user = userEvent.setup()
    renderEditar()
    await screen.findByRole('heading', { name: 'TCC' })

    await abrirMenuProjeto(user)
    await user.click(screen.getByRole('menuitem', { name: /^arquivar$/i }))
    expect(projetoApi.arquivarProjeto).not.toHaveBeenCalled()

    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByRole('heading', { name: /arquivar projeto/i })).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: /^arquivar$/i }))

    await waitFor(() => {
      expect(projetoApi.arquivarProjeto).toHaveBeenCalledWith('p-tcc')
    })
    await abrirMenuProjeto(user)
    expect(await screen.findByRole('menuitem', { name: /^reativar$/i })).toBeInTheDocument()
    expect(document.querySelector('.status-arquivado')).toHaveTextContent('Arquivado')
    expect(await screen.findByRole('status')).toHaveTextContent(/projeto arquivado/i)
  })

  it('T7c: hub arquivado oferece Reativar', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue({
      ...projetoExistente,
      status: 'ARQUIVADO',
    })
    vi.mocked(projetoApi.reativarProjeto).mockResolvedValue(projetoExistente)

    const user = userEvent.setup()
    renderEditar()

    await screen.findByRole('heading', { name: 'TCC' })
    await abrirMenuProjeto(user)
    expect(screen.getByRole('menuitem', { name: /^reativar$/i })).toBeInTheDocument()
    expect(screen.queryByRole('menuitem', { name: /^arquivar$/i })).not.toBeInTheDocument()

    await user.click(screen.getByRole('menuitem', { name: /^reativar$/i }))

    await waitFor(() => {
      expect(projetoApi.reativarProjeto).toHaveBeenCalledWith('p-tcc')
    })
    await abrirMenuProjeto(user)
    expect(await screen.findByRole('menuitem', { name: /^arquivar$/i })).toBeInTheDocument()
  })

  describe('espera no hub', () => {
    function secaoEspera() {
      return screen.getByRole('region', { name: /^espera$/i })
    }

    it('projeto ativo espera uma tarefa e o hub indica o bloqueio', async () => {
      const criada = {
        id: 'e-1',
        alvoTipo: 'TAREFA' as const,
        alvoId: 't-1',
        alvoTitulo: 'Revisar API',
        resolvida: false,
      }
      vi.mocked(projetoApi.buscarProjeto)
        .mockResolvedValueOnce(projetoExistente)
        .mockResolvedValue({ ...projetoExistente, esperas: [criada], bloqueada: true })
      vi.mocked(projetoApi.criarEsperaProjeto).mockResolvedValue(criada)
      vi.mocked(tarefaApi.listarTarefas).mockResolvedValue({
        content: [
          tarefaFake({
            id: 't-1',
            titulo: 'Revisar API',
            descricao: '',
            prioridade: 'MEDIA',
            prazo: null,
            status: 'PENDENTE',
            duracaoMinutos: 30,
            createdAt: '2026-01-01T10:00:00Z',
            updatedAt: '2026-01-01T10:00:00Z',
            deletedAt: null,
            deletada: false,
          }),
        ],
        page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
      })

      const user = userEvent.setup()
      renderEditar()
      await screen.findByRole('heading', { name: 'TCC' })

      await user.click(within(secaoEspera()).getByRole('button', { name: /adicionar espera/i }))
      await waitFor(() => {
        expect(within(secaoEspera()).getByRole('combobox')).toBeEnabled()
      })
      await user.selectOptions(within(secaoEspera()).getByRole('combobox'), 'TAREFA:t-1')
      await user.click(within(secaoEspera()).getByRole('button', { name: /confirmar espera/i }))

      await waitFor(() => {
        expect(projetoApi.criarEsperaProjeto).toHaveBeenCalledWith('p-tcc', {
          alvoTipo: 'TAREFA',
          alvoId: 't-1',
        })
      })
      expect(await within(secaoEspera()).findByText('Revisar API')).toBeInTheDocument()
      expect(within(secaoEspera()).getByText(/bloqueada por/i)).toBeInTheDocument()
    })

    it('hub de projeto arquivado só lê as esperas', async () => {
      vi.mocked(projetoApi.buscarProjeto).mockResolvedValue({
        ...projetoExistente,
        status: 'ARQUIVADO',
        esperas: [
          {
            id: 'e-1',
            alvoTipo: 'TAREFA',
            alvoId: 't-1',
            alvoTitulo: 'Revisar API',
            resolvida: false,
          },
        ],
        bloqueada: true,
      })

      renderEditar()
      await screen.findByRole('heading', { name: 'TCC' })

      expect(within(secaoEspera()).getByText('Revisar API')).toBeInTheDocument()
      expect(
        within(secaoEspera()).queryByRole('button', { name: /adicionar espera/i }),
      ).not.toBeInTheDocument()
      expect(
        within(secaoEspera()).queryByRole('button', { name: /^remover$/i }),
      ).not.toBeInTheDocument()
    })
  })
})
