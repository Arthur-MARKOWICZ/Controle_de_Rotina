import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from '../api/authApi'
import { RedefinirSenhaPage } from './RedefinirSenhaPage'

vi.mock('../api/authApi', () => ({
  redefinirSenha: vi.fn(),
  ApiError: class ApiError extends Error {
    status: number
    title?: string
    constructor(status: number, message: string, title?: string) {
      super(message)
      this.status = status
      this.title = title
    }
  },
}))

const SENHA = 'Nova@12345'

function LoginFalso() {
  const state = useLocation().state as { senhaRedefinida?: boolean } | null
  return <p>Login (redefinida: {String(state?.senhaRedefinida)})</p>
}

function renderPagina(hash = '#token=tok-abc') {
  window.history.replaceState(null, '', `/redefinir-senha${hash}`)
  return render(
    <MemoryRouter initialEntries={['/redefinir-senha']}>
      <Routes>
        <Route path="/redefinir-senha" element={<RedefinirSenhaPage />} />
        <Route path="/esqueci-senha" element={<p>Tela esqueci</p>} />
        <Route path="/login" element={<LoginFalso />} />
      </Routes>
    </MemoryRouter>,
  )
}

async function preencher(senha: string, confirmacao: string) {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText(/^nova senha$/i), senha)
  await user.type(screen.getByLabelText(/confirmar senha/i), confirmacao)
  await user.click(screen.getByRole('button', { name: /redefinir senha/i }))
  return user
}

describe('RedefinirSenhaPage', () => {
  beforeEach(() => {
    vi.mocked(authApi.redefinirSenha).mockReset()
  })

  afterEach(() => {
    window.history.replaceState(null, '', '/')
  })

  it('redefine com o token do fragmento e vai ao login com a mensagem de sucesso', async () => {
    vi.mocked(authApi.redefinirSenha).mockResolvedValue(undefined)
    renderPagina()

    await preencher(SENHA, SENHA)

    expect(authApi.redefinirSenha).toHaveBeenCalledWith('tok-abc', SENHA)
    expect(await screen.findByText('Login (redefinida: true)')).toBeInTheDocument()
  })

  it('remove o token da barra de endereço sem recarregar', () => {
    renderPagina('#token=tok-abc')

    expect(window.location.href).not.toContain('tok-abc')
    expect(window.location.hash).toBe('')
    expect(window.location.pathname).toBe('/redefinir-senha')
  })

  it('sem fragmento mostra o aviso, o botão para pedir novo link e não faz requisição', async () => {
    const user = userEvent.setup()
    renderPagina('')

    expect(screen.getByRole('alert')).toHaveTextContent(/inválido ou expirou/i)
    expect(authApi.redefinirSenha).not.toHaveBeenCalled()
    await user.click(screen.getByRole('link', { name: /pedir novo link/i }))
    expect(screen.getByText('Tela esqueci')).toBeInTheDocument()
  })

  it('fragmento com token vazio ou outro parâmetro cai no aviso de link inválido', () => {
    renderPagina('#token=')
    expect(screen.getByRole('link', { name: /pedir novo link/i })).toBeInTheDocument()
  })

  it('400 de token expirado mostra o aviso com "Pedir novo link"', async () => {
    vi.mocked(authApi.redefinirSenha).mockRejectedValue(
      new authApi.ApiError(400, 'x', 'Link inválido ou expirado'),
    )
    renderPagina()

    await preencher(SENHA, SENHA)

    expect(await screen.findByRole('alert')).toHaveTextContent(/inválido ou expirou/i)
    expect(screen.getByRole('link', { name: /pedir novo link/i })).toBeInTheDocument()
  })

  it('400 de validação (Dados inválidos) mostra o erro no campo e mantém o formulário', async () => {
    vi.mocked(authApi.redefinirSenha).mockRejectedValue(
      new authApi.ApiError(400, 'senha fraca', 'Dados inválidos'),
    )
    renderPagina()

    await preencher(SENHA, SENHA)

    expect(await screen.findByText('senha fraca')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /pedir novo link/i })).not.toBeInTheDocument()
  })

  it('confirmação diferente mostra o erro no campo e não faz requisição', async () => {
    renderPagina()

    await preencher(SENHA, 'Outra@12345')

    expect(screen.getByText(/as senhas não conferem/i)).toBeInTheDocument()
    expect(authApi.redefinirSenha).not.toHaveBeenCalled()
  })

  it('senha fraca mostra o erro no campo e não faz requisição', async () => {
    renderPagina()

    await preencher('fraca', 'fraca')

    expect(screen.getByText(/use uma senha forte/i)).toBeInTheDocument()
    expect(authApi.redefinirSenha).not.toHaveBeenCalled()
  })

  it('falha de rede mostra mensagem genérica e mantém o formulário editável para nova tentativa', async () => {
    vi.mocked(authApi.redefinirSenha)
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValueOnce(undefined)
    renderPagina()

    const user = await preencher(SENHA, SENHA)
    expect(await screen.findByRole('alert')).toHaveTextContent(/não foi possível redefinir/i)
    expect(screen.getByLabelText(/^nova senha$/i)).toBeEnabled()

    await user.click(screen.getByRole('button', { name: /redefinir senha/i }))
    expect(authApi.redefinirSenha).toHaveBeenLastCalledWith('tok-abc', SENHA)
    expect(await screen.findByText('Login (redefinida: true)')).toBeInTheDocument()
  })

  it('429 mostra o alerta de muitas tentativas', async () => {
    vi.mocked(authApi.redefinirSenha).mockRejectedValue(new authApi.ApiError(429, 'x'))
    renderPagina()

    await preencher(SENHA, SENHA)

    expect(await screen.findByRole('alert')).toHaveTextContent(/muitas tentativas/i)
  })

  it('exibe o checklist de senha forte', () => {
    renderPagina()

    expect(screen.getByLabelText(/requisitos da senha/i)).toBeInTheDocument()
  })
})
