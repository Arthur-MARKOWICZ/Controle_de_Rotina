import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

import { MenuAcoes } from './MenuAcoes'

function montar(onTrocar = vi.fn(), onDesligar = vi.fn()) {
  render(
    <MenuAcoes
      rotulo="Ações do repositório"
      itens={[
        { rotulo: 'Trocar repositório', onSelecionar: onTrocar },
        { rotulo: 'Abrir no GitHub', href: 'https://github.com/a/b', externo: true },
        { rotulo: 'Desligar', perigo: true, onSelecionar: onDesligar },
      ]}
    />,
  )
  return { onTrocar, onDesligar }
}

describe('MenuAcoes', () => {
  it('começa fechado e abre com foco no primeiro item', async () => {
    const user = userEvent.setup()
    montar()
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Ações do repositório' }))

    expect(screen.getByRole('menu')).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Trocar repositório' })).toHaveFocus()
    expect(screen.getByRole('button', { name: 'Ações do repositório' })).toHaveAttribute('aria-expanded', 'true')
  })

  it('setas, Home e End circulam entre os itens', async () => {
    const user = userEvent.setup()
    montar()
    await user.click(screen.getByRole('button', { name: 'Ações do repositório' }))

    await user.keyboard('{ArrowDown}')
    expect(screen.getByRole('menuitem', { name: 'Abrir no GitHub' })).toHaveFocus()
    await user.keyboard('{End}')
    expect(screen.getByRole('menuitem', { name: 'Desligar' })).toHaveFocus()
    await user.keyboard('{ArrowDown}')
    expect(screen.getByRole('menuitem', { name: 'Trocar repositório' })).toHaveFocus()
    await user.keyboard('{ArrowUp}')
    expect(screen.getByRole('menuitem', { name: 'Desligar' })).toHaveFocus()
    await user.keyboard('{Home}')
    expect(screen.getByRole('menuitem', { name: 'Trocar repositório' })).toHaveFocus()
  })

  it('Esc fecha e devolve o foco ao gatilho', async () => {
    const user = userEvent.setup()
    montar()
    await user.click(screen.getByRole('button', { name: 'Ações do repositório' }))

    await user.keyboard('{Escape}')

    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ações do repositório' })).toHaveFocus()
  })

  it('escolher um item chama a ação e fecha o menu', async () => {
    const user = userEvent.setup()
    const { onDesligar, onTrocar } = montar()
    await user.click(screen.getByRole('button', { name: 'Ações do repositório' }))

    await user.click(screen.getByRole('menuitem', { name: 'Desligar' }))

    expect(onDesligar).toHaveBeenCalledTimes(1)
    expect(onTrocar).not.toHaveBeenCalled()
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('item com href externo abre em nova aba com noopener', async () => {
    const user = userEvent.setup()
    montar()
    await user.click(screen.getByRole('button', { name: 'Ações do repositório' }))

    const link = screen.getByRole('menuitem', { name: 'Abrir no GitHub' })
    expect(link).toHaveAttribute('href', 'https://github.com/a/b')
    expect(link).toHaveAttribute('target', '_blank')
    expect(link).toHaveAttribute('rel', expect.stringContaining('noopener'))
  })

  it('seta para baixo no gatilho abre o menu', async () => {
    const user = userEvent.setup()
    montar()
    screen.getByRole('button', { name: 'Ações do repositório' }).focus()

    await user.keyboard('{ArrowDown}')

    expect(screen.getByRole('menu')).toBeInTheDocument()
  })

  it('clicar fora fecha o menu sem chamar ação', async () => {
    const user = userEvent.setup()
    const { onTrocar, onDesligar } = montar()
    await user.click(screen.getByRole('button', { name: 'Ações do repositório' }))

    await user.click(document.body)

    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(onTrocar).not.toHaveBeenCalled()
    expect(onDesligar).not.toHaveBeenCalled()
  })

  it('item desabilitado é pulado pelo teclado e não dispara a ação', async () => {
    const user = userEvent.setup()
    const acao = vi.fn()
    render(
      <MenuAcoes
        rotulo="Mais"
        itens={[
          { rotulo: 'Um', onSelecionar: vi.fn() },
          { rotulo: 'Bloqueado', desabilitado: true, onSelecionar: acao },
          { rotulo: 'Três', onSelecionar: vi.fn() },
        ]}
      />,
    )
    await user.click(screen.getByRole('button', { name: 'Mais' }))

    await user.keyboard('{ArrowDown}')
    expect(screen.getByRole('menuitem', { name: 'Três' })).toHaveFocus()
    await user.click(screen.getByRole('menuitem', { name: 'Bloqueado' }))

    expect(acao).not.toHaveBeenCalled()
    expect(screen.getByRole('menu')).toBeInTheDocument()
  })

  it('href interno navega pelo router, sem recarregar nem abrir nova aba', async () => {
    const user = userEvent.setup()
    render(
      <MemoryRouter initialEntries={['/inicio']}>
        <Routes>
          <Route
            path="/inicio"
            element={<MenuAcoes rotulo="Ações" itens={[{ rotulo: 'Ver plano', href: '/plano' }]} />}
          />
          <Route path="/plano" element={<p>Tela do plano</p>} />
        </Routes>
      </MemoryRouter>,
    )
    await user.click(screen.getByRole('button', { name: 'Ações' }))

    const item = screen.getByRole('menuitem', { name: 'Ver plano' })
    expect(item).toHaveAttribute('href', '/plano')
    expect(item).not.toHaveAttribute('target')
    await user.click(item)

    expect(await screen.findByText('Tela do plano')).toBeInTheDocument()
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('href externo continua <a> em nova aba com noopener', async () => {
    const user = userEvent.setup()
    montar()
    await user.click(screen.getByRole('button', { name: 'Ações do repositório' }))

    const item = screen.getByRole('menuitem', { name: 'Abrir no GitHub' })

    expect(item).toHaveAttribute('target', '_blank')
    expect(item).toHaveAttribute('rel', 'noopener noreferrer')
  })
})
