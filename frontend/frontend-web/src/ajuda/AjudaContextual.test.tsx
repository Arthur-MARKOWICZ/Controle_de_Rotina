import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { AjudaContextual } from './AjudaContextual'
import { fecharAjudaContextualAberta } from './ajudaContextualEvento'
import type { AjudaSecaoId } from './conteudoAjuda'

function mockViewport(mobile: boolean) {
  vi.stubGlobal(
    'matchMedia',
    vi.fn().mockImplementation((consulta: string) => ({
      matches: mobile && consulta.includes('639'),
      media: consulta,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })),
  )
}

function renderAjuda(secao: AjudaSecaoId = 'tarefas', titulo = 'Tarefas') {
  return render(
    <MemoryRouter>
      <AjudaContextual secao={secao} tituloTela={titulo} />
      <Routes>
        <Route path="/ajuda" element={<p>Central</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('AjudaContextual', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('no desktop abre o diálogo com resumo e link do guia', async () => {
    mockViewport(false)
    const user = userEvent.setup()
    renderAjuda()
    await user.click(screen.getByRole('button', { name: 'Ajuda sobre Tarefas' }))
    expect(screen.getByRole('dialog', { name: 'Como funciona: Tarefas' })).toBeInTheDocument()
    expect(screen.getByText(/Liste, filtre e ordene/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver guia completo' })).toHaveAttribute(
      'href',
      '/ajuda#tarefas',
    )
  })

  it('Escape fecha o popover e devolve o foco ao gatilho', async () => {
    mockViewport(false)
    const user = userEvent.setup()
    renderAjuda()
    const gatilho = screen.getByRole('button', { name: 'Ajuda sobre Tarefas' })
    await user.click(gatilho)
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(gatilho).toHaveFocus()
  })

  it('clique fora fecha o popover sem navegar', async () => {
    mockViewport(false)
    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <AjudaContextual secao="tarefas" tituloTela="Tarefas" />
        <button type="button">Fora</button>
      </MemoryRouter>,
    )
    await user.click(screen.getByRole('button', { name: 'Ajuda sobre Tarefas' }))
    await user.click(screen.getByRole('button', { name: 'Fora' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('no mobile abre sheet com Fechar e devolve o foco', async () => {
    mockViewport(true)
    const user = userEvent.setup()
    renderAjuda()
    const gatilho = screen.getByRole('button', { name: 'Ajuda sobre Tarefas' })
    await user.click(gatilho)
    const sheet = screen.getByRole('dialog', { name: 'Como funciona: Tarefas' })
    const fecharDialogo = vi.spyOn(sheet as HTMLDialogElement, 'close')
    await user.click(screen.getByRole('button', { name: 'Fechar' }))
    expect(fecharDialogo).toHaveBeenCalled()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(gatilho).toHaveFocus()
  })

  it('Escape no sheet fecha e devolve o foco', async () => {
    mockViewport(true)
    const user = userEvent.setup()
    renderAjuda()
    const gatilho = screen.getByRole('button', { name: 'Ajuda sobre Tarefas' })
    await user.click(gatilho)
    screen.getByRole('button', { name: 'Fechar' }).focus()
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(gatilho).toHaveFocus()
  })

  it('seção inválida não renderiza gatilho e não altera a tela', () => {
    mockViewport(false)
    render(
      <MemoryRouter>
        <p>Tela intacta</p>
        <AjudaContextual secao={'videos' as AjudaSecaoId} tituloTela="Vídeos" />
      </MemoryRouter>,
    )
    expect(screen.getByText('Tela intacta')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /ajuda sobre/i })).not.toBeInTheDocument()
  })

  it('evento de fechar dispensa a ajuda contextual aberta', async () => {
    mockViewport(false)
    const user = userEvent.setup()
    renderAjuda()
    await user.click(screen.getByRole('button', { name: 'Ajuda sobre Tarefas' }))
    expect(screen.getByRole('dialog', { name: 'Como funciona: Tarefas' })).toBeInTheDocument()
    act(() => {
      fecharAjudaContextualAberta()
    })
    expect(screen.queryByRole('dialog', { name: 'Como funciona: Tarefas' })).not.toBeInTheDocument()
  })

  it('Ver guia completo aponta para a âncora da seção', async () => {
    mockViewport(false)
    const user = userEvent.setup()
    renderAjuda('capacidade', 'Capacidade')
    await user.click(screen.getByRole('button', { name: 'Ajuda sobre Capacidade' }))
    expect(screen.getByRole('link', { name: 'Ver guia completo' })).toHaveAttribute(
      'href',
      '/ajuda#capacidade',
    )
  })
})
