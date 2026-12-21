import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from '../api/authApi'
import { AuthProvider, useAuth } from '../session/AuthContext'
import { clearAccessToken, setAccessToken } from '../session/tokenStore'
import { ProtectedRoute } from './ProtectedRoute'

function Login() {
  const state = useLocation().state as { from?: string } | null
  return <p>login from={state?.from ?? 'nenhum'}</p>
}

function renderizar(url: string) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/mcp/autorizar" element={<ProtectedRoute><p>Autorizar</p></ProtectedRoute>} />
          <Route path="/tarefas" element={<ProtectedRoute><p>Tarefas</p></ProtectedRoute>} />
          <Route path="/login" element={<Login />} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  )
}

vi.mock('../api/authApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../api/authApi')>()),
  logout: vi.fn(),
}))

function Sair() {
  const { logout } = useAuth()
  return <button onClick={() => void logout()}>Sair</button>
}

describe('ProtectedRoute: preserva o destino ao mandar para o login', () => {
  beforeEach(() => {
    setAccessToken('')
    clearAccessToken()
  })

  it('deslogado em /mcp/autorizar?codigo=...: leva ao login guardando caminho e ?codigo=', () => {
    renderizar('/mcp/autorizar?codigo=WDJB-MJHT')

    expect(screen.getByText('login from=/mcp/autorizar?codigo=WDJB-MJHT')).toBeInTheDocument()
  })

  it('deslogado sem query: guarda só o caminho', () => {
    renderizar('/tarefas')

    expect(screen.getByText('login from=/tarefas')).toBeInTheDocument()
  })

  it('logado: renderiza o conteúdo e não vai ao login', () => {
    setAccessToken('jwt-ok')
    renderizar('/mcp/autorizar?codigo=WDJB-MJHT')

    expect(screen.getByText('Autorizar')).toBeInTheDocument()
    expect(screen.queryByText(/^login from/)).not.toBeInTheDocument()
  })

  it('não guarda hash nem outro domínio', () => {
    renderizar('/mcp/autorizar?codigo=X')

    expect(screen.getByText(/^login from=\//)).toBeInTheDocument()
    expect(screen.queryByText(/http/)).not.toBeInTheDocument()
  })

  it('sessão expirada no meio do uso (token limpo sem logout): preserva a rota para voltar depois', async () => {
    setAccessToken('jwt-ok')
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/tarefas']}>
          <Routes>
            <Route path="/tarefas" element={<ProtectedRoute><p>Tarefas</p></ProtectedRoute>} />
            <Route path="/login" element={<Login />} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    )
    expect(screen.getByText('Tarefas')).toBeInTheDocument()

    clearAccessToken()

    expect(await screen.findByText('login from=/tarefas')).toBeInTheDocument()
  })

  it('logout explícito: vai ao login sem destino de retorno', async () => {
    vi.mocked(authApi.logout).mockResolvedValue(undefined)
    setAccessToken('jwt-ok')
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/mcp/autorizar?codigo=WDJB-MJHT']}>
          <Routes>
            <Route path="/mcp/autorizar" element={<ProtectedRoute><Sair /></ProtectedRoute>} />
            <Route path="/login" element={<Login />} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Sair' }))

    expect(await screen.findByText('login from=nenhum')).toBeInTheDocument()
  })

  it('logout explícito com a API fora do ar: ainda sem destino de retorno', async () => {
    vi.mocked(authApi.logout).mockRejectedValue(new Error('rede'))
    setAccessToken('jwt-ok')
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/tarefas']}>
          <Routes>
            <Route path="/tarefas" element={<ProtectedRoute><Sair /></ProtectedRoute>} />
            <Route path="/login" element={<Login />} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Sair' }))

    await waitFor(() => expect(screen.getByText('login from=nenhum')).toBeInTheDocument())
  })
})
