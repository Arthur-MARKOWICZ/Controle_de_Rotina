import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { Combobox, type ItemCombobox } from './Combobox'

const ITENS: ItemCombobox[] = [
  { id: '1', rotulo: 'dono/app' },
  { id: '2', rotulo: 'dono/site', desabilitado: true, motivoDesabilitado: 'Projeto Site' },
  { id: '3', rotulo: 'dono/api' },
]

function montar(extra: Partial<Parameters<typeof Combobox>[0]> = {}) {
  const onEscolher = vi.fn()
  render(<Combobox rotulo="Repositório" itens={ITENS} valor={null} onEscolher={onEscolher} {...extra} />)
  return onEscolher
}

describe('Combobox', () => {
  it('abre a lista ao focar e lista todos os itens', async () => {
    const user = userEvent.setup()
    montar()

    await user.click(screen.getByRole('combobox', { name: 'Repositório' }))

    expect(screen.getAllByRole('option')).toHaveLength(3)
  })

  it('filtra pelo texto digitado', async () => {
    const user = userEvent.setup()
    montar()

    await user.type(screen.getByRole('combobox'), 'ap')

    expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual(['dono/app', 'dono/api'])
  })

  it('setas movem a opção ativa e Enter escolhe', async () => {
    const user = userEvent.setup()
    const onEscolher = montar()
    await user.click(screen.getByRole('combobox'))

    await user.keyboard('{ArrowDown}{ArrowDown}{Enter}')

    expect(onEscolher).toHaveBeenCalledWith('3')
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('Esc fecha a lista sem escolher', async () => {
    const user = userEvent.setup()
    const onEscolher = montar()
    await user.click(screen.getByRole('combobox'))

    await user.keyboard('{Escape}')

    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
    expect(onEscolher).not.toHaveBeenCalled()
  })

  it('item desabilitado mostra o motivo e não é escolhido', async () => {
    const user = userEvent.setup()
    const onEscolher = montar()
    await user.click(screen.getByRole('combobox'))

    const opcao = screen.getByRole('option', { name: /dono\/site/ })
    expect(opcao).toHaveAttribute('aria-disabled', 'true')
    expect(opcao).toHaveTextContent('Projeto Site')
    await user.click(opcao)

    expect(onEscolher).not.toHaveBeenCalled()
    expect(screen.getByRole('listbox')).toBeInTheDocument()
  })

  it('sem resultado mostra o texto vazio e mantém o rodapé', async () => {
    const user = userEvent.setup()
    montar({ textoVazio: 'Nenhum repositório encontrado', rodape: <a href="https://github.com">Liberar no GitHub</a> })

    await user.type(screen.getByRole('combobox'), 'zzz')

    expect(screen.getByText('Nenhum repositório encontrado')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Liberar no GitHub' })).toBeInTheDocument()
  })

  it('escolher com o mouse chama onEscolher e limpa a busca', async () => {
    const user = userEvent.setup()
    const onEscolher = montar()
    await user.type(screen.getByRole('combobox'), 'api')

    await user.click(screen.getByRole('option', { name: 'dono/api' }))

    expect(onEscolher).toHaveBeenCalledWith('3')
    expect(screen.getByRole('combobox')).toHaveValue('')
  })

  it('mostra o item escolhido como placeholder quando fechado e marca aria-selected', async () => {
    const user = userEvent.setup()
    montar({ valor: '1' })
    expect(screen.getByRole('combobox')).toHaveAttribute('placeholder', 'dono/app')

    await user.click(screen.getByRole('combobox'))

    expect(screen.getByRole('option', { name: 'dono/app' })).toHaveAttribute('aria-selected', 'true')
  })

  it('Tab fecha o painel e limpa a busca', async () => {
    const user = userEvent.setup()
    montar()
    await user.type(screen.getByRole('combobox'), 'ap')
    expect(screen.getByRole('listbox')).toBeInTheDocument()

    await user.tab()

    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
    expect(screen.getByRole('combobox')).toHaveValue('')
  })

  it('aria-controls só existe com o painel aberto', async () => {
    const user = userEvent.setup()
    montar()
    const campo = screen.getByRole('combobox')
    expect(campo).not.toHaveAttribute('aria-controls')

    await user.click(campo)

    expect(campo).toHaveAttribute('aria-controls', screen.getByRole('listbox').id)
  })

  it('itens encolhendo com o painel aberto: Enter escolhe o último existente, nunca indefinido', async () => {
    const user = userEvent.setup()
    const onEscolher = vi.fn()
    const { rerender } = render(<Combobox rotulo="Repositório" itens={ITENS} valor={null} onEscolher={onEscolher} />)
    await user.click(screen.getByRole('combobox'))
    await user.keyboard('{ArrowDown}{ArrowDown}')
    expect(screen.getAllByRole('option')[2]).toHaveClass('combobox__opcao--ativa')

    rerender(<Combobox rotulo="Repositório" itens={ITENS.slice(0, 1)} valor={null} onEscolher={onEscolher} />)
    expect(screen.getAllByRole('option')[0]).toHaveClass('combobox__opcao--ativa')
    await user.keyboard('{Enter}')

    expect(onEscolher).toHaveBeenCalledWith('1')
  })

  it('lista que fica vazia: Enter não escolhe e não há descendente ativo', async () => {
    const user = userEvent.setup()
    const onEscolher = vi.fn()
    const { rerender } = render(<Combobox rotulo="Repositório" itens={ITENS} valor={null} onEscolher={onEscolher} />)
    await user.click(screen.getByRole('combobox'))
    await user.keyboard('{ArrowDown}')

    rerender(<Combobox rotulo="Repositório" itens={[]} valor={null} onEscolher={onEscolher} />)
    await user.keyboard('{Enter}')

    expect(onEscolher).not.toHaveBeenCalled()
    expect(screen.getByRole('combobox')).not.toHaveAttribute('aria-activedescendant')
  })

  it('clicar num botão do rodapé não fecha o painel antes do clique', async () => {
    const user = userEvent.setup()
    const aoClicar = vi.fn()
    montar({ rodape: <button type="button" onClick={aoClicar}>Atualizar</button> })
    await user.click(screen.getByRole('combobox'))

    await user.click(screen.getByRole('button', { name: 'Atualizar' }))

    expect(aoClicar).toHaveBeenCalledTimes(1)
  })
})
