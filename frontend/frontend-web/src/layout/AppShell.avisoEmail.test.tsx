import { act, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as apiClient from '../auth/session/apiClient'
import { ThemeProvider } from '../theme/ThemeProvider'
import { AppShell } from './AppShell'

vi.mock('../auth/session/AuthContext', () => ({ useAuth: () => ({ logout: vi.fn() }) }))

vi.mock('../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../auth/session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

function contaCom(emailVerificado: boolean) {
  vi.mocked(apiClient.apiFetch).mockImplementation(async (url) =>
    url === '/me'
      ? new Response(
          JSON.stringify({
            id: '1',
            nome: 'Ana',
            email: 'ana@email.com',
            xpTotal: 0,
            nivel: 1,
            xpNoNivel: 0,
            xpParaProximoNivel: 10,
            resumoEmail: false,
            emailVerificado,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        )
      : new Response(null, { status: 404 }),
  )
}

function renderizar() {
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={['/tarefas']}>
        <Routes>
          <Route element={<AppShell />}>
            <Route path="/tarefas" element={<button type="button">ação da tela</button>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  )
}

describe('AppShell: aviso de e-mail não confirmado', () => {
  beforeEach(() => {
    sessionStorage.clear()
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('mostra o aviso nas telas autenticadas sem bloquear a tela', async () => {
    contaCom(false)
    renderizar()

    expect(await screen.findByRole('button', { name: /reenviar/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'ação da tela' })).toBeEnabled()
  })

  it('não mostra o aviso com o e-mail confirmado', async () => {
    contaCom(true)
    renderizar()

    await waitFor(() => expect(apiClient.apiFetch).toHaveBeenCalledWith('/me'))
    await act(async () => {})

    expect(screen.queryByRole('button', { name: /reenviar/i })).not.toBeInTheDocument()
  })
})
