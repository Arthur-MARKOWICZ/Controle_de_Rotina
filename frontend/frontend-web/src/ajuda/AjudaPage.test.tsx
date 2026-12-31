import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { AuthProvider } from '../auth/session/AuthContext'
import { clearAccessToken, setAccessToken } from '../auth/session/tokenStore'
import App from '../App'
import { AjudaPage } from './AjudaPage'

function renderAjuda(caminho = '/ajuda', autenticado = false) {
  if (autenticado) {
    setAccessToken('token-teste')
  } else {
    clearAccessToken()
  }
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[caminho]}>
        <Routes>
          <Route path="/ajuda" element={<AjudaPage />} />
          <Route path="/login" element={<p>Tela de login</p>} />
          <Route path="/tarefas" element={<p>Lista de tarefas</p>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  )
}

describe('AjudaPage', () => {
  beforeEach(() => {
    clearAccessToken()
    Element.prototype.scrollIntoView = vi.fn()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('visitante vê a central, o link Entrar e as seções obrigatórias', () => {
    renderAjuda()
    expect(screen.getByRole('heading', { level: 1, name: 'Ajuda' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Entrar' })).toHaveAttribute('href', '/login')
    expect(screen.getByRole('heading', { level: 2, name: 'Primeiros passos' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 3, name: 'GitHub' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 3, name: 'MCP' })).toBeInTheDocument()
  })

  it('usuário autenticado vê Voltar ao app', () => {
    renderAjuda('/ajuda', true)
    expect(screen.getByRole('link', { name: 'Voltar ao app' })).toHaveAttribute('href', '/tarefas')
    expect(screen.queryByRole('link', { name: 'Entrar' })).not.toBeInTheDocument()
  })

  it('hash da seção move o foco para o título', () => {
    renderAjuda('/ajuda#capacidade')
    expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).toHaveFocus()
    expect(Element.prototype.scrollIntoView).toHaveBeenCalled()
  })

  it('hash desconhecido não move o foco e mantém a página', () => {
    renderAjuda('/ajuda#nao-existe')
    expect(screen.getByRole('heading', { level: 1, name: 'Ajuda' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: 'Tarefas' })).not.toHaveFocus()
  })

  it('digitar no filtro com hash ativo mantém o foco no campo de busca', async () => {
    const user = userEvent.setup()
    renderAjuda('/ajuda#capacidade')
    const campo = screen.getByPlaceholderText('Filtrar tópicos da ajuda...')
    await user.click(campo)
    await user.type(campo, 'cap')
    expect(campo).toHaveFocus()
    expect(campo).toHaveValue('cap')
    expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).not.toHaveFocus()
  })

  it('filtro reduz as seções pelo título', async () => {
    const user = userEvent.setup()
    renderAjuda()
    await user.type(screen.getByPlaceholderText('Filtrar tópicos da ajuda...'), 'capacidade')
    expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { level: 2, name: 'Tarefas' })).not.toBeInTheDocument()
  })

  it('filtro sem resultado mostra vazio e Limpar filtro restaura', async () => {
    const user = userEvent.setup()
    renderAjuda()
    await user.type(screen.getByPlaceholderText('Filtrar tópicos da ajuda...'), 'xyzzy-sem-secao')
    expect(screen.getByRole('status')).toHaveTextContent(/nenhuma seção/i)
    expect(screen.queryByRole('heading', { level: 2, name: 'Tarefas' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Limpar filtro' }))
    expect(screen.getByRole('heading', { level: 2, name: 'Tarefas' })).toBeInTheDocument()
  })

  it('viewport estreita recolhe o índice em Ir para uma seção', () => {
    vi.stubGlobal(
      'matchMedia',
      vi.fn().mockImplementation((consulta: string) => ({
        matches: consulta.includes('899'),
        media: consulta,
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
      })),
    )
    renderAjuda()
    expect(screen.getByText('Ir para uma seção')).toBeInTheDocument()
  })

  it('capacidade explica o limite do plano e o XP cita tempo de foco', () => {
    renderAjuda()
    expect(screen.getByText(/Capacidade não é o plano/)).toBeInTheDocument()
    expect(screen.getByText(/só o tempo de foco/)).toBeInTheDocument()
  })

  it('a seção de metas explica o "Planejar o ano"', () => {
    renderAjuda()
    expect(screen.getByText(/monte as metas em três passos/i)).toBeInTheDocument()
  })

  it('clique no índice foca o h2 da seção', async () => {
    const user = userEvent.setup()
    renderAjuda()
    await user.click(screen.getByRole('link', { name: 'Capacidade' }))
    await waitFor(() => {
      expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).toHaveFocus()
    })
  })

  it('Enter no índice foca o h2 da seção', async () => {
    const user = userEvent.setup()
    renderAjuda()
    const link = screen.getByRole('link', { name: 'Tarefas' })
    link.focus()
    expect(link).toHaveFocus()
    await user.keyboard('{Enter}')
    await waitFor(() => {
      expect(screen.getByRole('heading', { level: 2, name: 'Tarefas' })).toHaveFocus()
    })
  })

  it('clique no índice da seção já ativa no hash mantém o foco no h2', async () => {
    const user = userEvent.setup()
    renderAjuda('/ajuda#capacidade')
    expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).toHaveFocus()
    await user.click(screen.getByRole('link', { name: 'Capacidade' }))
    await waitFor(() => {
      expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).toHaveFocus()
    })
  })

  it('Tab imediato depois do índice não volta o foco para o h2', async () => {
    const user = userEvent.setup()
    renderAjuda()
    await user.click(screen.getByRole('link', { name: 'Capacidade' }))
    const titulo = screen.getByRole('heading', { level: 2, name: 'Capacidade' })
    expect(titulo).toHaveFocus()
    await user.tab()
    const depoisDoTab = document.activeElement
    expect(titulo).not.toHaveFocus()
    expect(depoisDoTab).not.toBe(document.body)
    await new Promise((resolve) => {
      setTimeout(resolve, 50)
    })
    expect(document.activeElement).toBe(depoisDoTab)
    expect(titulo).not.toHaveFocus()
  })

  it('Tab imediato depois de Enter no índice não volta o foco para o h2', async () => {
    const user = userEvent.setup()
    renderAjuda()
    const link = screen.getByRole('link', { name: 'Tarefas' })
    link.focus()
    await user.keyboard('{Enter}')
    const titulo = screen.getByRole('heading', { level: 2, name: 'Tarefas' })
    expect(titulo).toHaveFocus()
    await user.tab()
    const depoisDoTab = document.activeElement
    expect(titulo).not.toHaveFocus()
    expect(depoisDoTab).not.toBe(document.body)
    await new Promise((resolve) => {
      setTimeout(resolve, 50)
    })
    expect(document.activeElement).toBe(depoisDoTab)
    expect(titulo).not.toHaveFocus()
  })

  it('ctrl+clique no índice não intercepta a abertura nativa da âncora', () => {
    renderAjuda()
    const link = screen.getByRole('link', { name: 'Capacidade' })
    const evento = new MouseEvent('click', {
      bubbles: true,
      cancelable: true,
      ctrlKey: true,
      button: 0,
    })
    act(() => {
      link.dispatchEvent(evento)
    })
    expect(evento.defaultPrevented).toBe(false)
    expect(screen.getByRole('heading', { level: 2, name: 'Capacidade' })).not.toHaveFocus()
  })

  it('abre /ajuda no App sem login e sem cair no catch-all', async () => {
    clearAccessToken()
    window.history.pushState({}, '', '/ajuda')
    render(<App />)
    expect(await screen.findByRole('heading', { level: 1, name: 'Ajuda' })).toBeInTheDocument()
    expect(window.location.pathname).toBe('/ajuda')
  })
})
