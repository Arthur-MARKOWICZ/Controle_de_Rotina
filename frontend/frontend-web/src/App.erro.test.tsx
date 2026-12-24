import { render, screen } from '@testing-library/react'
import type { ReactNode } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import App from './App'

const quebrar = vi.hoisted(() => ({ shell: false, login: false, provider: false }))

vi.mock('./layout/AppShell', () => ({
  AppShell: () => {
    if (quebrar.shell) throw new Error('shell')
    return <p>shell</p>
  },
}))
vi.mock('./auth/pages/LoginPage', () => ({
  LoginPage: () => {
    if (quebrar.login) throw new Error('login')
    return <p>login</p>
  },
}))
vi.mock('./auth/components/ProtectedRoute', () => ({
  ProtectedRoute: ({ children }: { children: ReactNode }) => children,
}))
vi.mock('./auth/session/AuthContext', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./auth/session/AuthContext')>()),
  AuthProvider: ({ children }: { children: ReactNode }) => {
    if (quebrar.provider) throw new Error('provider')
    return children
  },
}))

function abrir(caminho: string) {
  window.history.pushState({}, '', caminho)
  render(<App />)
}

function esperarAlerta() {
  expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível carregar esta tela.')
  expect(screen.getByRole('button', { name: 'Recarregar' })).toBeInTheDocument()
  expect(screen.queryByText(/Unexpected Application Error/i)).not.toBeInTheDocument()
}

describe('App: último recurso na raiz', () => {
  beforeEach(() => {
    Object.assign(quebrar, { shell: false, login: false, provider: false })
    vi.spyOn(console, 'error').mockImplementation(() => undefined)
  })
  afterEach(() => {
    vi.restoreAllMocks()
    window.history.pushState({}, '', '/')
  })

  it('deveAbrirOAppSemAlertaQuandoNadaQuebra', () => {
    abrir('/tarefas')

    expect(screen.getByText('shell')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('deveExibirOAlertaQuandoOShellQuebrar', () => {
    quebrar.shell = true

    abrir('/tarefas')

    esperarAlerta()
  })

  it('deveExibirOAlertaQuandoOLoginQuebrar', () => {
    quebrar.login = true

    abrir('/login')

    esperarAlerta()
  })

  it('deveExibirOAlertaQuandoUmProviderQuebrar', () => {
    quebrar.provider = true

    abrir('/login')

    esperarAlerta()
    expect(screen.queryByText('login')).not.toBeInTheDocument()
  })
})
