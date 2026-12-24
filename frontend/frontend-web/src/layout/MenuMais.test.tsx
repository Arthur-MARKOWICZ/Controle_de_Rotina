import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as integracaoApi from '../integracao/integracaoGithubApi'
import { SugestoesPendentesProvider } from '../integracao/SugestoesPendentesContext'
import { ThemeProvider } from '../theme/ThemeProvider'
import { MenuMais } from './MenuMais'

const logout = vi.fn()

vi.mock('../auth/session/AuthContext', () => ({
  useAuth: () => ({ logout, isAuthenticated: true, loginWithToken: vi.fn() }),
}))

vi.mock('../integracao/integracaoGithubApi', () => ({
  listarSugestoesGithub: vi.fn(),
}))

function renderMenu() {
  return render(
    <ThemeProvider>
      <SugestoesPendentesProvider>
        <MemoryRouter>
          <MenuMais />
        </MemoryRouter>
      </SugestoesPendentesProvider>
    </ThemeProvider>,
  )
}

describe('MenuMais', () => {
  beforeEach(() => {
    logout.mockReset()
    vi.mocked(integracaoApi.listarSugestoesGithub).mockReset()
    vi.mocked(integracaoApi.listarSugestoesGithub).mockResolvedValue([])
  })

  it('abre o sheet com destinos extras', async () => {
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))

    expect(screen.getByRole('link', { name: /capacidade/i })).toHaveAttribute('href', '/capacidade')
    expect(screen.getByRole('link', { name: /histórico/i })).toHaveAttribute('href', '/historico')
    expect(screen.getByRole('link', { name: /revisão da semana/i })).toHaveAttribute('href', '/revisao')
    expect(screen.getByRole('link', { name: 'Ajuda' })).toHaveAttribute('href', '/ajuda')
  })

  it('fecha ao clicar no backdrop', async () => {
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))
    await user.click(screen.getByRole('dialog', { name: /mais opções/i }))

    expect(screen.queryByRole('dialog', { name: /mais opções/i })).not.toBeInTheDocument()
  })

  it('fecha ao escolher um destino', async () => {
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))
    await user.click(screen.getByRole('link', { name: /tags/i }))

    expect(screen.queryByRole('dialog', { name: /mais opções/i })).not.toBeInTheDocument()
  })

  it('chama logout', async () => {
    logout.mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))
    await user.click(screen.getByRole('button', { name: /sair/i }))

    expect(logout).toHaveBeenCalledOnce()
  })

  it('não chama logout só por abrir', async () => {
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))

    expect(logout).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: /mais/i })).toHaveAttribute('aria-expanded', 'true')
  })

  it('expõe destinos do sheet incluindo sugestões', async () => {
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))

    expect(screen.getByRole('link', { name: /sugestões/i })).toHaveAttribute('href', '/sugestoes')
    expect(screen.getByRole('link', { name: /capacidade/i })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /calendário/i })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /histórico/i })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /tags/i })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /perfil/i })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ajuda' })).toHaveAttribute('href', '/ajuda')
  })

  it('marca o gatilho como fechado depois do backdrop', async () => {
    const user = userEvent.setup()
    renderMenu()
    const gatilho = screen.getByRole('button', { name: /mais/i })

    await user.click(gatilho)
    await user.click(screen.getByRole('dialog', { name: /mais opções/i }))

    expect(gatilho).toHaveAttribute('aria-expanded', 'false')
  })

  it('mostra badge com N pendentes ao abrir Mais', async () => {
    vi.mocked(integracaoApi.listarSugestoesGithub).mockResolvedValue([
      { id: '1' },
      { id: '2' },
      { id: '3' },
    ] as Awaited<ReturnType<typeof integracaoApi.listarSugestoesGithub>>)
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))

    await waitFor(() => {
      expect(screen.getByLabelText('3 pendentes')).toHaveTextContent('3')
    })
    expect(integracaoApi.listarSugestoesGithub).toHaveBeenCalledWith()
  })

  it('não destaca badge quando não há pendentes', async () => {
    vi.mocked(integracaoApi.listarSugestoesGithub).mockResolvedValue([])
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))

    await waitFor(() => {
      expect(integracaoApi.listarSugestoesGithub).toHaveBeenCalled()
    })
    expect(screen.queryByLabelText(/pendentes/i)).not.toBeInTheDocument()
  })

  it('navega para /sugestoes pelo item do sheet', async () => {
    const user = userEvent.setup()
    renderMenu()

    await user.click(screen.getByRole('button', { name: /mais/i }))
    const link = await screen.findByRole('link', { name: /sugestões/i })
    expect(link).toHaveAttribute('href', '/sugestoes')
    await user.click(link)

    expect(screen.queryByRole('dialog', { name: /mais opções/i })).not.toBeInTheDocument()
  })
})
