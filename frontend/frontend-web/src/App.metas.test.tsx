import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import App from './App'

const sessao = vi.hoisted(() => ({ autenticado: true }))

vi.mock('./auth/session/AuthContext', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./auth/session/AuthContext')>()),
  AuthProvider: ({ children }: { children: ReactNode }) => children,
  useAuth: () => ({ isAuthenticated: sessao.autenticado }),
}))
vi.mock('./layout/AppShell', async () => {
  const { Outlet } = await import('react-router-dom')
  return { AppShell: () => <Outlet /> }
})
// Faz o papel do login: depois de "Entrar", volta ao endereço que a rota protegida guardou.
vi.mock('./auth/pages/LoginPage', async () => {
  const { useLocation, useNavigate } = await import('react-router-dom')
  return {
    LoginPage: () => {
      const { state } = useLocation()
      const navigate = useNavigate()
      return (
        <button
          type="button"
          onClick={() => {
            sessao.autenticado = true
            navigate((state as { from: string }).from, { replace: true })
          }}
        >
          Entrar
        </button>
      )
    },
  }
})
vi.mock('./objetivo/pages/ObjetivosPage', async () => {
  const { Outlet } = await import('react-router-dom')
  return {
    ObjetivosPage: () => (
      <>
        <p>lista de metas</p>
        <Outlet />
      </>
    ),
  }
})
vi.mock('./objetivo/pages/ObjetivoDetalhePage', async () => {
  const { Outlet, useParams } = await import('react-router-dom')
  return {
    ObjetivoDetalhePage: () => (
      <>
        <p>detalhe {useParams().id}</p>
        <Outlet />
      </>
    ),
  }
})
vi.mock('./objetivo/ObjetivoDrawer', () => ({ ObjetivoDrawer: () => <p>drawer de meta</p> }))
vi.mock('./tarefa/pages/TarefasPage', () => ({ TarefasPage: () => <p>lista de tarefas</p> }))

function abrir(caminho: string) {
  window.history.pushState({}, '', caminho)
  render(<App />)
}

const endereco = () => `${window.location.pathname}${window.location.search}`

describe('App: rotas de metas', () => {
  beforeEach(() => {
    sessao.autenticado = true
  })
  afterEach(() => {
    window.history.pushState({}, '', '/')
  })

  it.each([
    ['/metas', ['lista de metas']],
    ['/metas/nova', ['lista de metas', 'drawer de meta']],
    ['/metas/abc', ['detalhe abc']],
    ['/metas/abc/editar', ['detalhe abc', 'drawer de meta']],
  ])('%s abre a tela', async (caminho, textos) => {
    abrir(caminho)

    for (const texto of textos) {
      expect(await screen.findByText(texto)).toBeInTheDocument()
    }
    expect(endereco()).toBe(caminho)
  })

  it('link antigo de edição abre o drawer em /metas/:id/editar', async () => {
    abrir('/objetivos/abc/editar')

    expect(await screen.findByText('drawer de meta')).toBeInTheDocument()
    expect(screen.getByText('detalhe abc')).toBeInTheDocument()
    expect(endereco()).toBe('/metas/abc/editar')
  })

  it('link antigo da lista mantém os filtros', async () => {
    abrir('/objetivos?visao=encerrados&page=1')

    expect(await screen.findByText('lista de metas')).toBeInTheDocument()
    expect(endereco()).toBe('/metas?visao=encerrados&page=1')
  })

  it('sem sessão, o link antigo leva ao login e depois ao detalhe em /metas', async () => {
    sessao.autenticado = false
    abrir('/objetivos/abc')

    await userEvent.click(await screen.findByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('detalhe abc')).toBeInTheDocument()
    expect(endereco()).toBe('/metas/abc')
  })
})
