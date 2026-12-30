import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import type { MarcoResponse } from './api/marcoApi'
import { MarcosLista } from './MarcosLista'

/** Do mais recente ao mais antigo, como a API devolve. */
const SEIS: MarcoResponse[] = [
  { tipo: 'SEMANAS_CUMPRIDAS', limite: 12, alcancadoEm: '2026-12-27', objetivoId: null, objetivoTitulo: null },
  { tipo: 'HORAS_OBJETIVO', limite: 50, alcancadoEm: '2026-12-23', objetivoId: 'o-1', objetivoTitulo: 'Inglês B2' },
  { tipo: 'SEMANAS_CUMPRIDAS', limite: 4, alcancadoEm: '2026-10-25', objetivoId: null, objetivoTitulo: null },
  { tipo: 'HORAS_OBJETIVO', limite: 10, alcancadoEm: '2026-10-07', objetivoId: 'o-1', objetivoTitulo: 'Inglês B2' },
  { tipo: 'HORAS_OBJETIVO', limite: 10, alcancadoEm: '2026-09-15', objetivoId: 'o-2', objetivoTitulo: 'Violão' },
  { tipo: 'SEMANAS_CUMPRIDAS', limite: 1, alcancadoEm: '2026-08-09', objetivoId: null, objetivoTitulo: null },
]

describe('MarcosLista', () => {
  it('sem limite mostra todos, na ordem recebida, com texto e data completa', () => {
    render(<MarcosLista marcos={SEIS} />)

    const itens = screen.getAllByRole('listitem')
    expect(itens).toHaveLength(6)
    expect(itens[0]).toHaveTextContent('12 semanas')
    expect(itens[0]).toHaveTextContent('27/12/2026')
    expect(itens[1]).toHaveTextContent('50h em Inglês B2')
    expect(itens[1]).toHaveTextContent('23/12/2026')
    expect(itens[5]).toHaveTextContent('09/08/2026')
  })

  it('com limite 5 corta o mais antigo de 6', () => {
    render(<MarcosLista marcos={SEIS} limite={5} />)

    expect(screen.getAllByRole('listitem')).toHaveLength(5)
    expect(screen.getByText(/Violão/)).toBeInTheDocument()
    expect(screen.queryByText(/09\/08\/2026/)).not.toBeInTheDocument()
  })

  it('com limite igual ao total mostra todos', () => {
    render(<MarcosLista marcos={SEIS.slice(0, 5)} limite={5} />)

    expect(screen.getAllByRole('listitem')).toHaveLength(5)
  })

  it('com um só marco mostra uma linha', () => {
    render(<MarcosLista marcos={[SEIS[5]]} limite={5} />)

    expect(screen.getAllByRole('listitem')).toHaveLength(1)
    expect(screen.getByRole('listitem')).toHaveTextContent(/1 semana(?!s)/)
  })

  it('lista vazia não mostra nenhum item', () => {
    render(<MarcosLista marcos={[]} />)

    expect(screen.queryByRole('listitem')).not.toBeInTheDocument()
  })

  it('distingue o mesmo limite de horas em objetivos diferentes', () => {
    render(<MarcosLista marcos={[SEIS[3], SEIS[4]]} />)

    const itens = screen.getAllByRole('listitem')
    expect(itens[0]).toHaveTextContent('10h em Inglês B2')
    expect(itens[1]).toHaveTextContent('10h em Violão')
  })

  it('mostra o título do objetivo como texto, sem interpretar HTML', () => {
    render(<MarcosLista marcos={[{ ...SEIS[1], objetivoTitulo: '<b>Inglês</b>' }]} />)

    expect(screen.getByRole('listitem')).toHaveTextContent('50h em <b>Inglês</b>')
  })

  it('não altera a lista recebida ao cortar', () => {
    const marcos = [...SEIS]

    render(<MarcosLista marcos={marcos} limite={2} />)

    expect(marcos).toEqual(SEIS)
  })
})
