import { render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { SlackRetornoPage } from './SlackRetornoPage'
import * as api from './integracaoSlackApi'

vi.mock('./integracaoSlackApi')

function Destino() {
  const location = useLocation()
  return <p>integracoes {JSON.stringify(location.state)}</p>
}

function renderizar(url: string) {
  return render(
    <StrictMode>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/perfil/integracoes/slack/retorno" element={<SlackRetornoPage />} />
          <Route path="/perfil/integracoes" element={<Destino />} />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

const RETORNO = '/perfil/integracoes/slack/retorno?code=abc&state=xyz'

function verificaLinkVoltar() {
  expect(screen.getByRole('link', { name: 'Voltar às integrações' })).toHaveAttribute('href', '/perfil/integracoes')
}

describe('SlackRetornoPage', () => {
  beforeEach(() => {
    vi.mocked(api.confirmarConexaoSlack).mockReset()
  })

  it('confirma uma vez e volta às integrações avisando que conectou', async () => {
    vi.mocked(api.confirmarConexaoSlack).mockResolvedValue({
      disponivel: true,
      conectado: true,
      situacao: 'ATIVA',
      canal: null,
      erroEnvio: null,
      conectadoEm: null,
    })

    renderizar(RETORNO)

    expect(await screen.findByText(/integracoes .*"slackConectado":true/)).toBeInTheDocument()
    expect(api.confirmarConexaoSlack).toHaveBeenCalledTimes(1)
    expect(api.confirmarConexaoSlack).toHaveBeenCalledWith('abc', 'xyz')
  })

  it('no StrictMode confirma uma única vez', async () => {
    vi.mocked(api.confirmarConexaoSlack).mockReturnValue(new Promise(() => {}))

    renderizar(RETORNO)

    await waitFor(() => expect(api.confirmarConexaoSlack).toHaveBeenCalledTimes(1))
    expect(screen.getByRole('status')).toHaveTextContent('Concluindo a conexão')
  })

  it('error=access_denied não chama a API e diz que não autorizou', () => {
    renderizar('/perfil/integracoes/slack/retorno?error=access_denied&state=xyz')

    expect(screen.getByRole('alert')).toHaveTextContent('não autorizou')
    expect(api.confirmarConexaoSlack).not.toHaveBeenCalled()
    verificaLinkVoltar()
  })

  it('sem code não chama a API e mostra retorno inválido', () => {
    renderizar('/perfil/integracoes/slack/retorno?state=xyz')

    expect(screen.getByRole('alert')).toHaveTextContent('Retorno inválido')
    expect(api.confirmarConexaoSlack).not.toHaveBeenCalled()
    verificaLinkVoltar()
  })

  it('400 State inválido mostra a mensagem da API e o link para voltar', async () => {
    vi.mocked(api.confirmarConexaoSlack).mockRejectedValue(
      new ApiError(400, 'O link de conexão é inválido ou expirou.', 'State inválido'),
    )

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('O link de conexão é inválido ou expirou.')
    verificaLinkVoltar()
  })

  it('409 mostra que já existe conexão', async () => {
    vi.mocked(api.confirmarConexaoSlack).mockRejectedValue(new ApiError(409, 'Conflito', 'Slack já conectado'))

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('Já existe uma conexão com o Slack.')
    verificaLinkVoltar()
  })

  it('502 mostra Slack indisponível', async () => {
    vi.mocked(api.confirmarConexaoSlack).mockRejectedValue(new ApiError(502, 'Slack indisponível', 'Slack indisponível'))

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('Slack indisponível')
    verificaLinkVoltar()
  })
})
