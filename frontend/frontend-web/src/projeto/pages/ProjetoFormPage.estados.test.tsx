import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as integracaoApi from '../../integracao/integracaoGithubApi'
import * as objetivoApi from '../../objetivo/api/objetivoApi'
import * as tarefaApi from '../../tarefa/api/tarefaApi'
import * as projetoApi from '../api/projetoApi'
import { ProjetoFormPage } from './ProjetoFormPage'

vi.mock('../../objetivo/api/objetivoApi', () => ({ listarObjetivos: vi.fn() }))
vi.mock('../../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))
vi.mock('../api/projetoApi', () => ({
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
  pedirUrlGerenciarGithub: vi.fn(),
}))
vi.mock('../../tarefa/api/tarefaApi', () => ({ listarTarefas: vi.fn() }))

const projeto = {
  id: 'p-tcc',
  nome: 'TCC',
  descricao: 'Trabalho de conclusão',
  status: 'ATIVO' as const,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
}

function pagina(total: number) {
  return { content: [], page: { size: 1, number: 0, totalElements: total, totalPages: total } }
}

function renderEditar() {
  const router = createMemoryRouter(
    [
      { path: '/projetos/:id', element: <ProjetoFormPage /> },
      { path: '/projetos', element: <p>Lista de projetos</p> },
      { path: '/tarefas', element: <p>Lista de tarefas</p> },
      { path: '/capacidade', element: <p>Capacidade</p> },
    ],
    { initialEntries: ['/projetos/p-tcc'] },
  )
  render(
    <ToastProvider>
      <RouterProvider router={router} />
    </ToastProvider>,
  )
  return router
}

describe('ProjetoFormPage: estados, ordem e alterações não salvas (#200)', () => {
  beforeEach(() => {
    vi.mocked(projetoApi.buscarProjeto).mockReset()
    vi.mocked(projetoApi.atualizarProjeto).mockReset()
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({ content: [], page: { size: 20, number: 0, totalElements: 0, totalPages: 0 } })
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue({ content: [], page: { size: 100, number: 0, totalElements: 0, totalPages: 0 } })
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue(pagina(1))
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue({
      disponivel: true,
      conectado: true,
      conta: 'fulano',
      conectadoEm: null,
    })
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockResolvedValue([])
  })

  it('erro de carga mostra só o alerta e Tentar de novo, sem formulário nem Salvar', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockRejectedValue(new ApiError(500, 'Erro interno'))

    renderEditar()

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar o projeto.')
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
    expect(screen.queryByLabelText(/^nome$/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^salvar$/i })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /voltar aos projetos/i })).toHaveAttribute('href', '/projetos')
  })

  it('Tentar de novo recarrega e mostra o projeto', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockRejectedValueOnce(new ApiError(500, 'x')).mockResolvedValueOnce(projeto)
    const user = userEvent.setup()
    renderEditar()

    await user.click(await screen.findByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByDisplayValue('TCC')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('404 mostra "Projeto não encontrado" com link para a lista e sem formulário', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockRejectedValue(new ApiError(404, 'Projeto não encontrado'))

    renderEditar()

    expect(await screen.findByRole('heading', { name: 'Projeto não encontrado' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /ir para a lista de projetos/i })).toHaveAttribute('href', '/projetos')
    expect(screen.queryByLabelText(/^nome$/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).not.toBeInTheDocument()
  })

  it('ordem das seções: dados, repositório do GitHub, depois esperas', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)

    renderEditar()

    const dados = await screen.findByRole('heading', { name: 'Dados do projeto' })
    const github = await screen.findByRole('heading', { name: /repositório do github/i })
    const espera = screen.getByRole('region', { name: /^espera$/i })
    expect(dados.compareDocumentPosition(github) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(github.compareDocumentPosition(espera) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('uma tarefa aberta usa o singular', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)
    renderEditar()

    expect(await screen.findByText('1 tarefa aberta')).toBeInTheDocument()
  })

  it('falha ao contar tarefas abertas mantém título, badge e ações sem a métrica', async () => {
    vi.mocked(tarefaApi.listarTarefas).mockRejectedValue(new ApiError(500, 'x'))
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)

    renderEditar()

    expect(await screen.findByRole('heading', { name: 'TCC' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /ver tarefas/i })).toBeInTheDocument()
    expect(screen.queryByText(/tarefas? abertas?/i)).not.toBeInTheDocument()
  })

  it('sem alterações, Voltar aos projetos sai direto', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)
    const user = userEvent.setup()
    const router = renderEditar()
    await screen.findByDisplayValue('TCC')

    await user.click(screen.getByRole('link', { name: /voltar aos projetos/i }))

    expect(router.state.location.pathname).toBe('/projetos')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('com nome editado mostra o aviso e pede confirmação ao sair; cancelar mantém as edições', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)
    const user = userEvent.setup()
    const router = renderEditar()
    const nome = await screen.findByDisplayValue('TCC')
    await user.type(nome, ' 2')
    expect(screen.getByText('Alterações não salvas')).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: /voltar aos projetos/i }))
    const dialogo = await screen.findByRole('dialog')
    await user.click(within(dialogo).getByRole('button', { name: 'Continuar editando' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(router.state.location.pathname).toBe('/projetos/p-tcc')
    expect(screen.getByDisplayValue('TCC 2')).toBeInTheDocument()
  })

  it('confirmar a saída descarta as edições e vai para a lista', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)
    const user = userEvent.setup()
    const router = renderEditar()
    await user.type(await screen.findByDisplayValue('TCC'), 'x')

    await user.click(screen.getByRole('link', { name: /voltar aos projetos/i }))
    await user.click(await screen.findByRole('button', { name: 'Sair sem salvar' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/projetos'))
    expect(projetoApi.atualizarProjeto).not.toHaveBeenCalled()
  })

  it('salvar limpa o aviso e sair não pede confirmação', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({ ...projeto, nome: 'TCC 2' })
    const user = userEvent.setup()
    const router = renderEditar()
    await user.type(await screen.findByDisplayValue('TCC'), ' 2')

    await user.click(screen.getByRole('button', { name: /^salvar$/i }))
    await waitFor(() => expect(screen.queryByText('Alterações não salvas')).not.toBeInTheDocument())
    await user.click(screen.getByRole('link', { name: /voltar aos projetos/i }))

    expect(router.state.location.pathname).toBe('/projetos')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('erro ao salvar mantém o aviso de alterações não salvas', async () => {
    vi.mocked(projetoApi.buscarProjeto).mockResolvedValue(projeto)
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(400, 'Nome inválido'))
    const user = userEvent.setup()
    renderEditar()
    await user.type(await screen.findByDisplayValue('TCC'), '!')

    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Nome inválido')
    expect(screen.getByText('Alterações não salvas')).toBeInTheDocument()
  })
})
