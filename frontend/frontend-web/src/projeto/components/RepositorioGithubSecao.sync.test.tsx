import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as integracaoApi from '../../integracao/integracaoGithubApi'
import * as projetoApi from '../api/projetoApi'
import type { ProjetoResponse } from '../api/projetoApi'
import { RepositorioGithubSecao } from './RepositorioGithubSecao'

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

const privado: ProjetoResponse = {
  id: 'p-1',
  nome: 'App',
  descricao: null,
  status: 'ATIVO',
  createdAt: '2026-11-01T12:00:00Z',
  updatedAt: '2026-11-01T12:00:00Z',
  githubRepoId: 10,
  githubRepo: 'dono/app',
  githubCriarTarefaAuto: false,
  githubCriarIssueAuto: false,
}
const publico: ProjetoResponse = { ...privado, githubRepoId: 11, githubRepo: 'dono/site' }

function renderSecao(projeto: ProjetoResponse) {
  const onAtualizado = vi.fn()
  render(
    <ToastProvider>
      <MemoryRouter>
        <RepositorioGithubSecao projeto={projeto} onAtualizado={onAtualizado} />
      </MemoryRouter>
    </ToastProvider>,
  )
  return onAtualizado
}

const switchTarefa = () => screen.findByRole('switch', { name: 'Criar tarefa ao abrir issue' })
const switchIssue = () => screen.findByRole('switch', { name: 'Criar issue ao criar tarefa' })

describe('RepositorioGithubSecao — sincronização automática', () => {
  beforeEach(() => {
    vi.mocked(integracaoApi.buscarStatusGithub).mockReset()
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockReset()
    vi.mocked(projetoApi.atualizarProjeto).mockReset()
    vi.mocked(integracaoApi.buscarStatusGithub).mockResolvedValue(CONECTADO)
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockResolvedValue(REPOS)
  })

  // ---------- caminho feliz ----------

  it('liga "Criar tarefa ao abrir issue" enviando só esse campo', async () => {
    const salvo = { ...privado, githubCriarTarefaAuto: true }
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue(salvo)
    const user = userEvent.setup()
    const onAtualizado = renderSecao(privado)

    await user.click(await switchTarefa())

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith('p-1', { githubCriarTarefaAuto: true }))
    expect(onAtualizado).toHaveBeenCalledWith(salvo)
  })

  it('explica que só issues de colaboradores viram tarefa', async () => {
    renderSecao(privado)

    await switchTarefa()
    expect(screen.getByText(/issues suas ou de colaboradores viram tarefa/i)).toBeInTheDocument()
    expect(screen.getByText(/as demais ficam como sugestão/i)).toBeInTheDocument()
  })

  it('toast confirma ao ligar e ao desligar uma opção', async () => {
    vi.mocked(projetoApi.atualizarProjeto)
      .mockResolvedValueOnce({ ...privado, githubCriarTarefaAuto: true })
      .mockResolvedValueOnce(privado)
    const user = userEvent.setup()
    const { rerender } = render(
      <ToastProvider>
        <MemoryRouter>
          <RepositorioGithubSecao projeto={privado} onAtualizado={vi.fn()} />
        </MemoryRouter>
      </ToastProvider>,
    )

    await user.click(await switchTarefa())
    expect(await screen.findByText('Criar tarefa ao abrir issue: ligado')).toBeInTheDocument()
    rerender(
      <ToastProvider>
        <MemoryRouter>
          <RepositorioGithubSecao projeto={{ ...privado, githubCriarTarefaAuto: true }} onAtualizado={vi.fn()} />
        </MemoryRouter>
      </ToastProvider>,
    )
    await user.click(await switchTarefa())

    expect(await screen.findByText('Criar tarefa ao abrir issue: desligado')).toBeInTheDocument()
  })

  it('a dica de cada switch é a descrição acessível do controle', async () => {
    renderSecao(privado)

    expect(await switchTarefa()).toHaveAccessibleDescription(/colaboradores viram tarefa/i)
    expect(await switchIssue()).toHaveAccessibleDescription(/título e a descrição de toda tarefa nova/i)
  })

  it('erro ao salvar a opção não mostra toast de sucesso', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(502, 'x', 'GitHub indisponível'))
    const user = userEvent.setup()
    renderSecao(privado)

    await user.click(await switchTarefa())

    expect(await screen.findByText(/github está indisponível/i)).toBeInTheDocument()
    expect(screen.queryByText(/: ligado/)).not.toBeInTheDocument()
  })

  // ---------- anomalias ----------

  it('mostra os dois switches no estado salvo, independentes', async () => {
    renderSecao({ ...privado, githubCriarIssueAuto: true })

    expect(await switchTarefa()).not.toBeChecked()
    expect(await switchIssue()).toBeChecked()
  })

  it('sem repo ligado não mostra switch nenhum', async () => {
    renderSecao({ ...privado, githubRepoId: null, githubRepo: null })

    await screen.findByRole('button', { name: /escolher repositório/i })
    expect(screen.queryByRole('switch')).not.toBeInTheDocument()
  })

  it('repo privado liga a issue automática sem pedir confirmação', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({ ...privado, githubCriarIssueAuto: true })
    const user = userEvent.setup()
    renderSecao(privado)

    await user.click(await switchIssue())

    await waitFor(() => expect(vi.mocked(projetoApi.atualizarProjeto)).toHaveBeenCalledWith('p-1', { githubCriarIssueAuto: true }))
    expect(vi.mocked(projetoApi.atualizarProjeto).mock.calls[0][1]).not.toHaveProperty('githubCriarIssueAutoAckPublico')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('repo público pede confirmação e salva ao confirmar', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({ ...publico, githubCriarIssueAuto: true })
    const user = userEvent.setup()
    renderSecao(publico)

    await user.click(await switchIssue())
    const dialogo = await screen.findByRole('dialog')
    expect(dialogo).toHaveTextContent(/dono\/site é um repositório público/i)
    expect(projetoApi.atualizarProjeto).not.toHaveBeenCalled()
    await user.click(within(dialogo).getByRole('button', { name: /^ligar$/i }))

    await waitFor(() =>
      expect(vi.mocked(projetoApi.atualizarProjeto)).toHaveBeenCalledWith('p-1', {
        githubCriarIssueAuto: true,
        githubCriarIssueAutoAckPublico: true,
      }),
    )
  })

  it('repo público cancelado não salva e o switch continua desligado', async () => {
    const user = userEvent.setup()
    renderSecao(publico)

    await user.click(await switchIssue())
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: /cancelar/i }))

    expect(projetoApi.atualizarProjeto).not.toHaveBeenCalled()
    expect(await switchIssue()).not.toBeChecked()
  })

  it('não consegue ver a visibilidade do repo: trata como público e confirma', async () => {
    vi.mocked(integracaoApi.listarRepositoriosGithub).mockRejectedValue(new ApiError(500, 'x'))
    const user = userEvent.setup()
    renderSecao(privado)

    await user.click(await switchIssue())

    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    expect(projetoApi.atualizarProjeto).not.toHaveBeenCalled()
  })

  it('desligar a issue automática não pede confirmação', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockResolvedValue({ ...publico, githubCriarIssueAuto: false })
    const user = userEvent.setup()
    renderSecao({ ...publico, githubCriarIssueAuto: true })

    await user.click(await switchIssue())

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledWith('p-1', { githubCriarIssueAuto: false }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  // ---------- erros ----------

  it('422 de confirmação pública mostra a mensagem e o switch volta desligado', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(
      new ApiError(422, 'x', 'Confirmação de repositório público ausente'),
    )
    const user = userEvent.setup()
    const onAtualizado = renderSecao(privado)

    await user.click(await switchIssue())

    expect(await screen.findByRole('alert')).toHaveTextContent(/repositório público/i)
    expect(await switchIssue()).not.toBeChecked()
    expect(onAtualizado).not.toHaveBeenCalled()
  })

  it('422 de permissão mostra a mensagem e o switch volta desligado', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(
      new ApiError(422, 'x', 'Permissão do GitHub ausente'),
    )
    const user = userEvent.setup()
    const onAtualizado = renderSecao(privado)

    await user.click(await switchIssue())

    expect(await screen.findByRole('alert')).toHaveTextContent(/permissão de escrita em Issues/i)
    expect(await switchIssue()).not.toBeChecked()
    expect(onAtualizado).not.toHaveBeenCalled()
  })

  it('502 mostra GitHub indisponível e mantém o estado salvo', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(502, 'x', 'GitHub indisponível'))
    const user = userEvent.setup()
    renderSecao(privado)

    await user.click(await switchTarefa())

    expect(await screen.findByRole('alert')).toHaveTextContent(/github está indisponível/i)
    expect(await switchTarefa()).not.toBeChecked()
  })

  it('409 de GitHub não conectado oferece o link das integrações', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new ApiError(409, 'x', 'GitHub não conectado'))
    const user = userEvent.setup()
    renderSecao(privado)

    await user.click(await switchTarefa())

    expect(await screen.findByRole('link', { name: /ir para integrações/i })).toHaveAttribute('href', '/perfil/integracoes')
  })

  it('404 e 500 mostram a mensagem da API', async () => {
    vi.mocked(projetoApi.atualizarProjeto)
      .mockRejectedValueOnce(new ApiError(404, 'Projeto não encontrado'))
      .mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
    const user = userEvent.setup()
    renderSecao(privado)

    await user.click(await switchTarefa())
    expect(await screen.findByRole('alert')).toHaveTextContent('Projeto não encontrado')
    await user.click(await switchTarefa())
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Erro interno'))
  })

  it('falha de rede, timeout ou JSON inválido (erro que não é ApiError) mostra mensagem genérica', async () => {
    vi.mocked(projetoApi.atualizarProjeto).mockRejectedValue(new TypeError('Failed to fetch'))
    const user = userEvent.setup()
    renderSecao(privado)

    await user.click(await switchTarefa())

    expect(await screen.findByRole('alert')).toHaveTextContent(/não foi possível salvar a opção/i)
  })

  it('clique duplo no switch envia um único PATCH', async () => {
    let resolver: (p: ProjetoResponse) => void = () => {}
    vi.mocked(projetoApi.atualizarProjeto).mockImplementation(
      () => new Promise<ProjetoResponse>((r) => { resolver = r }),
    )
    const user = userEvent.setup()
    renderSecao(privado)

    await user.dblClick(await switchTarefa())
    resolver({ ...privado, githubCriarTarefaAuto: true })

    await waitFor(() => expect(projetoApi.atualizarProjeto).toHaveBeenCalledTimes(1))
  })
})
