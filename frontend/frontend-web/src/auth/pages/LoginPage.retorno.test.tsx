import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from '../api/authApi'
import { AuthProvider } from '../session/AuthContext'
import { clearAccessToken } from '../session/tokenStore'
import { LoginPage } from './LoginPage'

vi.mock('../api/authApi', () => ({
  login: vi.fn(),
  logout: vi.fn(),
  ApiError: class ApiError extends Error {
    status: number
    constructor(status: number, message: string) {
      super(message)
      this.status = status
    }
  },
}))

function renderizar(state?: unknown) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[{ pathname: '/login', state }]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/tarefas" element={<p>Home autenticada</p>} />
          <Route path="/mcp/autorizar" element={<p>Tela de autorização</p>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  )
}

async function entrar() {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText(/^email$/i), 'ana@email.com')
  await user.type(screen.getByLabelText(/^senha$/i), 'Senha@123')
  await user.click(screen.getByRole('button', { name: /entrar/i }))
}

describe('LoginPage: volta ao destino original', () => {
  beforeEach(() => {
    clearAccessToken()
    vi.mocked(authApi.login).mockReset().mockResolvedValue({ accessToken: 'jwt' })
  })

  it('com state.from interno, volta para ele depois de entrar', async () => {
    renderizar({ from: '/mcp/autorizar?codigo=WDJB-MJHT' })

    await entrar()

    expect(await screen.findByText('Tela de autorização')).toBeInTheDocument()
  })

  it('sem state.from, vai para /tarefas', async () => {
    renderizar()

    await entrar()

    expect(await screen.findByText('Home autenticada')).toBeInTheDocument()
  })

  it.each(['https://evil.example.com/x', '//evil.example.com', 'javascript:alert(1)'])(
    'state.from externo (%s) é ignorado e vai para /tarefas',
    async (from) => {
      renderizar({ from })

      await entrar()

      expect(await screen.findByText('Home autenticada')).toBeInTheDocument()
    },
  )

  it('credenciais inválidas: continua no login e não navega', async () => {
    vi.mocked(authApi.login).mockRejectedValue(new authApi.ApiError(401, 'Credenciais inválidas.'))
    renderizar({ from: '/mcp/autorizar?codigo=WDJB-MJHT' })

    await entrar()

    await waitFor(() => expect(screen.queryByText('Tela de autorização')).not.toBeInTheDocument())
    expect(screen.getByRole('button', { name: /entrar/i })).toBeInTheDocument()
  })

  it('state.from não-string é ignorado', async () => {
    renderizar({ from: 42 })

    await entrar()

    expect(await screen.findByText('Home autenticada')).toBeInTheDocument()
  })
})
