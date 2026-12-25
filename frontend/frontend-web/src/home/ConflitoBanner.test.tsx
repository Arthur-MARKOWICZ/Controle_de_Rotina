import { render as renderizar, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactElement } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

import { ConflitoBanner } from './ConflitoBanner'

const render = (ui: ReactElement) => renderizar(ui, { wrapper: MemoryRouter })

describe('ConflitoBanner', () => {
  it('T2: renderiza ação que dispara callback', async () => {
    const onAumentar = vi.fn()
    const user = userEvent.setup()

    render(
      <ConflitoBanner
        mensagem="Capacidade insuficiente"
        temConflito
        onAumentarCapacidade={onAumentar}
        onManterAssim={vi.fn()}
      />,
    )

    await user.click(screen.getByRole('button', { name: /aumentar capacidade de hoje/i }))
    expect(onAumentar).toHaveBeenCalledOnce()
  })

  it('não mostra ações quando temConflito é falso', () => {
    render(
      <ConflitoBanner
        mensagem="Tudo certo"
        temConflito={false}
        onAumentarCapacidade={vi.fn()}
        onManterAssim={vi.fn()}
      />,
    )
    expect(screen.queryByRole('button', { name: /aumentar capacidade/i })).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveAttribute('aria-label', 'Mensagem do plano')
  })

  it('Manter assim dispara callback e não aumenta capacidade', async () => {
    const onAumentar = vi.fn()
    const onManter = vi.fn()
    const user = userEvent.setup()
    render(
      <ConflitoBanner
        mensagem="Capacidade insuficiente"
        temConflito
        onAumentarCapacidade={onAumentar}
        onManterAssim={onManter}
      />,
    )
    await user.click(screen.getByRole('button', { name: /manter assim/i }))
    expect(onManter).toHaveBeenCalledOnce()
    expect(onAumentar).not.toHaveBeenCalled()
  })

  it('remover menor prioridade fica desabilitado enquanto removendo', async () => {
    const onRemover = vi.fn()
    const user = userEvent.setup()
    render(
      <ConflitoBanner
        mensagem="Capacidade insuficiente"
        temConflito
        onRemoverMenorPrioridade={onRemover}
        removendo
      />,
    )
    const botao = screen.getByRole('button', { name: /remover tarefa de menor prioridade/i })
    expect(botao).toBeDisabled()
    await user.click(botao)
    expect(onRemover).not.toHaveBeenCalled()
  })

  it('lista itens omitidos e adiciona', async () => {
    const onAdicionar = vi.fn()
    const user = userEvent.setup()
    const item = {
      tipo: 'TAREFA' as const,
      id: 't-9',
      titulo: 'Revisar API',
      duracaoMinutos: 45,
      motivo: 'SEM_CAPACIDADE',
    }
    render(
      <ConflitoBanner
        mensagem="Capacidade insuficiente"
        temConflito
        itensNaoAlocados={[item]}
        onAdicionarOmitido={onAdicionar}
      />,
    )
    expect(screen.getByRole('list', { name: /itens não alocados/i })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^adicionar$/i }))
    expect(onAdicionar).toHaveBeenCalledWith(item)
  })

  it('não lista omitidos sem conflito mesmo com itens', () => {
    render(
      <ConflitoBanner
        mensagem="Ok"
        temConflito={false}
        itensNaoAlocados={[
          { tipo: 'TAREFA', id: 't-9', titulo: 'Revisar API', duracaoMinutos: 45, motivo: 'SEM_CAPACIDADE' },
        ]}
      />,
    )
    expect(screen.queryByRole('list', { name: /itens não alocados/i })).not.toBeInTheDocument()
  })

  it('exibe a mensagem de conflito no alerta', () => {
    render(
      <ConflitoBanner
        mensagem="Capacidade insuficiente"
        temConflito
        onAumentarCapacidade={vi.fn()}
        onManterAssim={vi.fn()}
      />,
    )
    expect(screen.getByRole('status')).toHaveTextContent(/capacidade insuficiente/i)
  })

  const tarefa = { tipo: 'TAREFA' as const, id: 't-9', titulo: 'Revisar API', duracaoMinutos: 60, motivo: 'CAPACIDADE' }

  it('mostra quanto ficou fora, o prazo e o link da tarefa', () => {
    render(
      <ConflitoBanner
        mensagem="Não coube"
        temConflito
        itensNaoAlocados={[{ ...tarefa, minutosFora: 45, prazo: '2026-03-12' }]}
      />,
    )
    const lista = screen.getByRole('list', { name: /itens não alocados/i })
    expect(lista).toHaveTextContent('45min fora até o prazo 12/03')
    expect(within(lista).getByRole('link')).toHaveAttribute('href', '/tarefas/t-9')
  })

  it('sem prazo mostra só o que ficou fora', () => {
    render(
      <ConflitoBanner
        mensagem="Não coube"
        temConflito
        itensNaoAlocados={[{ ...tarefa, minutosFora: 45, prazo: null }]}
      />,
    )
    const lista = screen.getByRole('list', { name: /itens não alocados/i })
    expect(lista).toHaveTextContent('45min fora')
    expect(lista).not.toHaveTextContent(/prazo/i)
  })

  it('item sem dados de saldo mantém a duração, com o link', () => {
    render(<ConflitoBanner mensagem="Não coube" temConflito itensNaoAlocados={[tarefa]} />)
    const lista = screen.getByRole('list', { name: /itens não alocados/i })
    expect(lista).toHaveTextContent('1h · não coube na capacidade')
    expect(within(lista).getByRole('link')).toHaveAttribute('href', '/tarefas/t-9')
  })

  it('hábito omitido tem link para o hábito', () => {
    render(
      <ConflitoBanner
        mensagem="Não coube"
        temConflito
        itensNaoAlocados={[{ ...tarefa, tipo: 'HABITO', id: 'h-1', minutosFora: null, prazo: null }]}
      />,
    )
    expect(screen.getByRole('link')).toHaveAttribute('href', '/habitos/h-1')
  })

  it('sem conflito não há link de item', () => {
    render(<ConflitoBanner mensagem="Ok" temConflito={false} itensNaoAlocados={[tarefa]} />)
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
  })
})
