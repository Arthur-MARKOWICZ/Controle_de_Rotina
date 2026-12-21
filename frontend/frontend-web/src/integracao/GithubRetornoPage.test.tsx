import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { GithubRetornoPage } from './GithubRetornoPage'
import * as api from './integracaoGithubApi'
import * as navegacao from './navegacaoExterna'

vi.mock('./integracaoGithubApi')
vi.mock('./navegacaoExterna')

function Destino() {
  const location = useLocation()
  return <p>integracoes {JSON.stringify(location.state)}</p>
}

function renderizar(url: string) {
  return render(
    <StrictMode>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/perfil/integracoes/github/retorno" element={<GithubRetornoPage />} />
          <Route path="/perfil/integracoes" element={<Destino />} />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

const RETORNO = '/perfil/integracoes/github/retorno?installation_id=123&setup_action=install&state=abc'

describe('GithubRetornoPage', () => {
  beforeEach(() => {
    vi.mocked(api.confirmarInstalacaoGithub).mockReset()
    vi.mocked(api.pedirUrlInstalacaoGithub).mockReset()
    vi.mocked(navegacao.irParaUrlExterna).mockReset()
  })

  it('confirma e volta às integrações avisando que conectou', async () => {
    vi.mocked(api.confirmarInstalacaoGithub).mockResolvedValue({
      disponivel: true,
      conectado: true,
      conta: 'fulano',
      conectadoEm: null,
    })

    renderizar(RETORNO)

    expect(await screen.findByText(/integracoes .*"conectado":true/)).toBeInTheDocument()
    expect(api.confirmarInstalacaoGithub).toHaveBeenCalledWith(123, 'abc')
  })

  it('no StrictMode confirma uma única vez', async () => {
    vi.mocked(api.confirmarInstalacaoGithub).mockReturnValue(new Promise(() => {}))

    renderizar(RETORNO)

    await waitFor(() => expect(api.confirmarInstalacaoGithub).toHaveBeenCalledTimes(1))
    expect(screen.getByRole('status')).toHaveTextContent('Concluindo a conexão')
  })

  it('sem installation_id ou sem state não chama a API', () => {
    renderizar('/perfil/integracoes/github/retorno?state=abc')

    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível concluir a conexão com o GitHub.')
    expect(api.confirmarInstalacaoGithub).not.toHaveBeenCalled()
  })

  it('installation_id não numérico não chama a API', () => {
    renderizar('/perfil/integracoes/github/retorno?installation_id=abc&state=xyz')

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(api.confirmarInstalacaoGithub).not.toHaveBeenCalled()
  })

  it('volta do GitHub com setup_action=update e sem state: vai às integrações sem chamar a API', async () => {
    renderizar('/perfil/integracoes/github/retorno?installation_id=123&setup_action=update')

    expect(await screen.findByText(/integracoes .*"atualizado":true/)).toBeInTheDocument()
    expect(api.confirmarInstalacaoGithub).not.toHaveBeenCalled()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('setup_action=update com installation_id inválido continua mostrando o erro', () => {
    renderizar('/perfil/integracoes/github/retorno?installation_id=abc&setup_action=update')

    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível concluir a conexão com o GitHub.')
    expect(api.confirmarInstalacaoGithub).not.toHaveBeenCalled()
  })

  it('sem setup_action=update e sem state continua sendo erro', () => {
    renderizar('/perfil/integracoes/github/retorno?installation_id=123&setup_action=install')

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(api.confirmarInstalacaoGithub).not.toHaveBeenCalled()
  })

  it('setup_action=update com state ainda confirma a instalação', async () => {
    vi.mocked(api.confirmarInstalacaoGithub).mockResolvedValue({
      disponivel: true,
      conectado: true,
      conta: 'fulano',
      conectadoEm: null,
    })

    renderizar('/perfil/integracoes/github/retorno?installation_id=123&setup_action=update&state=abc')

    expect(await screen.findByText(/integracoes .*"conectado":true/)).toBeInTheDocument()
    expect(api.confirmarInstalacaoGithub).toHaveBeenCalledWith(123, 'abc')
  })

  it('state expirado mostra link expirado e oferece conectar de novo', async () => {
    vi.mocked(api.confirmarInstalacaoGithub).mockRejectedValue(
      new ApiError(400, 'O link de conexão é inválido ou expirou.', 'State inválido'),
    )
    vi.mocked(api.pedirUrlInstalacaoGithub).mockResolvedValue('https://github.com/apps/x/installations/new?state=novo')

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('O link de conexão expirou')
    fireEvent.click(screen.getByRole('button', { name: 'Conectar de novo' }))
    await waitFor(() =>
      expect(navegacao.irParaUrlExterna).toHaveBeenCalledWith('https://github.com/apps/x/installations/new?state=novo'),
    )
  })

  it('409 mostra que a instalação é de outro usuário, sem conectar de novo', async () => {
    vi.mocked(api.confirmarInstalacaoGithub).mockRejectedValue(
      new ApiError(409, 'Esta instalação do GitHub já está ligada a outro usuário.', 'Instalação já conectada'),
    )

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('já está ligada a outro usuário')
    expect(screen.queryByRole('button', { name: 'Conectar de novo' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voltar às integrações' })).toHaveAttribute('href', '/perfil/integracoes')
  })

  it('502 mostra GitHub indisponível', async () => {
    vi.mocked(api.confirmarInstalacaoGithub).mockRejectedValue(
      new ApiError(502, 'Não foi possível falar com o GitHub agora. Tente novamente em instantes.', 'GitHub indisponível'),
    )

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível falar com o GitHub agora')
  })
})
