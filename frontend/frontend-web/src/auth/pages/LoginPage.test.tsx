import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from '../api/authApi'
import { AuthProvider } from '../session/AuthContext'
import {
  clearAccessToken,
  encerrarSessaoContaExcluida,
  getAccessToken,
  limparAvisoContaExcluida,
  temAvisoContaExcluida,
} from '../session/tokenStore'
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

function renderLogin() {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/tarefas" element={<p>Home autenticada</p>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  )
}

describe('LoginPage', () => {
  beforeEach(() => {
    clearAccessToken()
    vi.mocked(authApi.login).mockReset()
  })

  it('rodapé público inclui Ajuda, Privacidade e Termos de uso', () => {
    renderLogin()
    expect(screen.getByRole('link', { name: 'Ajuda' })).toHaveAttribute('href', '/ajuda')
    expect(screen.getByRole('link', { name: 'Privacidade' })).toHaveAttribute('href', '/privacidade')
    expect(screen.getByRole('link', { name: 'Termos de uso' })).toHaveAttribute('href', '/termos')
  })

  it('mostra o link "Baixar app Android" apontando para o APK do último release', () => {
    renderLogin()
    expect(screen.getByRole('link', { name: 'Baixar app Android' })).toHaveAttribute(
      'href',
      'https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina/releases/latest/download/rotina.apk',
    )
  })

  it('exibe marca e proposta de valor na tela pública', () => {
    renderLogin()
    expect(screen.getByText('Rotina')).toBeInTheDocument()
    expect(
      screen.getByText('Diga o que precisa fazer; o plano do dia sai pronto.'),
    ).toBeInTheDocument()
    expect(document.querySelector('main.auth-page')).toBeInTheDocument()
  })

  it('mostra erro genérico quando as credenciais são inválidas', async () => {
    vi.mocked(authApi.login).mockRejectedValue(new authApi.ApiError(401, 'Credenciais inválidas.'))
    const user = userEvent.setup()
    renderLogin()

    await user.type(screen.getByLabelText(/^email$/i), 'ana@email.com')
    await user.type(screen.getByLabelText(/^senha$/i), 'Senha@123')
    await user.click(screen.getByRole('button', { name: /entrar/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/credenciais inválidas/i)
    expect(getAccessToken()).toBeNull()
  })

  it('T5: erro de credencial foca o primeiro campo inválido; inputs têm autocomplete corretos', async () => {
    vi.mocked(authApi.login).mockRejectedValue(new authApi.ApiError(401, 'Credenciais inválidas.'))
    const user = userEvent.setup()
    renderLogin()

    const email = screen.getByLabelText(/^email$/i)
    const senha = screen.getByLabelText(/^senha$/i)
    expect(email).toHaveAttribute('autocomplete', 'email')
    expect(senha).toHaveAttribute('autocomplete', 'current-password')

    await user.type(email, 'ana@email.com')
    await user.type(senha, 'Errada@123')
    await user.click(screen.getByRole('button', { name: /entrar/i }))

    await waitFor(() => expect(senha).toHaveFocus())
    expect(senha).toHaveAttribute('aria-invalid', 'true')
    expect(senha).toHaveAccessibleDescription(/credenciais inválidas/i)
    expect(email).not.toHaveAttribute('aria-invalid')
    expect(senha).toBeEnabled()

    await user.type(senha, 'x')
    expect(senha).not.toHaveAttribute('aria-invalid')
  })

  it('validação local mostra erros por campo e foca o primeiro (email)', async () => {
    const user = userEvent.setup()
    renderLogin()

    await user.click(screen.getByRole('button', { name: /entrar/i }))

    const email = screen.getByLabelText(/^email$/i)
    expect(email).toHaveFocus()
    expect(email).toHaveAccessibleDescription('Informe um email válido.')
    expect(screen.getByLabelText(/^senha$/i)).toHaveAccessibleDescription('Informe a senha.')
    expect(authApi.login).not.toHaveBeenCalled()
  })

  it('mostrar/ocultar senha usa botão com nome acessível', async () => {
    const user = userEvent.setup()
    renderLogin()

    const senha = screen.getByLabelText(/^senha$/i)
    await user.click(screen.getByRole('button', { name: 'Mostrar senha' }))
    expect(senha).toHaveAttribute('type', 'text')
    expect(screen.getByRole('button', { name: 'Ocultar senha' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
  })

  it('guarda access token e redireciona após login', async () => {
    vi.mocked(authApi.login).mockResolvedValue({ accessToken: 'jwt-ok' })
    const user = userEvent.setup()
    renderLogin()

    await user.type(screen.getByLabelText(/^email$/i), 'ana@email.com')
    await user.type(screen.getByLabelText(/^senha$/i), 'Senha@123')
    await user.click(screen.getByRole('button', { name: /entrar/i }))

    await waitFor(() => {
      expect(screen.getByText('Home autenticada')).toBeInTheDocument()
    })
    expect(getAccessToken()).toBe('jwt-ok')
  })

  it('erro 500 não guarda token nem sai da tela de login', async () => {
    vi.mocked(authApi.login).mockRejectedValue(new Error('Servidor indisponível'))
    const user = userEvent.setup()
    renderLogin()

    await user.type(screen.getByLabelText(/^email$/i), 'ana@email.com')
    await user.type(screen.getByLabelText(/^senha$/i), 'Senha@123')
    await user.click(screen.getByRole('button', { name: /entrar/i }))

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(getAccessToken()).toBeNull()
    expect(screen.queryByText('Home autenticada')).not.toBeInTheDocument()
  })

  describe('lembrar de mim', () => {
    async function preencher(user: ReturnType<typeof userEvent.setup>) {
      await user.type(screen.getByLabelText(/^email$/i), 'ana@email.com')
      await user.type(screen.getByLabelText(/^senha$/i), 'Senha@123')
    }

    it('vem desmarcado por padrão', () => {
      renderLogin()
      expect(screen.getByRole('checkbox', { name: 'Lembrar de mim' })).not.toBeChecked()
    })

    it('envia lembrar=true quando marcado', async () => {
      vi.mocked(authApi.login).mockResolvedValue({ accessToken: 'jwt-ok' })
      const user = userEvent.setup()
      renderLogin()

      await preencher(user)
      await user.click(screen.getByRole('checkbox', { name: 'Lembrar de mim' }))
      await user.click(screen.getByRole('button', { name: /entrar/i }))

      await waitFor(() =>
        expect(vi.mocked(authApi.login).mock.calls[0][0]).toEqual({
          email: 'ana@email.com',
          senha: 'Senha@123',
          lembrar: true,
        }),
      )
    })

    it('envia lembrar=false quando não marcado', async () => {
      vi.mocked(authApi.login).mockResolvedValue({ accessToken: 'jwt-ok' })
      const user = userEvent.setup()
      renderLogin()

      await preencher(user)
      await user.click(screen.getByRole('button', { name: /entrar/i }))

      await waitFor(() =>
        expect(vi.mocked(authApi.login).mock.calls[0][0]).toMatchObject({ lembrar: false }),
      )
    })

    it('clicar no rótulo alterna o checkbox', async () => {
      const user = userEvent.setup()
      renderLogin()

      await user.click(screen.getByText('Lembrar de mim'))
      expect(screen.getByRole('checkbox', { name: 'Lembrar de mim' })).toBeChecked()
      await user.click(screen.getByText('Lembrar de mim'))
      expect(screen.getByRole('checkbox', { name: 'Lembrar de mim' })).not.toBeChecked()
    })

    it('401 mantém o checkbox marcado e exibe o erro', async () => {
      vi.mocked(authApi.login).mockRejectedValue(new authApi.ApiError(401, 'Credenciais inválidas.'))
      const user = userEvent.setup()
      renderLogin()

      await preencher(user)
      await user.click(screen.getByRole('checkbox', { name: 'Lembrar de mim' }))
      await user.click(screen.getByRole('button', { name: /entrar/i }))

      expect(await screen.findByRole('alert')).toHaveTextContent(/credenciais inválidas/i)
      expect(screen.getByRole('checkbox', { name: 'Lembrar de mim' })).toBeChecked()
    })

    it('validação local não faz requisição e mantém o checkbox marcado', async () => {
      const user = userEvent.setup()
      renderLogin()

      await user.click(screen.getByRole('checkbox', { name: 'Lembrar de mim' }))
      await user.click(screen.getByRole('button', { name: /entrar/i }))

      expect(authApi.login).not.toHaveBeenCalled()
      expect(screen.getByLabelText(/^email$/i)).toHaveAccessibleDescription('Informe um email válido.')
      expect(screen.getByRole('checkbox', { name: 'Lembrar de mim' })).toBeChecked()
    })
  })

  describe('aviso de conta excluída', () => {
    beforeEach(() => {
      limparAvisoContaExcluida()
    })

    it('mostra "Sua conta foi excluída." quando a sessão caiu por conta excluída', () => {
      encerrarSessaoContaExcluida()

      renderLogin()

      expect(screen.getByRole('status')).toHaveTextContent('Sua conta foi excluída.')
    })

    it('o aviso aparece uma vez só: some depois de lido', () => {
      encerrarSessaoContaExcluida()
      const primeira = renderLogin()
      primeira.unmount()

      renderLogin()

      expect(temAvisoContaExcluida()).toBe(false)
      expect(screen.queryByText('Sua conta foi excluída.')).not.toBeInTheDocument()
    })

    it('login comum não mostra o aviso', () => {
      renderLogin()

      expect(screen.queryByText('Sua conta foi excluída.')).not.toBeInTheDocument()
    })
  })

  it('mostra o link "Esqueci a senha" acessível pelo teclado e leva a /esqueci-senha', async () => {
    const user = userEvent.setup()
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/login']}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/esqueci-senha" element={<p>Tela esqueci</p>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    )

    const link = screen.getByRole('link', { name: /esqueci a senha/i })
    expect(link).toHaveAttribute('href', '/esqueci-senha')
    await user.click(screen.getByLabelText(/^senha$/i))
    await user.tab() // botão de mostrar senha
    await user.tab()
    expect(link).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(screen.getByText('Tela esqueci')).toBeInTheDocument()
  })

  it('mostra a mensagem de senha redefinida só quando vem do state da navegação', () => {
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={[{ pathname: '/login', state: { senhaRedefinida: true } }]}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    )

    expect(screen.getByRole('status')).toHaveTextContent('Senha redefinida. Entre com a nova senha.')
  })

  it('sem state não mostra a mensagem de senha redefinida e o formulário segue igual', () => {
    renderLogin()

    expect(screen.queryByText(/senha redefinida/i)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /entrar/i })).toBeInTheDocument()
    expect(screen.getByLabelText(/lembrar de mim/i)).toBeInTheDocument()
  })
})
