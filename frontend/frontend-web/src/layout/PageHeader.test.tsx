import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'

import { PageHeader } from './PageHeader'

function renderHeader(props: Parameters<typeof PageHeader>[0]) {
  return render(
    <MemoryRouter>
      <PageHeader {...props} />
    </MemoryRouter>,
  )
}

describe('PageHeader', () => {
  it('sem props extras mostra só título', () => {
    const { container } = renderHeader({ title: 'Projetos' })

    expect(screen.getByRole('heading', { level: 1, name: 'Projetos' })).toBeInTheDocument()
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
    expect(container.querySelector('.page-header__acoes')).toBeNull()
    expect(container.querySelector('.page-header__destaque')).toBeNull()
  })

  it('mostra descrição e ações quando informadas', () => {
    renderHeader({ title: 'T', description: 'Descrição', actions: <button type="button">Novo</button> })

    expect(screen.getByText('Descrição')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Novo' })).toBeInTheDocument()
  })

  it('voltar vira link para a rota informada', () => {
    renderHeader({ title: 'T', voltar: { to: '/projetos', rotulo: 'Voltar aos projetos' } })

    expect(screen.getByRole('link', { name: /voltar aos projetos/i })).toHaveAttribute('href', '/projetos')
  })

  it('badges ficam na mesma linha do título', () => {
    const { container } = renderHeader({ title: 'T', badges: <span className="badge">Ativo</span> })

    const linha = container.querySelector('.page-header__titulo-linha') as HTMLElement
    expect(within(linha).getByRole('heading', { name: 'T' })).toBeInTheDocument()
    expect(within(linha).getByText('Ativo')).toBeInTheDocument()
  })

  it('destaque aparece abaixo do título e marca o cabeçalho como detalhe', () => {
    const { container } = renderHeader({ title: 'T', destaque: <span>3 tarefas abertas</span> })

    expect(screen.getByText('3 tarefas abertas')).toBeInTheDocument()
    expect(container.querySelector('header')).toHaveClass('page-header--detalhe')
  })

  it('menu aparece junto das ações mesmo sem actions', () => {
    const { container } = renderHeader({ title: 'T', menu: <button type="button">Mais ações</button> })

    expect(within(container.querySelector('.page-header__acoes') as HTMLElement).getByRole('button', { name: 'Mais ações' })).toBeInTheDocument()
  })

  it('sem badges o título não ganha o contêiner de linha', () => {
    const { container } = renderHeader({ title: 'T' })

    expect(container.querySelector('.page-header__titulo-linha')).toBeNull()
  })

  it('ajudaSecao coloca o gatilho ao lado do título e não nas ações', () => {
    const { container } = renderHeader({
      title: 'Tarefas',
      ajudaSecao: 'tarefas',
      actions: <button type="button">Nova</button>,
    })

    const linha = container.querySelector('.page-header__titulo-linha') as HTMLElement
    expect(within(linha).getByRole('heading', { name: 'Tarefas' })).toBeInTheDocument()
    expect(within(linha).getByRole('button', { name: 'Ajuda sobre Tarefas' })).toBeInTheDocument()
    expect(
      within(container.querySelector('.page-header__acoes') as HTMLElement).queryByRole('button', {
        name: 'Ajuda sobre Tarefas',
      }),
    ).toBeNull()
  })

  it('combina voltar, badge, destaque, ação e menu sem duplicar o título', () => {
    renderHeader({
      title: 'Meta',
      voltar: { to: '/objetivos', rotulo: 'Voltar' },
      badges: <span>Ativo</span>,
      destaque: <span>40%</span>,
      actions: <button type="button">Editar</button>,
      menu: <button type="button">⋯</button>,
    })

    expect(screen.getAllByRole('heading', { name: 'Meta' })).toHaveLength(1)
    expect(screen.getByRole('link', { name: /voltar/i })).toBeInTheDocument()
    expect(screen.getByText('40%')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Editar' })).toBeInTheDocument()
  })
})
