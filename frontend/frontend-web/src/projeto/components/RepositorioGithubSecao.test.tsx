import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as integracaoApi from '../../integracao/integracaoGithubApi'
import * as navegacao from '../../integracao/navegacaoExterna'
import * as projetoApi from '../api/projetoApi'
import type { ProjetoResponse } from '../api/projetoApi'
import { hrefRepoGithub, RepositorioGithubSecao } from './RepositorioGithubSecao'

vi.mock('../../integracao/integracaoGithubApi', () => ({
  buscarStatusGithub: vi.fn(),
  listarRepositoriosGithub: vi.fn(),
  pedirUrlGerenciarGithub: vi.fn(),
}))

vi.mock('../../integracao/navegacaoExterna', () => ({
  abrirEmNovaAba: vi.fn(),
}))

vi.mock('../api/projetoApi', () => ({
  atualizarProjeto: vi.fn(),
  listarProjetos: vi.fn(),
}))

const CONECTADO = { disponivel: true, conectado: true, conta: 'fulano', conectadoEm: '2026-11-26T03:00:00Z' }
const REPOS = [
  { id: 10, nome: 'dono/app', privado: true },
  { id: 11, nome: 'dono/site', privado: false },
]

const projetoBase: ProjetoResponse = {
  id: 'p-1',
  nome: 'Site',
  descricao: null,
  status: 'ATIVO',
  createdAt: '2026-11-01T12:00:00Z',
  updatedAt: '2026-11-01T12:00:00Z',
  githubRepoId: null,
  githubRepo: null,
}

function renderSecao(projeto: ProjetoResponse = projetoBase, onAtualizado = vi.fn()) {
  render(
    <ToastProvider>
      <MemoryRouter>
        <RepositorioGithubSecao projeto={projeto} onAtualizado={onAtualizado} />
      </MemoryRouter>
    </ToastProvider>,
  )
  return onAtualizado
}

async function abrirSeletorEEscolher(user: ReturnType<typeof userEvent.setup>, nome: string) {
  await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))
  await escolherNoCombobox(user, nome)
}

async function escolherNoCombobox(user: ReturnType<typeof userEvent.setup>, nome: string) {
  const combobox = await screen.findByRole('combobox', { name: 'Repositório' })
  await user.click(combobox)
  await user.click(await screen.findByRole('option', { name: nome }))
}

async function abrirMenu(user: ReturnType<typeof userEvent.setup>) {
  await user.click(await screen.findByRole('button', { name: 'Ações do repositório' }))
}

describe('RepositorioGithubSecao', () => {
  beforeEach(() => {
    vi.mocked(integracaoApi.buscarStatusGithub).mockReset()
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockReset()
    vi.mocked(projetoApi.atualizarProjeto).mockReset()
    vi.mocked(projetoApi.listarProjetos).mockReset()
    vi.mocked(integracaoApi.pedirUrlGerenciarGithub).mockReset()
    vi.mocked(navegacao.abrirEmNovaAba).mockReset()
    vi.mocked(navegacao.abrirEmNovaAba).mockImplementation(async (obterUrl) => {
      await obterUrl()
    })
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({
      content: [{ ...projetoBase, id: 'p-outro', nome: 'Outro', githubRepoId: 11, githubRepo: 'dono/site' }],
      page: { number: 0, size: 100, totalElements: 1, totalPages: 1 },
    } as never)
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockResolvedValue(REPOS)
  })

  // ---------- caminho feliz ----------

  it('escolher um repo envia só githubRepoId e mostra o novo nome', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({ ...projetoBase, githubRepoId: 11, githubRepo: 'dono/site' })
    const user = userEvent.setup()
    const onAtualizado = renderSecao()

    await abrirSeletorEEscolher(user, 'dono/app (privado)')
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith('p-1', { githubRepoId: 10 }))
    expect(onAtualizado).toHaveBeenCalledWith(expect.objectContaining({ githubRepo: 'dono/site' }))
    expect(await screen.findByRole('status')).toHaveTextContent('Repositório ligado')
  })

  it('projeto ligado mostra link seguro para o GitHub', async () => {
    renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    const link = await screen.findByRole('link', { name: 'dono/app' })
    expect(link).toHaveAttribute('href', 'https://github.com/dono/app')
    expect(link).toHaveAttribute('target', '_blank')
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
  })

  // ---------- anomalias ----------

  it('integração indisponível esconde a seção', async () => {
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue({ ...CONECTADO, disponivel: false })
    renderSecao()

    await waitFor(() => expect(integracaoApi.buscarStatusGithub).toHaveBeenCalled())
    expect(screen.queryByRole('heading', { name: /repositório do github/i })).not.toBeInTheDocument()
  })

  it('falha ao buscar o status mostra o erro e tenta de novo', async () => {
    vi.mocked(integracaoApi.buscarStatusGithub)
      .mockRejectedValueOnce(new ApiError(500, 'Erro interno do servidor'))
      .mockResolvedValueOnce(CONECTADO)
    const user = userEvent.setup()
    renderSecao()

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno do servidor')
    expect(screen.getByRole('heading', { name: /repositório do github/i })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /tentar de novo/i }))

    expect(await screen.findByRole('button', { name: /escolher repositório/i })).toBeInTheDocument()
  })

  it('conta não conectada mostra link para integrações e nenhum seletor', async () => {
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue({ ...CONECTADO, conectado: false, conta: null })
    renderSecao()

    expect(await screen.findByRole('link', { name: /conectar em integrações/i })).toHaveAttribute('href', '/perfil/integracoes')
    expect(screen.queryByRole('button', { name: /escolher repositório/i })).not.toBeInTheDocument()
  })

  it('instalação sem repos mostra aviso e desabilita salvar', async () => {
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockResolvedValue([])
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))

    expect(await screen.findByText(/nenhum repositório foi liberado/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /salvar repositório/i })).toBeDisabled()
  })

  it('clique duplo em salvar envia um único PATCH', async () => {
    let resolver: (p: ProjetoResponse) => void = () => {}
    vi.mocked(projetoApi.atualizarProjeto).mockImplementation(
      () => new Promise<ProjetoResponse>((r) => { resolver = r }),
    )
    const user = userEvent.setup()
    renderSecao()

    await abrirSeletorEEscolher(user, 'dono/app (privado)')
    const salvar = screen.getByRole('button', { name: /salvar repositório/i })
    await user.dblClick(salvar)
    resolver({ ...projetoBase, githubRepoId: 11, githubRepo: 'dono/site' })

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledTimes(1))
  })

  it('desligar cancelado não envia nada', async () => {
    const user = userEvent.setup()
    renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    await abrirMenu(user)
    await user.click(screen.getByRole('menuitem', { name: /^desligar$/i }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: /cancelar/i }))

    expect(projetoApi.atualizarProjeto).not.toHaveBeenCalled()
    expect(screen.getByRole('link', { name: 'dono/app' })).toBeInTheDocument()
  })

  it('desligar confirmado envia githubRepoId null', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue(projetoBase)
    const user = userEvent.setup()
    const onAtualizado = renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    await abrirMenu(user)
    await user.click(screen.getByRole('menuitem', { name: /^desligar$/i }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: /^desligar$/i }))

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith('p-1', { githubRepoId: null }))
    expect(onAtualizado).toHaveBeenCalledWith(projetoBase)
  })

  it('nome fora do formato não vira link', () => {
    expect(hrefRepoGithub('javascript:alert(1)')).toBeNull()
    expect(hrefRepoGithub('Dono/App')).toBeNull()
    expect(hrefRepoGithub(null)).toBeNull()
    expect(hrefRepoGithub('dono/app')).toBe('https://github.com/dono/app')
  })

  // ---------- erros ----------

  it('409 de repo já ligado mostra link para o outro projeto e mantém o anterior', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(
      new ApiError(409, 'x', 'Repositório já ligado a outro projeto', { projetoId: 'p-outro' }),
    )
    const user = userEvent.setup()
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({ content: [], page: { number: 0, size: 100, totalElements: 0, totalPages: 0 } } as never)
    const onAtualizado = renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    await abrirMenu(user)
    await user.click(screen.getByRole('menuitem', { name: /trocar repositório/i }))
    await escolherNoCombobox(user, 'dono/site')
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/já está ligado a outro projeto/i)
    expect(screen.getByRole('link', { name: /ver o projeto/i })).toHaveAttribute('href', '/projetos/p-outro')
    expect(screen.getByRole('combobox', { name: 'Repositório' })).toBeInTheDocument()
    expect(onAtualizado).not.toHaveBeenCalled()
  })

  it('403 mostra que o App não acessa mais o repo', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(403, 'x', 'Repositório fora da instalação'))
    const user = userEvent.setup()
    renderSecao()

    await abrirSeletorEEscolher(user, 'dono/app (privado)')
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/não tem mais acesso a este repositório/i)
  })

  it('502 mostra GitHub indisponível e mantém o seletor aberto', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(502, 'x', 'GitHub indisponível'))
    const user = userEvent.setup()
    renderSecao()

    await abrirSeletorEEscolher(user, 'dono/app (privado)')
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/github está indisponível/i)
    expect(screen.getByRole('combobox', { name: 'Repositório' })).toHaveAttribute('placeholder', 'dono/app (privado)')
  })

  it('falha ao listar repos oferece tentar de novo e desabilita salvar', async () => {
    vi.mocked(integracaoApi.listarRepositoriosGithub)
      .mockRejectedValueOnce(new ApiError(502, 'x', 'GitHub indisponível'))
      .mockResolvedValueOnce(REPOS)
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/não foi possível carregar os repositórios/i)
    expect(screen.getByRole('button', { name: /salvar repositório/i })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: /tentar de novo/i }))
    await user.click(await screen.findByRole('combobox', { name: 'Repositório' }))
    expect(await screen.findByRole('option', { name: 'dono/app (privado)' })).toBeInTheDocument()
  })

  // ---------- #200: linha, vazio, combobox, ajuda ----------

  it('repo ligado vira linha com badge de visibilidade e menu com as três ações', async () => {
    const user = userEvent.setup()
    renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    expect(await screen.findByText('Privado')).toBeInTheDocument()
    await abrirMenu(user)

    expect(screen.getByRole('menuitem', { name: 'Trocar repositório' })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Abrir no GitHub' })).toHaveAttribute('href', 'https://github.com/dono/app')
    expect(screen.getByRole('menuitem', { name: 'Desligar' })).toBeInTheDocument()
  })

  it('sem repo mostra o estado vazio que explica e oferece os dois caminhos', async () => {
    renderSecao()

    expect(await screen.findByText('Ligue um repositório a este projeto')).toBeInTheDocument()
    expect(screen.getByText(/issues viram tarefas aqui/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Escolher repositório' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Liberar outro no GitHub' })).toBeInTheDocument()
  })

  it('Liberar outro no GitHub abre a URL de gerenciamento em nova aba', async () => {
    vi.mocked(integracaoApi.pedirUrlGerenciarGithub).mockResolvedValue('https://github.com/settings/installations/7')
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: 'Liberar outro no GitHub' }))

    await waitFor(() => expect(navegacao.abrirEmNovaAba).toHaveBeenCalledWith(integracaoApi.pedirUrlGerenciarGithub))
  })

  it('409 ao liberar no GitHub mostra o erro sem abrir aba', async () => {
    vi.mocked(integracaoApi.pedirUrlGerenciarGithub).mockRejectedValue(
      new ApiError(409, 'GitHub não conectado.', 'GitHub não conectado'),
    )
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: 'Liberar outro no GitHub' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('GitHub não conectado.')
    expect(navegacao.abrirEmNovaAba).toHaveBeenCalledTimes(1)
  })

  it('combobox filtra pela busca e mostra vazio com o rodapé de ajuda', async () => {
    const user = userEvent.setup()
    renderSecao()
    await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))
    const combobox = await screen.findByRole('combobox', { name: 'Repositório' })

    await user.type(combobox, 'zzz')

    expect(screen.getByText('Nenhum repositório encontrado')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Liberar no GitHub' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Atualizar' })).toBeInTheDocument()
  })

  it('repo já ligado a outro projeto aparece desabilitado com o nome do projeto e não é escolhido', async () => {
    const user = userEvent.setup()
    renderSecao()
    await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))
    await user.click(await screen.findByRole('combobox', { name: 'Repositório' }))

    const opcao = await screen.findByRole('option', { name: /dono\/site/ })
    expect(opcao).toHaveAttribute('aria-disabled', 'true')
    expect(opcao).toHaveTextContent('em uso: Outro')
    await user.click(opcao)

    expect(screen.getByRole('button', { name: /salvar repositório/i })).toBeDisabled()
  })

  it('Atualizar no rodapé relê a lista de repositórios', async () => {
    const user = userEvent.setup()
    renderSecao()
    await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))
    await user.click(await screen.findByRole('combobox', { name: 'Repositório' }))
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockResolvedValue([
      ...REPOS,
      { id: 12, nome: 'dono/novo', privado: false },
    ])

    await user.click(screen.getByRole('button', { name: 'Atualizar' }))
    await user.click(await screen.findByRole('combobox', { name: 'Repositório' }))

    expect(await screen.findByRole('option', { name: 'dono/novo' })).toBeInTheDocument()
  })

  function projetosPorStatus(porPagina: Record<string, unknown[][]>) {
    vi.mocked(projetoApi.listarProjetos).mockImplementation((async ({ status, page = 0 }: { status?: string; page?: number }) => {
      const paginas = porPagina[status ?? 'ATIVO'] ?? [[]]
      return { content: paginas[page] ?? [], page: { number: page, size: 100, totalElements: 0, totalPages: paginas.length } }
    }) as never)
  }

  it('repo de projeto arquivado aparece em uso com o nome e indicação de arquivado', async () => {
    projetosPorStatus({
      ATIVO: [[]],
      ARQUIVADO: [[{ ...projetoBase, id: 'p-arq', nome: 'Velho', status: 'ARQUIVADO', githubRepoId: 11, githubRepo: 'dono/site' }]],
    })
    const user = userEvent.setup()
    renderSecao()
    await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))
    await user.click(await screen.findByRole('combobox', { name: 'Repositório' }))

    const opcao = await screen.findByRole('option', { name: /dono\/site/ })
    expect(opcao).toHaveAttribute('aria-disabled', 'true')
    expect(opcao).toHaveTextContent('em uso: Velho (arquivado)')
    expect(projetoApi.listarProjetos).toHaveBeenCalledWith(expect.objectContaining({ status: 'ARQUIVADO' }))
  })

  it('repo de projeto na segunda página também aparece em uso', async () => {
    projetosPorStatus({
      ATIVO: [[{ ...projetoBase, id: 'p-a', nome: 'A', githubRepoId: 12 }], [{ ...projetoBase, id: 'p-b', nome: 'Distante', githubRepoId: 11 }]],
    })
    const user = userEvent.setup()
    renderSecao()
    await user.click(await screen.findByRole('button', { name: /escolher repositório/i }))
    await user.click(await screen.findByRole('combobox', { name: 'Repositório' }))

    expect(await screen.findByRole('option', { name: /dono\/site/ })).toHaveTextContent('em uso: Distante')
    expect(projetoApi.listarProjetos).toHaveBeenCalledWith(expect.objectContaining({ status: 'ATIVO', page: 1 }))
  })

  it('falha só na segunda página não impede escolher o repositório nem quebra o seletor', async () => {
    vi.mocked(projetoApi.listarProjetos).mockImplementation((async ({ page = 0 }: { page?: number }) => {
      if (page === 1) {
        throw new ApiError(500, 'erro')
      }
      return { content: [], page: { number: 0, size: 100, totalElements: 0, totalPages: 2 } }
    }) as never)
    const user = userEvent.setup()
    renderSecao()

    await abrirSeletorEEscolher(user, 'dono/site')

    expect(screen.getByRole('button', { name: /salvar repositório/i })).toBeEnabled()
  })

  it('falha ao listar projetos não impede escolher o repositório', async () => {
    vi.mocked(projetoApi.listarProjetos).mockRejectedValue(new ApiError(500, 'erro'))
    const user = userEvent.setup()
    renderSecao()

    await abrirSeletorEEscolher(user, 'dono/site')

    expect(screen.getByRole('button', { name: /salvar repositório/i })).toBeEnabled()
  })

  it('repo ligado sem visibilidade conhecida omite o badge', async () => {
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockRejectedValue(new ApiError(502, 'x'))
    renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    expect(await screen.findByRole('link', { name: 'dono/app' })).toBeInTheDocument()
    expect(screen.queryByText('Privado')).not.toBeInTheDocument()
    expect(screen.queryByText('Público')).not.toBeInTheDocument()
  })

  it('trocar o repo ligado zera o badge do anterior enquanto a visibilidade do novo não chega', async () => {
    const montar = (projeto: ProjetoResponse) => (
      <ToastProvider>
        <MemoryRouter>
          <RepositorioGithubSecao projeto={projeto} onAtualizado={vi.fn()} />
        </MemoryRouter>
      </ToastProvider>
    )
    const { rerender } = render(montar({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' }))
    expect(await screen.findByText('Privado')).toBeInTheDocument()
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockReturnValue(new Promise(() => undefined))

    rerender(montar({ ...projetoBase, githubRepoId: 11, githubRepo: 'dono/site' }))

    expect(await screen.findByRole('link', { name: 'dono/site' })).toBeInTheDocument()
    expect(screen.queryByText('Privado')).not.toBeInTheDocument()
  })
})
