import { render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { GoogleRetornoPage } from './GoogleRetornoPage'
import * as api from './integracaoGoogleApi'

vi.mock('./integracaoGoogleApi')

function Destino() {
  const location = useLocation()
  return <p>integracoes {JSON.stringify(location.state)}</p>
}

function renderizar(url: string) {
  return render(
    <StrictMode>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/perfil/integracoes/google/retorno" element={<GoogleRetornoPage />} />
          <Route path="/perfil/integracoes" element={<Destino />} />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

const RETORNO = '/perfil/integracoes/google/retorno?code=abc&state=xyz'

function verificaLinkVoltar() {
  expect(screen.getByRole('link', { name: 'Voltar às integrações' })).toHaveAttribute('href', '/perfil/integracoes')
}

describe('GoogleRetornoPage', () => {
  beforeEach(() => {
    vi.mocked(api.confirmarConexaoGoogle).mockReset()
  })

  it('confirma uma vez e volta às integrações avisando que conectou', async () => {
    vi.mocked(api.confirmarConexaoGoogle).mockResolvedValue({
      disponivel: true,
      conectado: true,
      situacao: 'ATIVA',
      conectadoEm: null, permissaoAgenda: false, janelaOcupacao: null,
    })

    renderizar(RETORNO)

    expect(await screen.findByText(/integracoes .*"googleConectado":true/)).toBeInTheDocument()
    expect(api.confirmarConexaoGoogle).toHaveBeenCalledTimes(1)
    expect(api.confirmarConexaoGoogle).toHaveBeenCalledWith('abc', 'xyz')
  })

  it('no StrictMode confirma uma única vez', async () => {
    vi.mocked(api.confirmarConexaoGoogle).mockReturnValue(new Promise(() => {}))

    renderizar(RETORNO)

    await waitFor(() => expect(api.confirmarConexaoGoogle).toHaveBeenCalledTimes(1))
    expect(screen.getByRole('status')).toHaveTextContent('Concluindo a conexão')
  })

  it('error=access_denied não chama a API e diz que não autorizou', () => {
    renderizar('/perfil/integracoes/google/retorno?error=access_denied&state=xyz')

    expect(screen.getByRole('alert')).toHaveTextContent('não autorizou')
    expect(api.confirmarConexaoGoogle).not.toHaveBeenCalled()
    verificaLinkVoltar()
  })

  it('sem code não chama a API e mostra retorno inválido', () => {
    renderizar('/perfil/integracoes/google/retorno?state=xyz')

    expect(screen.getByRole('alert')).toHaveTextContent('Retorno inválido')
    expect(api.confirmarConexaoGoogle).not.toHaveBeenCalled()
    verificaLinkVoltar()
  })

  it('400 State inválido mostra a mensagem da API e o link para voltar', async () => {
    vi.mocked(api.confirmarConexaoGoogle).mockRejectedValue(
      new ApiError(400, 'O link de conexão é inválido ou expirou.', 'State inválido'),
    )

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('O link de conexão é inválido ou expirou.')
    verificaLinkVoltar()
  })

  it('409 mostra que já existe conexão', async () => {
    vi.mocked(api.confirmarConexaoGoogle).mockRejectedValue(new ApiError(409, 'Conflito', 'Google já conectado'))

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('Já existe uma conexão com o Google.')
    verificaLinkVoltar()
  })

  it('502 mostra Google indisponível', async () => {
    vi.mocked(api.confirmarConexaoGoogle).mockRejectedValue(new ApiError(502, 'Google indisponível', 'Google indisponível'))

    renderizar(RETORNO)

    expect(await screen.findByRole('alert')).toHaveTextContent('Google indisponível')
    verificaLinkVoltar()
  })
})
