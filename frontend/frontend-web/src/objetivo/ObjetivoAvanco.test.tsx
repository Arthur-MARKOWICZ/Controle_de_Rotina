import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import { ObjetivoAvanco, textoAvanco } from './ObjetivoAvanco'

const ALVO = { valor: 12, unidade: 'livros', fonte: 'MANUAL', avanco: 5, percentual: 41, habitoId: null, habitoTitulo: null, habitoExcluido: false, ritmo: null } as const

function renderAvanco(parcial: Partial<{ avanco: number; percentual: number; valor: number }> = {}) {
  render(<ObjetivoAvanco titulo="Ler mais" alvo={{ ...ALVO, ...parcial }} tamanho="compacto" />)
  return screen.getByRole('progressbar', { name: 'Progresso de Ler mais' })
}

const largura = (barra: HTMLElement) => (barra.firstChild as HTMLElement).style.width

describe('ObjetivoAvanco', () => {
  it('mostra o avanço e anuncia o mesmo texto', () => {
    const barra = renderAvanco()

    expect(barra).toHaveAttribute('aria-valuenow', '41')
    expect(barra).toHaveAttribute('aria-valuetext', '5 de 12 livros')
    expect(largura(barra)).toBe('41%')
    expect(screen.getByText('5 de 12 livros')).toBeInTheDocument()
  })

  it('acima do alvo não corta o texto e deixa a barra cheia', () => {
    const barra = renderAvanco({ avanco: 13, percentual: 100 })

    expect(largura(barra)).toBe('100%')
    expect(screen.getByText('13 de 12 livros')).toBeInTheDocument()
  })

  it('sem avanço mostra a barra vazia', () => {
    expect(largura(renderAvanco({ avanco: 0, percentual: 0 }))).toBe('0%')
  })

  it.each([
    [130, '100'],
    [-5, '0'],
    [Number.NaN, '0'],
  ])('limita o percentual %s vindo da API', (percentual, esperado) => {
    expect(renderAvanco({ percentual })).toHaveAttribute('aria-valuenow', esperado)
  })

  it('separa milhares em pt-BR', () => {
    expect(textoAvanco({ ...ALVO, avanco: 3_000_000_000, valor: 10_000_000 })).toBe(
      '3.000.000.000 de 10.000.000 livros',
    )
  })
})

describe('ObjetivoAvanco: ritmo', () => {
  const comRitmo = (esperado: number, situacao: 'NO_RITMO' | 'ATRASADA', mostrar = true) =>
    render(
      <ObjetivoAvanco
        titulo="Ler mais"
        alvo={{ ...ALVO, ritmo: { esperado, situacao } }}
        tamanho="compacto"
        comRitmo={mostrar}
      />,
    )

  it('atrasada aparece em texto, com o esperado até hoje', () => {
    comRitmo(6, 'ATRASADA')

    expect(screen.getByText('Atrasada')).toBeInTheDocument()
    expect(screen.getByText(/esperado até hoje: 6 livros/)).toBeInTheDocument()
  })

  it('no ritmo aparece em texto, sem mudar o que a barra anuncia', () => {
    comRitmo(5, 'NO_RITMO')

    expect(screen.getByText('No ritmo')).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuetext', '5 de 12 livros')
    expect(screen.getByText('No ritmo').closest('[aria-hidden="true"]')).toBeNull()
  })

  it('meta encerrada não mostra ritmo', () => {
    comRitmo(6, 'ATRASADA', false)

    expect(screen.queryByText(/Atrasada|No ritmo|esperado até hoje/)).not.toBeInTheDocument()
  })

  it('sem ritmo na resposta não mostra texto sobre ele', () => {
    render(<ObjetivoAvanco titulo="Ler mais" alvo={ALVO} tamanho="destaque" comRitmo />)

    expect(screen.queryByText(/Atrasada|No ritmo|esperado até hoje/)).not.toBeInTheDocument()
  })

  it('esperado zero no primeiro dia é informado', () => {
    comRitmo(0, 'NO_RITMO')

    expect(screen.getByText(/esperado até hoje: 0 livros/)).toBeInTheDocument()
  })
})
