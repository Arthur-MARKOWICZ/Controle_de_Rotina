import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, Link, RouterProvider } from 'react-router-dom'
import { describe, expect, it } from 'vitest'

import { useAlteracoesNaoSalvas } from './useAlteracoesNaoSalvas'

function Pagina({ sujo }: { sujo: boolean }) {
  const { dialog } = useAlteracoesNaoSalvas(sujo)
  return (
    <div>
      <Link to="/fora">Sair</Link>
      {dialog}
    </div>
  )
}

function montar(sujo: boolean) {
  const router = createMemoryRouter(
    [
      { path: '/', element: <Pagina sujo={sujo} /> },
      { path: '/fora', element: <p>Página de fora</p> },
    ],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
  return router
}

describe('useAlteracoesNaoSalvas', () => {
  it('sem alterações sai direto', async () => {
    const user = userEvent.setup()
    const router = montar(false)

    await user.click(screen.getByRole('link', { name: 'Sair' }))

    expect(router.state.location.pathname).toBe('/fora')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('com alterações pede confirmação e sair confirma a navegação', async () => {
    const user = userEvent.setup()
    const router = montar(true)

    await user.click(screen.getByRole('link', { name: 'Sair' }))
    const dialogo = await screen.findByRole('dialog')
    expect(dialogo).toHaveTextContent('alterações não salvas')
    await user.click(screen.getByRole('button', { name: 'Sair sem salvar' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/fora'))
  })

  it('cancelar mantém a página', async () => {
    const user = userEvent.setup()
    const router = montar(true)

    await user.click(screen.getByRole('link', { name: 'Sair' }))
    await user.click(await screen.findByRole('button', { name: 'Continuar editando' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(router.state.location.pathname).toBe('/')
  })

  it('nova tentativa de sair com o diálogo aberto não abre um segundo diálogo', async () => {
    const user = userEvent.setup()
    const router = montar(true)

    await user.click(screen.getByRole('link', { name: 'Sair' }))
    await screen.findByRole('dialog')
    await act(async () => {
      await router.navigate('/fora')
    })

    expect(screen.getAllByRole('dialog')).toHaveLength(1)
    await user.click(screen.getByRole('button', { name: 'Sair sem salvar' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/fora'))
  })

  it('registra beforeunload só enquanto há alterações', () => {
    montar(true)
    const evento = new Event('beforeunload', { cancelable: true })
    window.dispatchEvent(evento)
    expect(evento.defaultPrevented).toBe(true)
  })

  it('sem alterações não bloqueia beforeunload', () => {
    montar(false)
    const evento = new Event('beforeunload', { cancelable: true })
    window.dispatchEvent(evento)
    expect(evento.defaultPrevented).toBe(false)
  })

  it('cancelar e tentar sair de novo pede confirmação outra vez', async () => {
    const user = userEvent.setup()
    montar(true)

    await user.click(screen.getByRole('link', { name: 'Sair' }))
    await user.click(await screen.findByRole('button', { name: 'Continuar editando' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    await user.click(screen.getByRole('link', { name: 'Sair' }))

    expect(await screen.findByRole('dialog')).toBeInTheDocument()
  })
})
