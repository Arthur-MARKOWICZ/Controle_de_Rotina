import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import type { MarcoResponse } from './api/marcoApi'
import { MarcosDoPeriodo } from './MarcosDoPeriodo'

function semanas(limite: number, alcancadoEm: string): MarcoResponse {
  return { tipo: 'SEMANAS_CUMPRIDAS', limite, alcancadoEm, objetivoId: null, objetivoTitulo: null }
}

function horas(limite: number, alcancadoEm: string, objetivoTitulo: string): MarcoResponse {
  return { tipo: 'HORAS_OBJETIVO', limite, alcancadoEm, objetivoId: `id-${objetivoTitulo}`, objetivoTitulo }
}

describe('MarcosDoPeriodo', () => {
  it('mostra uma linha por marco da semana, com o texto e a data', () => {
    const { container } = render(
      <MarcosDoPeriodo
        marcos={[semanas(12, '2026-12-27'), horas(50, '2026-12-23', 'Inglês B2')]}
        inicio="2026-12-21"
        fim="2026-12-27"
      />,
    )

    expect(container).toHaveTextContent('12 semanas cumpridas · marco de 27/12')
    expect(container).toHaveTextContent('50h em Inglês B2 · marco de 23/12')
  })

  it('usa o singular no marco de 1 semana', () => {
    const { container } = render(
      <MarcosDoPeriodo marcos={[semanas(1, '2026-12-27')]} inicio="2026-12-27" fim="2026-12-27" />,
    )

    expect(container).toHaveTextContent('1 semana cumprida · marco de 27/12')
  })

  it('inclui os dois limites do período: segunda e domingo', () => {
    const { container } = render(
      <MarcosDoPeriodo
        marcos={[semanas(4, '2026-12-27'), horas(10, '2026-12-21', 'Violão')]}
        inicio="2026-12-21"
        fim="2026-12-27"
      />,
    )

    expect(container).toHaveTextContent('marco de 27/12')
    expect(container).toHaveTextContent('marco de 21/12')
  })

  it('marco de domingo não aparece na semana que começa na segunda seguinte', () => {
    const { container } = render(
      <MarcosDoPeriodo marcos={[semanas(12, '2026-12-27')]} inicio="2026-12-28" fim="2027-01-03" />,
    )

    expect(container).toBeEmptyDOMElement()
  })

  it('marco da segunda seguinte não aparece na semana anterior', () => {
    const { container } = render(
      <MarcosDoPeriodo marcos={[horas(10, '2026-12-28', 'Violão')]} inicio="2026-12-21" fim="2026-12-27" />,
    )

    expect(container).toBeEmptyDOMElement()
  })

  it('não confunde o mesmo dia e mês de outro ano', () => {
    const { container } = render(
      <MarcosDoPeriodo marcos={[semanas(12, '2025-12-27')]} inicio="2026-12-21" fim="2026-12-27" />,
    )

    expect(container).toBeEmptyDOMElement()
  })

  it('sem marcos não reserva espaço', () => {
    const { container } = render(<MarcosDoPeriodo marcos={[]} inicio="2026-12-21" fim="2026-12-27" />)

    expect(container).toBeEmptyDOMElement()
    expect(screen.queryByText(/marco/i)).not.toBeInTheDocument()
  })
})
