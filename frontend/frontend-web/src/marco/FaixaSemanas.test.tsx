import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import { adicionarDiasIso, formatarIntervaloSemana } from '../capacidade/semana'
import { FaixaSemanas } from './FaixaSemanas'

const ULTIMA = '2026-12-21'

/** 26 semanas, da mais antiga (29/06) à mais recente (21/12). */
function semanas(cumpridas: string[]) {
  return Array.from({ length: 26 }, (_, i) => {
    const inicio = adicionarDiasIso(ULTIMA, (i - 25) * 7)
    return { inicio, cumprida: cumpridas.includes(inicio) }
  })
}

/** Linhas da tabela equivalente, sem o cabeçalho. */
function linhas(): HTMLElement[] {
  return within(screen.getByRole('table', { name: /semanas/i }))
    .getAllByRole('row')
    .slice(1)
}

describe('FaixaSemanas', () => {
  it('tem tabela equivalente com as 26 semanas, da mais antiga à mais recente', () => {
    render(<FaixaSemanas semanas={semanas([ULTIMA])} />)

    expect(linhas()).toHaveLength(26)
    expect(linhas()[0]).toHaveTextContent(formatarIntervaloSemana('2026-06-29'))
    expect(linhas()[25]).toHaveTextContent(formatarIntervaloSemana(ULTIMA))
  })

  it('anuncia em texto se cada semana foi cumprida', () => {
    render(<FaixaSemanas semanas={semanas([ULTIMA])} />)

    expect(within(linhas()[25]).getByText('Cumprida')).toBeInTheDocument()
    expect(within(linhas()[24]).getByText('Não cumprida')).toBeInTheDocument()
  })

  it('mostra as 26 semanas quando nenhuma foi cumprida', () => {
    render(<FaixaSemanas semanas={semanas([])} />)

    expect(screen.getAllByText('Não cumprida')).toHaveLength(26)
    expect(screen.queryByText('Cumprida')).not.toBeInTheDocument()
  })

  it('mostra as 26 semanas quando todas foram cumpridas', () => {
    render(<FaixaSemanas semanas={semanas(semanas([]).map((s) => s.inicio))} />)

    expect(screen.getAllByText('Cumprida')).toHaveLength(26)
    expect(screen.queryByText('Não cumprida')).not.toBeInTheDocument()
  })

  it('mantém o período certo na semana que cruza o ano', () => {
    render(<FaixaSemanas semanas={[{ inicio: '2025-12-29', cumprida: true }]} />)

    expect(linhas()).toHaveLength(1)
    expect(linhas()[0]).toHaveTextContent('29 dez – 4 jan')
  })

  it('esconde o desenho do leitor de tela, mas não a tabela', () => {
    const { container } = render(<FaixaSemanas semanas={semanas([ULTIMA])} />)

    expect(container.querySelector('[aria-hidden="true"]')).not.toBeNull()
    expect(screen.getByRole('table', { name: /semanas/i }).closest('[aria-hidden="true"]')).toBeNull()
  })

  it('a classe visually-hidden fica em volta da tabela, que sozinha não encolhe', () => {
    render(<FaixaSemanas semanas={semanas([])} />)

    const tabela = screen.getByRole('table', { name: /semanas/i })
    expect(tabela).not.toHaveClass('visually-hidden')
    expect(tabela.parentElement).toHaveClass('visually-hidden')
  })

  it('agrupa as semanas pelo mês em que começam e só nomeia meses com 3 ou mais', () => {
    const { container } = render(<FaixaSemanas semanas={semanas([])} />)

    const meses = [...container.querySelectorAll<HTMLElement>('.marcos-faixa__mes')]
    expect(meses.map((mes) => [mes.textContent, mes.style.gridColumn])).toEqual([
      ['', 'span 1'], // junho: só a semana de 29/06
      ['jul', 'span 4'],
      ['ago', 'span 5'],
      ['set', 'span 4'],
      ['out', 'span 4'],
      ['nov', 'span 5'],
      ['dez', 'span 3'],
    ])
  })

  it('não nomeia mês com 2 semanas nem junta o mesmo mês de anos diferentes', () => {
    const inicios = ['2025-12-22', '2025-12-29', '2026-12-07', '2026-12-14', '2026-12-21']
    const { container } = render(<FaixaSemanas semanas={inicios.map((inicio) => ({ inicio, cumprida: false }))} />)

    const meses = [...container.querySelectorAll<HTMLElement>('.marcos-faixa__mes')]
    expect(meses.map((mes) => [mes.textContent, mes.style.gridColumn])).toEqual([
      ['', 'span 2'],
      ['dez', 'span 3'],
    ])
  })

  it('sem semanas não quebra nem inventa linhas', () => {
    render(<FaixaSemanas semanas={[]} />)

    expect(screen.queryByText('Cumprida')).not.toBeInTheDocument()
    expect(screen.queryByText('Não cumprida')).not.toBeInTheDocument()
  })
})
