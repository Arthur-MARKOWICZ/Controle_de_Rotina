import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as integracaoApi from '../../integracao/integracaoGithubApi'
import * as projetoApi from '../api/projetoApi'
import type { ProjetoResponse } from '../api/projetoApi'
import { hrefRepoGithub, RepositorioGithubSecao } from './RepositorioGithubSecao'

vi.mock('../../integracao/integracaoGithubApi', () => ({
  buscarStatusGithub: vi.fn(),
  listarRepositoriosGithub: vi.fn(),
}))

vi.mock('../api/projetoApi', () => ({
  atualizarProjeto: vi.fn(),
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
  const select = await screen.findByLabelText('Repositório')
  await waitFor(() => expect(select).toBeEnabled())
  await user.selectOptions(select, screen.getByRole('option', { name: nome }))
}

describe('RepositorioGithubSecao', () => {
  beforeEach(() => {
    vi.mocked(integracaoApi.buscarStatusGithub).mockReset()
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockReset()
    vi.mocked(projetoApi.atualizarProjeto).mockReset()
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockResolvedValue(REPOS)
  })

  // ---------- caminho feliz ----------

  it('escolher um repo envia só githubRepoId e mostra o novo nome', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({ ...projetoBase, githubRepoId: 11, githubRepo: 'dono/site' })
    const user = userEvent.setup()
    const onAtualizado = renderSecao()

    await abrirSeletorEEscolher(user, 'dono/site')
    expect(screen.getByRole('option', { name: 'dono/app (privado)' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith('p-1', { githubRepoId: 11 }))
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

  it('falha ao buscar o status esconde a seção', async () => {
    vi.mocked(integracaoApi.buscarStatusGithub).mockRejectedValue(new ApiError(500, 'erro'))
    renderSecao()

    await waitFor(() => expect(integracaoApi.buscarStatusGithub).toHaveBeenCalled())
    expect(screen.queryByRole('heading', { name: /repositório do github/i })).not.toBeInTheDocument()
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

    await abrirSeletorEEscolher(user, 'dono/site')
    const salvar = screen.getByRole('button', { name: /salvar repositório/i })
    await user.dblClick(salvar)
    resolver({ ...projetoBase, githubRepoId: 11, githubRepo: 'dono/site' })

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledTimes(1))
  })

  it('desligar cancelado não envia nada', async () => {
    const user = userEvent.setup()
    renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    await user.click(await screen.findByRole('button', { name: /^desligar$/i }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: /cancelar/i }))

    expect(projetoApi.atualizarProjeto).not.toHaveBeenCalled()
    expect(screen.getByRole('link', { name: 'dono/app' })).toBeInTheDocument()
  })

  it('desligar confirmado envia githubRepoId null', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue(projetoBase)
    const user = userEvent.setup()
    const onAtualizado = renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    await user.click(await screen.findByRole('button', { name: /^desligar$/i }))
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
    const onAtualizado = renderSecao({ ...projetoBase, githubRepoId: 10, githubRepo: 'dono/app' })

    await user.click(await screen.findByRole('button', { name: /trocar repositório/i }))
    const select = await screen.findByLabelText('Repositório')
    await waitFor(() => expect(select).toBeEnabled())
    await user.selectOptions(select, screen.getByRole('option', { name: 'dono/site' }))
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/já está ligado a outro projeto/i)
    expect(screen.getByRole('link', { name: /ver o projeto/i })).toHaveAttribute('href', '/projetos/p-outro')
    expect(screen.getByRole('link', { name: 'dono/app' })).toBeInTheDocument()
    expect(onAtualizado).not.toHaveBeenCalled()
  })

  it('403 mostra que o App não acessa mais o repo', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(403, 'x', 'Repositório fora da instalação'))
    const user = userEvent.setup()
    renderSecao()

    await abrirSeletorEEscolher(user, 'dono/site')
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/não tem mais acesso a este repositório/i)
  })

  it('502 mostra GitHub indisponível e mantém o seletor aberto', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(502, 'x', 'GitHub indisponível'))
    const user = userEvent.setup()
    renderSecao()

    await abrirSeletorEEscolher(user, 'dono/site')
    await user.click(screen.getByRole('button', { name: /salvar repositório/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/github está indisponível/i)
    expect(screen.getByLabelText('Repositório')).toHaveValue('11')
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
    expect(await screen.findByRole('option', { name: 'dono/site' })).toBeInTheDocument()
  })
})
