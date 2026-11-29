import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ThemeProvider } from '../../theme/ThemeProvider'
import { THEME_STORAGE_KEY } from '../../theme/themePreference'
import * as authApi from '../api/authApi'
import * as meApi from '../api/meApi'
import { ApiError } from '../api/authApi'
import { AuthProvider } from '../session/AuthContext'
import { clearAccessToken, getAccessToken, setAccessToken } from '../session/tokenStore'
import { PerfilPage } from './PerfilPage'

vi.mock('../api/meApi', () => ({
  buscarMe: vi.fn(),
  atualizarMe: vi.fn(),
}))

vi.mock('../api/authApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../api/authApi')>()),
  logout: vi.fn(),
}))

function renderPerfil() {
  return render(
    <ThemeProvider>
      <AuthProvider>
        <MemoryRouter>
          <PerfilPage />
        </MemoryRouter>
      </AuthProvider>
    </ThemeProvider>,
  )
}

describe('PerfilPage', () => {
  beforeEach(() => {
    localStorage.clear()
    document.documentElement.removeAttribute('data-theme')
    vi.mocked(meApi.buscarMe).mockReset()
    vi.mocked(meApi.atualizarMe).mockReset()
    vi.mocked(meApi.buscarMe).mockResolvedValue({
      id: '1',
      nome: 'Ana Silva',
      email: 'ana@email.com',
      xpTotal: 0,
      nivel: 1,
      xpNoNivel: 0,
      xpParaProximoNivel: 10,
    })
  })

  it('leva às integrações pelo botão do perfil', async () => {
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    expect(screen.getByRole('heading', { name: 'Integrações' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Integrações' })).toHaveAttribute('href', '/perfil/integracoes')
  })

  it('carrega nome e email de /me', async () => {
    renderPerfil()

    expect(await screen.findByDisplayValue('Ana Silva')).toBeInTheDocument()
    expect(screen.getByDisplayValue('ana@email.com')).toBeInTheDocument()
  })

  it('T4: não monta main.auth-page e mantém troca de tema e logout', async () => {
    clearAccessToken()
    setAccessToken('jwt-ok')
    vi.mocked(authApi.logout).mockReset()
    vi.mocked(authApi.logout).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    expect(document.querySelector('main.auth-page')).not.toBeInTheDocument()
    expect(document.querySelector('main.perfil-page')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'Meu perfil' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Conta' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Progresso' })).toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: /escuro/i }))
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')

    await user.click(screen.getByRole('button', { name: /sair/i }))
    await waitFor(() => {
      expect(authApi.logout).toHaveBeenCalledWith('jwt-ok')
    })
    expect(getAccessToken()).toBeNull()
  })

  it('seção Progresso mostra nível, XP no nível, quanto falta e total', async () => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({
      id: '1',
      nome: 'Ana Silva',
      email: 'ana@email.com',
      xpTotal: 340,
      nivel: 3,
      xpNoNivel: 40,
      xpParaProximoNivel: 100,
    })
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    expect(screen.getByText('Nível 3')).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '40')
    expect(screen.getByText('40 / 100 XP')).toBeInTheDocument()
    expect(screen.getByText('60 XP')).toBeInTheDocument()
    expect(screen.getByText('340 XP')).toBeInTheDocument()
  })

  it('T3: renderiza seções Dados, Confirmar identidade e Nova senha (opcional)', async () => {
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    expect(screen.getByRole('group', { name: 'Dados' })).toBeInTheDocument()
    expect(screen.getByRole('group', { name: 'Confirmar identidade' })).toBeInTheDocument()
    expect(screen.getByRole('group', { name: 'Nova senha (opcional)' })).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Alterar senha' })).not.toBeInTheDocument()
  })

  it('UX-010: senha atual fica em Confirmar identidade; nova senha na seção opcional', async () => {
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    const identidade = screen.getByRole('group', { name: 'Confirmar identidade' })
    const novaSenha = screen.getByRole('group', { name: 'Nova senha (opcional)' })

    expect(identidade).toContainElement(screen.getByLabelText(/^senha atual$/i))
    expect(novaSenha).toContainElement(screen.getByLabelText(/^nova senha$/i))
    expect(novaSenha).toContainElement(screen.getByLabelText(/confirmar nova senha/i))
    expect(novaSenha).not.toContainElement(screen.getByLabelText(/^senha atual$/i))
  })

  it('exibe opções de tema e aplica escuro no documentElement', async () => {
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    expect(screen.getByRole('group', { name: 'Aparência' })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /sistema/i })).toBeChecked()

    await user.click(screen.getByRole('radio', { name: /escuro/i }))

    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark')
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    expect(screen.getByRole('radio', { name: /escuro/i })).toBeChecked()
  })

  it('exige senha atual para salvar', async () => {
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    await user.clear(screen.getByLabelText(/^nome$/i))
    await user.type(screen.getByLabelText(/^nome$/i), 'Ana Atualizada')
    await user.click(screen.getByRole('button', { name: /salvar/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/senha atual/i)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('rejeita nova senha fraca', async () => {
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    await user.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await user.type(screen.getByLabelText(/^nova senha$/i), 'fraca')
    await user.type(screen.getByLabelText(/confirmar nova senha/i), 'fraca')
    await user.click(screen.getByRole('button', { name: /salvar/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/senha forte/i)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('rejeita confirmação de nova senha diferente', async () => {
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    await user.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await user.type(screen.getByLabelText(/^nova senha$/i), 'NovaSenha@456')
    await user.type(screen.getByLabelText(/confirmar nova senha/i), 'Outra@456')
    await user.click(screen.getByRole('button', { name: /salvar/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/senhas não conferem/i)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('envia só dados com senha atual, sem novaSenha', async () => {
    vi.mocked(meApi.atualizarMe).mockResolvedValue({
      id: '1',
      nome: 'Ana Atualizada',
      email: 'ana@email.com',
      xpTotal: 0,
      nivel: 1,
      xpNoNivel: 0,
      xpParaProximoNivel: 10,
    })
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    await user.clear(screen.getByLabelText(/^nome$/i))
    await user.type(screen.getByLabelText(/^nome$/i), 'Ana Atualizada')
    await user.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await user.click(screen.getByRole('button', { name: /salvar/i }))

    await waitFor(() => {
      expect(meApi.atualizarMe).toHaveBeenCalledWith({
        senhaAtual: 'Senha@123',
        nome: 'Ana Atualizada',
        email: 'ana@email.com',
      })
    })
    expect(vi.mocked(meApi.atualizarMe).mock.calls[0]?.[0]).not.toHaveProperty('novaSenha')
    expect(await screen.findByRole('status')).toHaveTextContent(/atualizado/i)
  })

  it('envia atualização com senha atual e campos alterados', async () => {
    vi.mocked(meApi.atualizarMe).mockResolvedValue({
      id: '1',
      nome: 'Ana Atualizada',
      email: 'nova@email.com',
      xpTotal: 0,
      nivel: 1,
      xpNoNivel: 0,
      xpParaProximoNivel: 10,
    })
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    await user.clear(screen.getByLabelText(/^nome$/i))
    await user.type(screen.getByLabelText(/^nome$/i), 'Ana Atualizada')
    await user.clear(screen.getByLabelText(/^email$/i))
    await user.type(screen.getByLabelText(/^email$/i), 'nova@email.com')
    await user.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await user.type(screen.getByLabelText(/^nova senha$/i), 'NovaSenha@456')
    await user.type(screen.getByLabelText(/confirmar nova senha/i), 'NovaSenha@456')
    await user.click(screen.getByRole('button', { name: /salvar/i }))

    await waitFor(() => {
      expect(meApi.atualizarMe).toHaveBeenCalledWith({
        senhaAtual: 'Senha@123',
        nome: 'Ana Atualizada',
        email: 'nova@email.com',
        novaSenha: 'NovaSenha@456',
      })
    })
    expect(await screen.findByRole('status')).toHaveTextContent(/atualizado/i)
  })

  it('mostra erro quando a senha atual está incorreta', async () => {
    vi.mocked(meApi.atualizarMe).mockRejectedValue(
      new ApiError(401, 'Credenciais inválidas.'),
    )
    const user = userEvent.setup()
    renderPerfil()
    await screen.findByDisplayValue('Ana Silva')

    await user.type(screen.getByLabelText(/^senha atual$/i), 'Errada@123')
    await user.click(screen.getByRole('button', { name: /salvar/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/senha atual/i)
  })
})
