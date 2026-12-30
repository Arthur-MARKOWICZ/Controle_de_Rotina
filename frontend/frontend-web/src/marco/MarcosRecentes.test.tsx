import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import type { MarcoResponse } from './api/marcoApi'
import { MarcosRecentes } from './MarcosRecentes'
import type { Carga } from './useCarga'

/** Marcos de horas de objetivos diferentes, um por dia, do mais recente ao mais antigo. */
function marcos(quantidade: number): MarcoResponse[] {
  return Array.from({ length: quantidade }, (_, i) => ({
    tipo: 'HORAS_OBJETIVO',
    limite: 10,
    alcancadoEm: `2026-12-${20 - i}`,
    objetivoId: `o-${i}`,
    objetivoTitulo: `Objetivo ${i + 1}`,
  }))
}

function montar(inicial: Carga<MarcoResponse[]>) {
  const onTentarDeNovo = vi.fn()
  const onVerTodos = vi.fn()
  const secao = (carga: Carga<MarcoResponse[]>) => (
    <MarcosRecentes carga={carga} onTentarDeNovo={onTentarDeNovo} onVerTodos={onVerTodos} />
  )
  const { container, rerender } = render(secao(inicial))
  return {
    container,
    onTentarDeNovo,
    onVerTodos,
    mudar: (carga: Carga<MarcoResponse[]>) => rerender(secao(carga)),
  }
}

describe('MarcosRecentes', () => {
  it('com 6 marcos mostra os 5 primeiros e Ver todos', async () => {
    const { onVerTodos } = montar({ tipo: 'pronto', dados: marcos(6) })

    expect(screen.getAllByRole('listitem')).toHaveLength(5)
    expect(screen.queryByText(/Objetivo 6/)).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Ver todos' }))
    expect(onVerTodos).toHaveBeenCalledOnce()
  })

  it('com 5 marcos mostra todos, sem Ver todos', () => {
    montar({ tipo: 'pronto', dados: marcos(5) })

    expect(screen.getAllByRole('listitem')).toHaveLength(5)
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('sem marcos não aparece', () => {
    const { container } = montar({ tipo: 'pronto', dados: [] })

    expect(container).toBeEmptyDOMElement()
  })

  it('na primeira carga não aparece', () => {
    const { container } = montar({ tipo: 'carregando' })

    expect(container).toBeEmptyDOMElement()
  })

  it('no erro mostra a mensagem e Tentar de novo, sem lista', async () => {
    const { onTentarDeNovo } = montar({ tipo: 'erro', mensagem: 'Marcos fora.' })

    expect(screen.getByRole('alert')).toHaveTextContent('Marcos fora.')
    expect(screen.queryByRole('list')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(onTentarDeNovo).toHaveBeenCalledOnce()
  })

  it('na nova tentativa a seção continua, com esqueleto e o foco no título', async () => {
    const { mudar } = montar({ tipo: 'erro', mensagem: 'Marcos fora.' })
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    mudar({ tipo: 'carregando', repetindo: true })

    expect(screen.getByRole('region', { name: 'Marcos' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Carregando')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Marcos' })).toHaveFocus()
  })

  it.each<[string, Carga<MarcoResponse[]>]>([
    ['dá certo', { tipo: 'pronto', dados: marcos(1) }],
    ['falha de novo', { tipo: 'erro', mensagem: 'Ainda fora.' }],
  ])('o foco continua no título quando a nova tentativa %s', async (_, resultado) => {
    const { mudar } = montar({ tipo: 'erro', mensagem: 'Marcos fora.' })
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    mudar({ tipo: 'carregando', repetindo: true })

    mudar(resultado)

    expect(screen.getByRole('heading', { name: 'Marcos' })).toHaveFocus()
  })
})
