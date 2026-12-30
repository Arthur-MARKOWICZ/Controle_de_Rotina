import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ToastProvider } from '../../../feedback/ToastProvider'
import * as api from '../../api/sessaoApi'
import { SessoesAtivas } from './SessoesAtivas'

vi.mock('../../api/sessaoApi')

const ATUAL = {
  id: 's-atual',
  iniciadaEm: '2026-12-12T11:14:00Z',
  ultimoUsoEm: '2026-12-30T12:00:00Z',
  dispositivo: 'Chrome no Windows',
  atual: true,
}
const OUTRA = {
  id: 's-outra',
  iniciadaEm: '2026-12-20T22:02:00Z',
  ultimoUsoEm: '2026-12-30T11:28:00Z',
  dispositivo: 'App Android',
  atual: false,
}
const OUTRA_2 = {
  id: 's-outra-2',
  iniciadaEm: '2026-12-21T10:00:00Z',
  ultimoUsoEm: '2026-12-30T10:00:00Z',
  dispositivo: 'Firefox no Linux',
  atual: false,
}

function renderizar() {
  return render(
    <ToastProvider>
      <MemoryRouter>
        <SessoesAtivas />
      </MemoryRouter>
    </ToastProvider>,
  )
}

describe('SessoesAtivas', () => {
  beforeEach(() => {
    vi.mocked(api.listarSessoes).mockReset()
    vi.mocked(api.encerrarSessao).mockReset()
    vi.mocked(api.encerrarOutrasSessoes).mockReset()
  })

  it('mostra a sessão atual primeiro com Este dispositivo e sem Encerrar', async () => {
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL, OUTRA])
    renderizar()

    expect(await screen.findByText('Chrome no Windows')).toBeInTheDocument()
    expect(screen.getByText('Este dispositivo')).toBeInTheDocument()
    expect(screen.getByText('Chrome no Windows').closest('p')).toHaveTextContent(
      'Chrome no Windows, Este dispositivo',
    )
    expect(screen.getByText('Ativa agora')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Encerrar sessão em App Android' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Encerrar sessão em Chrome no Windows' })).not.toBeInTheDocument()
  })

  it('só a sessão atual mostra o vazio e esconde Encerrar todas as outras', async () => {
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL])
    renderizar()

    expect(await screen.findByText('Nenhuma outra sessão ativa.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Encerrar todas as outras' })).not.toBeInTheDocument()
  })

  it('sem nome mostra Dispositivo não identificado', async () => {
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL, { ...OUTRA, dispositivo: null }])
    renderizar()

    expect(await screen.findByText('Dispositivo não identificado')).toBeInTheDocument()
  })

  it('cancelar a confirmação não encerra e devolve o foco', async () => {
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL, OUTRA])
    const user = userEvent.setup()
    renderizar()

    const botao = await screen.findByRole('button', { name: 'Encerrar sessão em App Android' })
    await user.click(botao)
    const dialogo = await screen.findByRole('dialog')
    expect(within(dialogo).getByRole('button', { name: 'Cancelar' })).toHaveFocus()
    await user.click(within(dialogo).getByRole('button', { name: 'Cancelar' }))

    expect(api.encerrarSessao).not.toHaveBeenCalled()
    expect(botao).toHaveFocus()
  })

  it('encerrar com sucesso remove o item e mostra o toast', async () => {
    vi.mocked(api.listarSessoes)
      .mockResolvedValueOnce([ATUAL, OUTRA])
      .mockResolvedValueOnce([ATUAL, OUTRA])
      .mockResolvedValueOnce([ATUAL])
    vi.mocked(api.encerrarSessao).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderizar()

    await user.click(await screen.findByRole('button', { name: 'Encerrar sessão em App Android' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Encerrar sessão' }))

    expect(await screen.findByText('Sessão encerrada.')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByText('App Android')).not.toBeInTheDocument())
  })

  it('após encerrar com duas outras sessões o foco vai para a próxima', async () => {
    vi.mocked(api.listarSessoes)
      .mockResolvedValueOnce([ATUAL, OUTRA, OUTRA_2])
      .mockResolvedValueOnce([ATUAL, OUTRA, OUTRA_2])
      .mockResolvedValueOnce([ATUAL, OUTRA_2])
    vi.mocked(api.encerrarSessao).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderizar()

    await user.click(await screen.findByRole('button', { name: 'Encerrar sessão em App Android' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Encerrar sessão' }))

    expect(await screen.findByText('Sessão encerrada.')).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.getByRole('button', { name: 'Encerrar sessão em Firefox no Linux' })).toHaveFocus(),
    )
    expect(document.activeElement).not.toBe(document.body)
  })

  it('sessão já encerrada mostra o aviso específico', async () => {
    vi.mocked(api.listarSessoes)
      .mockResolvedValueOnce([ATUAL, OUTRA])
      .mockResolvedValueOnce([ATUAL])
      .mockResolvedValueOnce([ATUAL])
    vi.mocked(api.encerrarSessao).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderizar()

    await user.click(await screen.findByRole('button', { name: 'Encerrar sessão em App Android' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Encerrar sessão' }))

    expect(await screen.findByText('Essa sessão já estava encerrada.')).toBeInTheDocument()
  })

  it('erro ao encerrar mantém o item e mostra a mensagem', async () => {
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL, OUTRA, OUTRA_2])
    vi.mocked(api.encerrarSessao).mockRejectedValue(new Error('falhou'))
    const user = userEvent.setup()
    renderizar()

    const botao = await screen.findByRole('button', { name: 'Encerrar sessão em App Android' })
    await user.click(botao)
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Encerrar sessão' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível encerrar a sessão. Tente novamente.')
    expect(screen.getByText('App Android')).toBeInTheDocument()
    await waitFor(() => expect(botao).toHaveFocus())
    expect(document.activeElement).not.toBe(document.body)
  })

  it('falha ao carregar mostra Tentar de novo', async () => {
    vi.mocked(api.listarSessoes).mockRejectedValueOnce(new Error('boom')).mockResolvedValueOnce([ATUAL])
    const user = userEvent.setup()
    renderizar()

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar as sessões.')
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByText('Este dispositivo')).toBeInTheDocument()
  })

  it('nova tentativa mantém o erro e, se falhar de novo, devolve o foco ao botão', async () => {
    let rejeitar: (erro: Error) => void = () => undefined
    vi.mocked(api.listarSessoes)
      .mockRejectedValueOnce(new Error('boom'))
      .mockImplementationOnce(
        () =>
          new Promise((_, reject) => {
            rejeitar = reject
          }),
      )
    const user = userEvent.setup()
    renderizar()

    const botao = await screen.findByRole('button', { name: 'Tentar de novo' })
    await user.click(botao)

    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível carregar as sessões.')
    expect(botao).toHaveAttribute('aria-disabled', 'true')
    expect(botao).toHaveAttribute('aria-busy', 'true')
    expect(botao).not.toBeDisabled()
    expect(screen.getByRole('status')).toHaveTextContent('Carregando sessões…')
    rejeitar(new Error('ainda falhou'))
    await waitFor(() => expect(botao).not.toHaveAttribute('aria-disabled', 'true'))
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toHaveFocus()
    expect(document.activeElement).not.toBe(document.body)
  })

  it('nova tentativa com sucesso leva o foco ao título', async () => {
    let resolver: (lista: typeof ATUAL[]) => void = () => undefined
    vi.mocked(api.listarSessoes)
      .mockRejectedValueOnce(new Error('boom'))
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            resolver = resolve
          }),
      )
    const user = userEvent.setup()
    renderizar()

    const botao = await screen.findByRole('button', { name: 'Tentar de novo' })
    await user.click(botao)
    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível carregar as sessões.')
    expect(botao).toHaveAttribute('aria-busy', 'true')
    expect(screen.getByRole('status')).toHaveTextContent('Carregando sessões…')
    resolver([ATUAL])
    expect(await screen.findByText('Este dispositivo')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Sessões ativas' })).toHaveFocus())
    expect(document.activeElement).not.toBe(document.body)
  })

  it('nova tentativa não rouba o foco de outro campo nem apaga o que foi digitado', async () => {
    let resolver: (lista: typeof ATUAL[]) => void = () => undefined
    vi.mocked(api.listarSessoes)
      .mockRejectedValueOnce(new Error('boom'))
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            resolver = resolve
          }),
      )
    const user = userEvent.setup()
    render(
      <ToastProvider>
        <MemoryRouter>
          <label>
            Senha atual
            <input aria-label="Senha atual" />
          </label>
          <SessoesAtivas />
        </MemoryRouter>
      </ToastProvider>,
    )

    const botao = await screen.findByRole('button', { name: 'Tentar de novo' })
    await user.click(botao)
    const senha = screen.getByLabelText('Senha atual')
    await user.click(senha)
    await user.type(senha, 'Segredo1!')
    expect(senha).toHaveFocus()
    resolver([ATUAL])
    expect(await screen.findByText('Este dispositivo')).toBeInTheDocument()
    expect(senha).toHaveFocus()
    expect(senha).toHaveValue('Segredo1!')
    expect(document.activeElement).toBe(senha)
  })

  it('encerrar a última sessão leva o foco ao título mesmo com foco em outro campo', async () => {
    let liberarLista: (lista: typeof ATUAL[]) => void = () => undefined
    vi.mocked(api.listarSessoes)
      .mockResolvedValueOnce([ATUAL, OUTRA])
      .mockResolvedValueOnce([ATUAL, OUTRA])
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            liberarLista = resolve
          }),
      )
    vi.mocked(api.encerrarSessao).mockResolvedValue(undefined)
    const user = userEvent.setup()
    render(
      <ToastProvider>
        <MemoryRouter>
          <label>
            Senha atual
            <input aria-label="Senha atual" />
          </label>
          <SessoesAtivas />
        </MemoryRouter>
      </ToastProvider>,
    )

    await user.click(await screen.findByRole('button', { name: 'Encerrar sessão em App Android' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Encerrar sessão' }))
    const senha = screen.getByLabelText('Senha atual')
    await user.click(senha)
    liberarLista([ATUAL])
    expect(await screen.findByText('Sessão encerrada.')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Sessões ativas' })).toHaveFocus())
    expect(senha).not.toHaveFocus()
  })

  it('encerrar todas leva o foco ao título mesmo com foco em outro campo', async () => {
    let liberarLista: (lista: typeof ATUAL[]) => void = () => undefined
    vi.mocked(api.listarSessoes)
      .mockResolvedValueOnce([ATUAL, OUTRA])
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            liberarLista = resolve
          }),
      )
    vi.mocked(api.encerrarOutrasSessoes).mockResolvedValue(undefined)
    const user = userEvent.setup()
    render(
      <ToastProvider>
        <MemoryRouter>
          <label>
            Senha atual
            <input aria-label="Senha atual" />
          </label>
          <SessoesAtivas />
        </MemoryRouter>
      </ToastProvider>,
    )

    await user.click(await screen.findByRole('button', { name: 'Encerrar todas as outras' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Encerrar todas as outras' }))
    const senha = screen.getByLabelText('Senha atual')
    await user.click(senha)
    liberarLista([ATUAL])
    expect(await screen.findByText('As outras sessões foram encerradas.')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Sessões ativas' })).toHaveFocus())
    expect(senha).not.toHaveFocus()
  })

  it('encerrar todas pede confirmação com o aviso dos agentes MCP', async () => {
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL, OUTRA])
    vi.mocked(api.encerrarOutrasSessoes).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderizar()

    await user.click(await screen.findByRole('button', { name: 'Encerrar todas as outras' }))
    const dialogo = await screen.findByRole('dialog')
    expect(dialogo).toHaveTextContent(/agentes MCP conectados não são afetados/i)
    expect(within(dialogo).getByRole('link', { name: 'Gerenciar agentes MCP' })).toHaveAttribute(
      'href',
      '/perfil/integracoes/mcp',
    )
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL])
    await user.click(within(dialogo).getByRole('button', { name: 'Encerrar todas as outras' }))
    expect(await screen.findByText('As outras sessões foram encerradas.')).toBeInTheDocument()
  })

  it('erro ao encerrar todas devolve o foco ao botão', async () => {
    vi.mocked(api.listarSessoes).mockResolvedValue([ATUAL, OUTRA])
    vi.mocked(api.encerrarOutrasSessoes).mockRejectedValue(new Error('falhou'))
    const user = userEvent.setup()
    renderizar()

    const botao = await screen.findByRole('button', { name: 'Encerrar todas as outras' })
    await user.click(botao)
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Encerrar todas as outras' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível encerrar as outras sessões. Tente novamente.',
    )
    await waitFor(() => expect(botao).toHaveFocus())
    expect(document.activeElement).not.toBe(document.body)
  })
})
