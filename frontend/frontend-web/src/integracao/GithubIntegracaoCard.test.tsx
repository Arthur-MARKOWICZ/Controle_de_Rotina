import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { GithubIntegracaoCard } from './GithubIntegracaoCard'
import * as api from './integracaoGithubApi'
import * as navegacao from './navegacaoExterna'

vi.mock('./integracaoGithubApi')
vi.mock('./navegacaoExterna')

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
  })

  it('conectado mostra a conta, link para sugestões e Desconectar', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(CONECTADO)

    renderCard()

    expect(await screen.findByText('fulano')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /ver sugestões/i })).toHaveAttribute('href', '/sugestoes')
    expect(screen.getByRole('button', { name: 'Desconectar' })).toBeEnabled()
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
  })

  it('conectar leva o navegador à URL de instalação', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlInstalacaoGithub).mockResolvedValue('https://github.com/apps/x/installations/new?state=abc')

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Conectar' }))

    await waitFor(() =>
      expect(navegacao.irParaUrlExterna).toHaveBeenCalledWith('https://github.com/apps/x/installations/new?state=abc'),
    )
  })

  it('clique duplo em conectar faz um único pedido', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlInstalacaoGithub).mockReturnValue(new Promise(() => {}))

    renderCard()
    const botao = await screen.findByRole('button', { name: 'Conectar' })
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

    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
    expect(api.desconectarGithub).toHaveBeenCalledTimes(1)
    expect(screen.queryByText('fulano')).not.toBeInTheDocument()
  })

  it('integração indisponível não mostra botões', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue({ ...DESCONECTADO, disponivel: false })

    renderCard()

    expect(await screen.findByText(/não está disponível/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Desconectar' })).not.toBeInTheDocument()
  })

  it('falha ao carregar mostra erro e tenta de novo', async () => {
    vi.mocked(api.buscarStatusGithub)
      .mockRejectedValueOnce(new ApiError(500, 'Resposta inválida da API (não é JSON).'))
      .mockResolvedValueOnce(DESCONECTADO)

    renderCard()

    expect(await screen.findByRole('alert')).toHaveTextContent('Resposta inválida da API (não é JSON).')
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
  })

  it('503 ao conectar mostra a mensagem e não sai da página', async () => {
    vi.mocked(api.buscarStatusGithub).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlInstalacaoGithub).mockRejectedValue(
      new ApiError(503, 'A integração com o GitHub não está configurada neste servidor.', 'Integração com GitHub indisponível'),
    )

    renderCard()
    fireEvent.click(await screen.findByRole('button', { name: 'Conectar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('não está configurada neste servidor')
    expect(navegacao.irParaUrlExterna).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Conectar' })).toBeEnabled()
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
})
