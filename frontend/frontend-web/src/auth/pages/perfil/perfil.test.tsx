import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactElement } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ToastProvider } from '../../../feedback/ToastProvider'
import { ThemeProvider } from '../../../theme/ThemeProvider'
import { THEME_STORAGE_KEY } from '../../../theme/themePreference'
import * as authApi from '../../api/authApi'
import { ApiError } from '../../api/authApi'
import * as meApi from '../../api/meApi'
import * as sessaoApi from '../../api/sessaoApi'
import { AuthProvider } from '../../session/AuthContext'
import { clearAccessToken, getAccessToken, setAccessToken } from '../../session/tokenStore'
import { PerfilPage } from '../PerfilPage'
import { PerfilAparenciaPage } from './PerfilAparenciaPage'
import { PerfilContaPage } from './PerfilContaPage'
import { PerfilSegurancaPage } from './PerfilSegurancaPage'
import { PerfilXpPage } from './PerfilXpPage'

vi.mock('../../api/meApi', () => ({ buscarMe: vi.fn(), atualizarMe: vi.fn() }))
vi.mock('../../api/sessaoApi', () => ({
  listarSessoes: vi.fn(),
  encerrarSessao: vi.fn(),
  encerrarOutrasSessoes: vi.fn(),
}))
vi.mock('../../api/authApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../../api/authApi')>()),
  logout: vi.fn(),
}))

const ANA = { id: '1', nome: 'Ana Silva', email: 'ana@email.com', xpTotal: 340, nivel: 3, xpNoNivel: 40, xpParaProximoNivel: 100, resumoEmail: false, emailVerificado: true }

function renderizar(pagina: ReactElement) {
  return render(
    <ThemeProvider>
      <AuthProvider>
        <ToastProvider>
          <MemoryRouter>{pagina}</MemoryRouter>
        </ToastProvider>
      </AuthProvider>
    </ThemeProvider>,
  )
}

beforeEach(() => {
  localStorage.clear()
  document.documentElement.removeAttribute('data-theme')
  vi.mocked(meApi.buscarMe).mockReset().mockResolvedValue(ANA)
  vi.mocked(meApi.atualizarMe).mockReset()
  vi.mocked(sessaoApi.listarSessoes).mockReset().mockResolvedValue([
    {
      id: 's1',
      iniciadaEm: '2026-12-12T11:14:00Z',
      ultimoUsoEm: '2026-12-30T12:00:00Z',
      dispositivo: 'Chrome no Windows',
      atual: true,
    },
  ])
})

describe('PerfilPage (hub)', () => {
  it('mostra identidade e um atalho para cada página', async () => {
    renderizar(<PerfilPage />)
    expect(await screen.findByText('Ana Silva')).toBeInTheDocument()
    expect(screen.getByText('ana@email.com')).toBeInTheDocument()
    const destinos: Record<string, string> = {
      Conta: '/perfil/conta',
      Segurança: '/perfil/seguranca',
      Aparência: '/perfil/aparencia',
      'Progresso e XP': '/perfil/xp',
      'Seus dados': '/perfil/dados',
    }
    for (const [nome, href] of Object.entries(destinos)) {
      expect(screen.getByRole('link', { name: new RegExp(nome) })).toHaveAttribute('href', href)
    }
  })

  it('cartão de XP mostra nível e quanto falta', async () => {
    renderizar(<PerfilPage />)
    expect(await screen.findByText('Nível 3 · faltam 60 XP')).toBeInTheDocument()
  })

  it('não oferece Integrações (mora na sidebar)', async () => {
    renderizar(<PerfilPage />)
    await screen.findByText('Ana Silva')
    expect(screen.queryByText(/integrações/i)).not.toBeInTheDocument()
  })

  it('erro ao carregar mostra alerta e nenhum atalho', async () => {
    vi.mocked(meApi.buscarMe).mockRejectedValue(new Error('boom'))
    renderizar(<PerfilPage />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar o perfil.')
    expect(screen.queryByRole('link', { name: /conta/i })).not.toBeInTheDocument()
  })

  it('sair chama logout e limpa o token', async () => {
    clearAccessToken()
    setAccessToken('jwt-ok')
    vi.mocked(authApi.logout).mockReset().mockResolvedValue(undefined)
    renderizar(<PerfilPage />)
    await screen.findByText('Ana Silva')
    await userEvent.click(screen.getByRole('button', { name: /sair/i }))
    await waitFor(() => expect(authApi.logout).toHaveBeenCalledWith('jwt-ok'))
    expect(getAccessToken()).toBeNull()
  })

  it('não é main.auth-page', async () => {
    renderizar(<PerfilPage />)
    await screen.findByText('Ana Silva')
    expect(document.querySelector('main.auth-page')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'Meu perfil' })).toBeInTheDocument()
  })

  it('nome vazio ou carga lenta mostra skeleton e nenhum atalho', () => {
    vi.mocked(meApi.buscarMe).mockReturnValue(new Promise(() => {}))
    renderizar(<PerfilPage />)
    expect(screen.queryByRole('link', { name: /conta/i })).not.toBeInTheDocument()
  })
})

describe('PerfilContaPage', () => {
  it('carrega nome e email e volta ao perfil', async () => {
    renderizar(<PerfilContaPage />)
    expect(await screen.findByDisplayValue('Ana Silva')).toBeInTheDocument()
    expect(screen.getByDisplayValue('ana@email.com')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /voltar ao perfil/i })).toHaveAttribute('href', '/perfil')
  })

  it('exige senha atual', async () => {
    renderizar(<PerfilContaPage />)
    await screen.findByDisplayValue('Ana Silva')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/senha atual/i)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('rejeita nome vazio', async () => {
    renderizar(<PerfilContaPage />)
    await userEvent.clear(await screen.findByLabelText(/^nome$/i))
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Informe o nome.')
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('rejeita email inválido', async () => {
    renderizar(<PerfilContaPage />)
    const email = await screen.findByLabelText(/^email$/i)
    await userEvent.clear(email)
    await userEvent.type(email, 'invalido')
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Informe um email válido.')
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('salva só nome e email, sem novaSenha', async () => {
    vi.mocked(meApi.atualizarMe).mockResolvedValue({ ...ANA, nome: 'Ana Atualizada' })
    renderizar(<PerfilContaPage />)
    const nome = await screen.findByLabelText(/^nome$/i)
    await userEvent.clear(nome)
    await userEvent.type(nome, 'Ana Atualizada')
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))
    await waitFor(() =>
      expect(meApi.atualizarMe).toHaveBeenCalledWith({ senhaAtual: 'Senha@123', nome: 'Ana Atualizada', email: 'ana@email.com' }),
    )
    expect(await screen.findByRole('status')).toHaveTextContent(/atualizado/i)
    expect(screen.getByRole('status')).not.toHaveTextContent(/sessões/i)
    expect(screen.getByLabelText(/^senha atual$/i)).toHaveValue('')
  })

  it('401 mostra senha atual incorreta', async () => {
    vi.mocked(meApi.atualizarMe).mockRejectedValue(new ApiError(401, 'x'))
    renderizar(<PerfilContaPage />)
    await screen.findByDisplayValue('Ana Silva')
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Errada@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Senha atual incorreta.')
  })

  it('409 mostra a mensagem do email já cadastrado', async () => {
    vi.mocked(meApi.atualizarMe).mockRejectedValue(new ApiError(409, 'Email já em uso.'))
    renderizar(<PerfilContaPage />)
    await screen.findByDisplayValue('Ana Silva')
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Email já em uso.')
  })

  it('500 mostra erro genérico', async () => {
    vi.mocked(meApi.atualizarMe).mockRejectedValue(new ApiError(500, 'x'))
    renderizar(<PerfilContaPage />)
    await screen.findByDisplayValue('Ana Silva')
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível atualizar o perfil. Tente novamente.')
  })
})

describe('PerfilSegurancaPage', () => {
  async function preencher(atual: string, nova: string, conf: string) {
    const user = userEvent.setup({ delay: null })
    await screen.findByLabelText(/^senha atual$/i)
    await waitFor(() => expect(meApi.buscarMe).toHaveBeenCalled())
    if (atual) await user.type(screen.getByLabelText(/^senha atual$/i), atual)
    await user.type(screen.getByLabelText(/^nova senha$/i), nova)
    await user.type(screen.getByLabelText(/confirmar nova senha/i), conf)
    await user.click(screen.getByRole('button', { name: /salvar/i }))
  }

  it('exige senha atual', async () => {
    renderizar(<PerfilSegurancaPage />)
    await preencher('', 'NovaSenha@456', 'NovaSenha@456')
    expect(await screen.findByRole('alert')).toHaveTextContent(/senha atual/i)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('rejeita senha fraca', async () => {
    renderizar(<PerfilSegurancaPage />)
    await preencher('Senha@123', 'fraca', 'fraca')
    expect(await screen.findByRole('alert')).toHaveTextContent(/senha forte/i)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('rejeita confirmação diferente', async () => {
    renderizar(<PerfilSegurancaPage />)
    await preencher('Senha@123', 'NovaSenha@456', 'Outra@456')
    expect(await screen.findByRole('alert')).toHaveTextContent(/senhas não conferem/i)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
  })

  it('troca a senha mantendo nome e email atuais', async () => {
    vi.mocked(meApi.atualizarMe).mockResolvedValue(ANA)
    renderizar(<PerfilSegurancaPage />)
    await preencher('Senha@123', 'NovaSenha@456', 'NovaSenha@456')
    await waitFor(() =>
      expect(meApi.atualizarMe).toHaveBeenCalledWith({
        senhaAtual: 'Senha@123',
        nome: 'Ana Silva',
        email: 'ana@email.com',
        novaSenha: 'NovaSenha@456',
      }),
    )
    expect(await screen.findByRole('status')).toHaveTextContent(/atualizado/i)
    expect(screen.getByRole('status')).toHaveTextContent(/outras sessões foram encerradas.*até 15 minutos.*entrar de novo/i)
    expect(screen.getByLabelText(/^nova senha$/i)).toHaveValue('')
  })

  it('401 mostra senha atual incorreta e não limpa os campos', async () => {
    vi.mocked(meApi.atualizarMe).mockRejectedValue(new ApiError(401, 'x'))
    renderizar(<PerfilSegurancaPage />)
    await preencher('Errada@123', 'NovaSenha@456', 'NovaSenha@456')
    expect(await screen.findByRole('alert')).toHaveTextContent('Senha atual incorreta.')
    expect(screen.queryByText(/sessões foram encerradas/i)).not.toBeInTheDocument()
    expect(screen.getByLabelText(/^nova senha$/i)).toHaveValue('NovaSenha@456')
  })

  it('500 mostra erro genérico', async () => {
    vi.mocked(meApi.atualizarMe).mockRejectedValue(new ApiError(500, 'x'))
    renderizar(<PerfilSegurancaPage />)
    await preencher('Senha@123', 'NovaSenha@456', 'NovaSenha@456')
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível atualizar o perfil. Tente novamente.')
  })

  it('falha ao carregar mostra erro e esconde o formulário', async () => {
    vi.mocked(meApi.buscarMe).mockRejectedValue(new Error('boom'))
    renderizar(<PerfilSegurancaPage />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar o perfil.')
    expect(screen.queryByLabelText(/^nova senha$/i)).not.toBeInTheDocument()
  })
})

describe('PerfilAparenciaPage', () => {
  it('aplica o tema escuro e guarda a preferência', async () => {
    renderizar(<PerfilAparenciaPage />)
    expect(screen.getByRole('radio', { name: /sistema/i })).toBeChecked()
    await userEvent.click(screen.getByRole('radio', { name: /escuro/i }))
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark')
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
  })

  it('aplica o tema claro', async () => {
    renderizar(<PerfilAparenciaPage />)
    await userEvent.click(screen.getByRole('radio', { name: /claro/i }))
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('light')
  })

  it('volta ao perfil', () => {
    renderizar(<PerfilAparenciaPage />)
    expect(screen.getByRole('link', { name: /voltar ao perfil/i })).toHaveAttribute('href', '/perfil')
  })
})

describe('PerfilXpPage', () => {
  it('mostra nível, XP no nível, quanto falta e total', async () => {
    renderizar(<PerfilXpPage />)
    expect(await screen.findByText('Nível 3')).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '40')
    expect(screen.getByText('40 / 100 XP')).toBeInTheDocument()
    expect(screen.getByText('60 XP')).toBeInTheDocument()
    expect(screen.getByText('340 XP')).toBeInTheDocument()
  })

  it('XP no nível acima do necessário não passa de 100% nem mostra falta negativa', async () => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({ ...ANA, xpNoNivel: 150 })
    renderizar(<PerfilXpPage />)
    expect(await screen.findByText('0 XP')).toBeInTheDocument()
    expect(document.querySelector('.perfil-xp__fill')).toHaveStyle({ width: '100%' })
  })

  it('xpParaProximoNivel 0 mantém a barra vazia', async () => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({ ...ANA, xpParaProximoNivel: 0, xpNoNivel: 0 })
    renderizar(<PerfilXpPage />)
    await screen.findByText('Nível 3')
    expect(document.querySelector('.perfil-xp__fill')).toHaveStyle({ width: '0%' })
  })

  it('falha ao carregar mostra erro e nenhuma barra', async () => {
    vi.mocked(meApi.buscarMe).mockRejectedValue(new Error('boom'))
    renderizar(<PerfilXpPage />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar o perfil.')
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
  })

  it('carregando não mostra barra', () => {
    vi.mocked(meApi.buscarMe).mockReturnValue(new Promise(() => {}))
    renderizar(<PerfilXpPage />)
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
  })

  it('volta ao perfil', async () => {
    renderizar(<PerfilXpPage />)
    await screen.findByText('Nível 3')
    expect(screen.getByRole('link', { name: /voltar ao perfil/i })).toHaveAttribute('href', '/perfil')
  })

  it('título da página é Progresso', async () => {
    renderizar(<PerfilXpPage />)
    await screen.findByText('Nível 3')
    expect(screen.getByRole('heading', { level: 1, name: 'Progresso' })).toBeInTheDocument()
  })
})
