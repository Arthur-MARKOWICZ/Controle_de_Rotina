import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { GithubIntegracaoCard } from './GithubIntegracaoCard'
import * as api from './integracaoGithubApi'
import * as navegacao from './navegacaoExterna'
import * as projetoApi from '../projeto/api/projetoApi'

vi.mock('./integracaoGithubApi')
vi.mock('./navegacaoExterna')
vi.mock('../projeto/api/projetoApi')

const REPOS = [
  { id: 10, nome: 'dono/app', privado: true },
  { id: 11, nome: 'dono/site', privado: false },
  { id: 12, nome: 'dono/estudos', privado: true },
  { id: 13, nome: 'dono/dotfiles', privado: false },
]

function pagina(content: unknown[]) {
  return { content, page: { number: 0, size: 100, totalElements: content.length, totalPages: 1 } } as never
}

const DESCONECTADO = { disponivel: true, conectado: false, conta: null, conectadoEm: null }
const CONECTADO = { disponivel: true, conectado: true, conta: 'fulano', conectadoEm: '2026-11-26T02:59:00Z' }

function renderCard() {
  return render(
    <MemoryRouter>
      <GithubIntegracaoCard />
    </MemoryRouter>,
  )
}

describe('GithubIntegracaoCard', () => {
  beforeEach(() => {
    vi.mocked(api.buscarStatusGithub).mockReset()
    vi.mocked(api.pedirUrlInstalacaoGithub).mockReset()
    vi.mocked(api.desconectarGithub).mockReset()
    vi.mocked(navegacao.irParaUrlExterna).mockReset()
    vi.mocked(navegacao.abrirEmNovaAba).mockReset()
    vi.mocked(navegacao.abrirEmNovaAba).mockImplementation(async (obterUrl) => {
      await obterUrl()
    })
    vi.mocked(api.listarRepositoriosGithub).mockReset()
    vi.mocked(api.pedirUrlGerenciarGithub).mockReset()
    vi.mocked(projetoApi.listarProjetos).mockReset()
    vi.mocked(api.listarRepositoriosGithub).mockResolvedValue(REPOS)
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue(
      pagina([
        { id: 'p-1', nome: 'Controle', githubRepoId: 10 },
        { id: 'p-2', nome: 'Blog', githubRepoId: 11 },
      ]),
    )
  })

  it('conectado mostra a conta, link para sugestões e Desconectar', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)

    renderCard()

    expect(await screen.findByText('fulano')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /ver sugestões/i })).toHaveAttribute('href', '/sugestoes')
    expect(screen.getByRole('button', { name: 'Desconectar' })).toBeEnabled()
    expect(screen.queryByRole('button', { name: 'Conectar GitHub' })).not.toBeInTheDocument()
  })

  it('conectar leva o navegador à URL de instalação', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlInstalacaoGithub).mockResolvedValue('https://github.com/apps/x/installations/new?state=abc')

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Conectar GitHub' }))

    await waitFor(() =>
      expect(navegacao.irParaUrlExterna).toHaveBeenCalledWith('https://github.com/apps/x/installations/new?state=abc'),
    )
  })

  it('clique duplo em conectar faz um único pedido', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlInstalacaoGithub).mockReturnValue(new Promise(() => {}))

    renderCard()
    const botao = await screen.findByRole('button', { name: 'Conectar GitHub' })
    fireEvent.click(botao)
    fireEvent.click(botao)

    await waitFor(() => expect(api.pedirUrlInstalacaoGithub).toHaveBeenCalledTimes(1))
    expect(screen.getByRole('button', { name: /abrindo o github/i })).toBeDisabled()
  })

  it('desconectar cancelado não chama a API e mantém a conta', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Desconectar' }))
    const dialogo = await screen.findByRole('dialog')
    expect(dialogo).toHaveTextContent(/desinstalado da sua conta do GitHub/i)
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(api.desconectarGithub).not.toHaveBeenCalled()
    expect(screen.getByText('fulano')).toBeInTheDocument()
  })

  it('desconectar confirmado volta a mostrar Conectar', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(api.desconectarGithub).mockResolvedValue()

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
    expect(api.desconectarGithub).toHaveBeenCalledTimes(1)
    expect(screen.queryByText('fulano')).not.toBeInTheDocument()
  })

  it('integração indisponível não mostra botões', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue({ ...DESCONECTADO, disponivel: false })

    renderCard()

    expect(await screen.findByText(/não está disponível/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Conectar GitHub' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Desconectar' })).not.toBeInTheDocument()
  })

  it('falha ao carregar mostra erro e tenta de novo', async () => {
    vi.mocked(api.buscarStatusGithub)
      .mockRejectedValueOnce(new ApiError(500, 'Resposta inválida da API (não é JSON).'))
      .mockResolvedValueOnce(DESCONECTADO)

    renderCard()

    expect(await screen.findByRole('alert')).toHaveTextContent('Resposta inválida da API (não é JSON).')
    expect(screen.queryByRole('button', { name: 'Conectar GitHub' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
  })

  it('503 ao conectar mostra a mensagem e não sai da página', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlInstalacaoGithub).mockRejectedValue(
      new ApiError(503, 'A integração com o GitHub não está configurada neste servidor.', 'Integração com GitHub indisponível'),
    )

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Conectar GitHub' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('não está configurada neste servidor')
    expect(navegacao.irParaUrlExterna).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Conectar GitHub' })).toBeEnabled()
  })

  it('502 ao desconectar mantém a conta e mostra GitHub indisponível', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(api.desconectarGithub).mockRejectedValue(new ApiError(502, 'GitHub indisponível', 'GitHub indisponível'))

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('GitHub indisponível')
    expect(screen.getByText('fulano')).toBeInTheDocument()
  })

  it('mostra conectadoEm e a tabela com projeto ligado ou Criar projeto', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)

    renderCard()

    expect(await screen.findByText(/conectado em 25\/11\/2026/)).toBeInTheDocument()
    const linhas = await screen.findAllByRole('row')
    expect(linhas).toHaveLength(5)
    expect(screen.getByRole('heading', { name: 'Repositórios liberados (4)' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Controle' })).toHaveAttribute('href', '/projetos/p-1')
    const criar = screen.getAllByRole('link', { name: 'Criar projeto' })
    expect(criar.map((a) => a.getAttribute('href'))).toEqual(['/projetos/nova?repo=12', '/projetos/nova?repo=13'])
    expect(within(linhas[1]).getByText('Privado')).toBeInTheDocument()
    expect(within(linhas[2]).getByText('Público')).toBeInTheDocument()
  })

  it('enquanto carrega mostra skeleton e não mostra Conectar', () => {
    vi.mocked(api.buscarStatusGithub).mockReturnValue(new Promise(() => {}))

    renderCard()

    expect(screen.getByRole('status')).toHaveTextContent('Carregando…')
    expect(screen.queryByRole('button', { name: 'Conectar GitHub' })).not.toBeInTheDocument()
  })

  it('Liberar mais no GitHub pede a URL e abre em nova aba', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(api.pedirUrlGerenciarGithub).mockResolvedValue('https://github.com/settings/installations/7')

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Liberar mais no GitHub' }))

    await waitFor(() =>
      expect(navegacao.abrirEmNovaAba).toHaveBeenCalledWith(api.pedirUrlGerenciarGithub),
    )
  })

  it('409 ao liberar mais mostra o erro e não abre aba', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(api.pedirUrlGerenciarGithub).mockRejectedValue(
      new ApiError(409, 'Conecte a sua conta do GitHub em Integrações.', 'GitHub não conectado'),
    )

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Liberar mais no GitHub' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Conecte a sua conta do GitHub')
    expect(navegacao.abrirEmNovaAba).toHaveBeenCalledTimes(1)
  })

  it('Atualizar relê a lista e mostra o repositório novo', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(api.listarRepositoriosGithub)
      .mockResolvedValueOnce(REPOS.slice(0, 2))
      .mockResolvedValueOnce(REPOS)

    renderCard()
    await screen.findByRole('heading', { name: 'Repositórios liberados (2)' })
    fireEvent.click(screen.getByRole('button', { name: /atualizar/i }))

    expect(await screen.findByRole('heading', { name: 'Repositórios liberados (4)' })).toBeInTheDocument()
    expect(screen.getByText('dono/dotfiles')).toBeInTheDocument()
  })

  it('lista vazia explica e oferece Liberar no GitHub', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(api.listarRepositoriosGithub).mockResolvedValue([])

    renderCard()

    expect(await screen.findByText(/nenhum repositório foi liberado/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Liberar no GitHub' })).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('falha ao listar repositórios mantém a conta visível e tenta de novo', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(api.listarRepositoriosGithub)
      .mockRejectedValueOnce(new ApiError(502, 'GitHub indisponível', 'GitHub indisponível'))
      .mockResolvedValueOnce(REPOS)

    renderCard()

    expect(await screen.findByRole('alert')).toHaveTextContent('GitHub indisponível')
    expect(screen.getByText('fulano')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('table')).toBeInTheDocument()
  })

  it('falha ao listar projetos também vira erro com Tentar de novo', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(projetoApi.listarProjetos).mockRejectedValue(new ApiError(500, 'Erro interno'))

    renderCard()

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno')
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  function projetosPorStatus(porPagina: Record<string, unknown[][]>) {
    vi.mocked(projetoApi.listarProjetos).mockImplementation((async ({ status, page = 0 }: { status?: string; page?: number }) => {
      const paginas = porPagina[status ?? 'ATIVO'] ?? [[]]
      return { content: paginas[page] ?? [], page: { number: page, size: 100, totalElements: 0, totalPages: paginas.length } }
    }) as never)
  }

  it('repo de projeto arquivado mostra o nome do projeto com a marca Arquivado, não Sem projeto', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    projetosPorStatus({
      ATIVO: [[{ id: 'p-1', nome: 'Controle', status: 'ATIVO', githubRepoId: 10 }]],
      ARQUIVADO: [[{ id: 'p-9', nome: 'Velho', status: 'ARQUIVADO', githubRepoId: 12 }]],
    })

    renderCard()

    const linha = (await screen.findByText('dono/estudos')).closest('tr') as HTMLElement
    expect(within(linha).getByRole('link', { name: 'Velho' })).toHaveAttribute('href', '/projetos/p-9')
    expect(within(linha).getByText('Arquivado')).toBeInTheDocument()
    expect(within(linha).queryByText(/Sem projeto/)).not.toBeInTheDocument()
  })

  it('repo de projeto na segunda página também ganha o nome do projeto', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    projetosPorStatus({
      ATIVO: [[{ id: 'p-1', nome: 'Controle', status: 'ATIVO', githubRepoId: 10 }], [{ id: 'p-2', nome: 'Distante', status: 'ATIVO', githubRepoId: 13 }]],
    })

    renderCard()

    const linha = (await screen.findByText('dono/dotfiles')).closest('tr') as HTMLElement
    expect(within(linha).getByRole('link', { name: 'Distante' })).toBeInTheDocument()
    expect(projetoApi.listarProjetos).toHaveBeenCalledWith(expect.objectContaining({ status: 'ATIVO', page: 1 }))
  })

  it('falha numa das páginas mostra o erro com Tentar de novo, sem tabela com dados parciais, e recupera', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(projetoApi.listarProjetos).mockImplementation((async ({ page = 0 }: { page?: number }) => {
      if (page === 1) {
        throw new ApiError(500, 'Página 2 falhou')
      }
      return { content: [], page: { number: 0, size: 100, totalElements: 0, totalPages: 2 } }
    }) as never)

    renderCard()

    expect(await screen.findByRole('alert')).toHaveTextContent('Página 2 falhou')
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    projetosPorStatus({ ATIVO: [[]] })
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('table')).toBeInTheDocument()
  })

  it('desconectado não lista repositórios', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(DESCONECTADO)

    renderCard()

    await screen.findByRole('button', { name: 'Conectar GitHub' })
    expect(api.listarRepositoriosGithub).not.toHaveBeenCalled()
  })
})
