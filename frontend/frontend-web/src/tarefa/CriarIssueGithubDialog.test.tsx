import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as tarefaApi from './api/tarefaApi'
import { CriarIssueGithubDialog, mensagemErroIssueGithub } from './CriarIssueGithubDialog'
import { tarefa as tarefaFake } from '../test/revisaoFixtures'

vi.mock('./api/tarefaApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/tarefaApi')>()
  return { ...actual, buscarPreviaIssueGithub: vi.fn(), criarIssueGithub: vi.fn() }
})

const PUBLICA = { repo: 'dono/app', privado: false, titulo: 'Corrigir login', corpo: 'Ver sessão' }

function renderizar(props: Partial<Parameters<typeof CriarIssueGithubDialog>[0]> = {}) {
  const aoCriar = vi.fn()
  const aoFechar = vi.fn()
  const aoConflito = vi.fn()
  render(
    <CriarIssueGithubDialog tarefaId="t-1" aberto aoFechar={aoFechar} aoCriar={aoCriar} aoConflito={aoConflito} {...props} />,
  )
  return { aoCriar, aoFechar, aoConflito }
}

describe('CriarIssueGithubDialog', () => {
  beforeEach(() => {
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockReset()
    vi.mocked(tarefaApi.criarIssueGithub).mockReset()
  })

  it('carrega a prévia, permite editar e cria a issue com o texto do diálogo', async () => {
    const user = userEvent.setup()
    const vinculada = tarefaFake({ id: 't-1', githubRepo: 'dono/app', githubIssueNumero: 42 })
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockResolvedValue(PUBLICA)
    vi.mocked(tarefaApi.criarIssueGithub).mockResolvedValue(vinculada)
    const { aoCriar } = renderizar()

    expect(screen.getByRole('status')).toHaveTextContent('Preparando a issue')
    const titulo = await screen.findByLabelText('Título')
    expect(titulo).toHaveValue('Corrigir login')
    expect(screen.getByLabelText('Descrição (opcional)')).toHaveValue('Ver sessão')
    expect(screen.getByRole('alert')).toHaveTextContent('dono/app é público: qualquer pessoa poderá ver este texto.')

    await user.clear(screen.getByLabelText('Descrição (opcional)'))
    await user.click(screen.getByRole('button', { name: 'Criar issue' }))

    expect(tarefaApi.criarIssueGithub).toHaveBeenCalledWith('t-1', { titulo: 'Corrigir login', corpo: '' })
    await waitFor(() => expect(aoCriar).toHaveBeenCalledWith(vinculada))
  })

  it('repo privado não mostra o aviso de público', async () => {
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockResolvedValue({ ...PUBLICA, privado: true })
    renderizar()

    await screen.findByLabelText('Título')
    expect(screen.queryByText(/é público/)).not.toBeInTheDocument()
  })

  it('título apagado desabilita o criar e mostra a mensagem', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockResolvedValue(PUBLICA)
    renderizar()

    await user.clear(await screen.findByLabelText('Título'))

    expect(screen.getByRole('button', { name: 'Criar issue' })).toBeDisabled()
    expect(screen.getByText('O título é obrigatório.')).toBeInTheDocument()
    expect(tarefaApi.criarIssueGithub).not.toHaveBeenCalled()
  })

  it('clique duplo envia um único POST', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockResolvedValue(PUBLICA)
    let resolver: (t: tarefaApi.TarefaResponse) => void = () => {}
    vi.mocked(tarefaApi.criarIssueGithub).mockReturnValue(new Promise((r) => (resolver = r)))
    renderizar()

    const botao = await screen.findByRole('button', { name: 'Criar issue' })
    await user.dblClick(botao)

    expect(tarefaApi.criarIssueGithub).toHaveBeenCalledTimes(1)
    resolver(tarefaFake({ id: 't-1' }))
  })

  it('cancelar fecha sem chamar a criação', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockResolvedValue(PUBLICA)
    const { aoFechar } = renderizar()

    await screen.findByLabelText('Título')
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(aoFechar).toHaveBeenCalled()
    expect(tarefaApi.criarIssueGithub).not.toHaveBeenCalled()
  })

  it('prévia com permissão ausente mostra a mensagem e não mostra os campos', async () => {
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockRejectedValue(
      new ApiError(502, 'Aceite', 'Permissão do GitHub ausente'),
    )
    renderizar()

    expect(await screen.findByRole('alert')).toHaveTextContent('permissão Issues')
    expect(screen.queryByLabelText('Título')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Criar issue' })).not.toBeInTheDocument()
  })

  it('prévia com 422 mostra que o projeto não tem repositório', async () => {
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockRejectedValue(
      new ApiError(422, 'x', 'Projeto sem repositório do GitHub'),
    )
    renderizar()

    expect(await screen.findByRole('alert')).toHaveTextContent('O projeto desta tarefa não tem repositório do GitHub.')
  })

  it('GitHub indisponível ao criar mantém o diálogo com o texto editado', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockResolvedValue({ ...PUBLICA, privado: true })
    vi.mocked(tarefaApi.criarIssueGithub).mockRejectedValue(new ApiError(502, 'x', 'GitHub indisponível'))
    const { aoCriar } = renderizar()

    const titulo = await screen.findByLabelText('Título')
    await user.clear(titulo)
    await user.type(titulo, 'Login expira cedo')
    await user.click(screen.getByRole('button', { name: 'Criar issue' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível falar com o GitHub. Tente novamente.')
    expect(screen.getByLabelText('Título')).toHaveValue('Login expira cedo')
    expect(aoCriar).not.toHaveBeenCalled()
  })

  it('409 ao criar delega ao pai pelo aoConflito', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarPreviaIssueGithub).mockResolvedValue(PUBLICA)
    vi.mocked(tarefaApi.criarIssueGithub).mockRejectedValue(new ApiError(409, 'x', 'Tarefa já ligada a uma issue'))
    const { aoConflito, aoCriar } = renderizar()

    await user.click(await screen.findByRole('button', { name: 'Criar issue' }))

    await waitFor(() => expect(aoConflito).toHaveBeenCalled())
    expect(aoCriar).not.toHaveBeenCalled()
  })

  it('mapeia mensagens de erro por status e título', () => {
    expect(mensagemErroIssueGithub(new ApiError(409, 'x'))).toBe('Esta tarefa já tem uma issue.')
    expect(mensagemErroIssueGithub(new ApiError(503, 'x'))).toContain('não está disponível')
    expect(mensagemErroIssueGithub(new TypeError('Failed to fetch'))).toBe('Não foi possível falar com o GitHub. Tente novamente.')
  })
})
