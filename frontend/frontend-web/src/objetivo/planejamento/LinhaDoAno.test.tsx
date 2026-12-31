import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it } from 'vitest'

import { LinhaDoAno } from './LinhaDoAno'
import {
  estadoInicial,
  planejamentoReducer,
  textoPeriodo,
  type PeriodoPlano,
} from './planejamento'

function Harness({ ano, hoje }: { ano: number; hoje: string }) {
  const [periodo, setPeriodo] = useState<PeriodoPlano>({ tipo: 'ANO' })
  return (
    <>
      <p>{textoPeriodo(periodo, ano)}</p>
      <LinhaDoAno
        rotulo="Ler"
        ano={ano}
        hojeIso={hoje}
        periodo={periodo}
        onMarcar={(mes) => {
          const base = estadoInicial(hoje, 'x')
          const estado = { ...base, metas: [{ ...base.metas[0], periodo }] }
          setPeriodo(planejamentoReducer(estado, { tipo: 'marcarMes', id: 'x', mes }).metas[0].periodo)
        }}
      />
    </>
  )
}

const mes = (nome: string) => screen.getByRole('button', { name: new RegExp(`^${nome}`) })

describe('LinhaDoAno', () => {
  it('mostra os 12 meses com nome completo e marca o intervalo', async () => {
    render(<Harness ano={2027} hoje="2026-12-31" />)

    expect(screen.getAllByRole('button')).toHaveLength(12)
    await userEvent.click(mes('março'))
    await userEvent.click(mes('agosto'))

    expect(screen.getByText('De março a agosto de 2027')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'abril, no período' })).toHaveAttribute('aria-pressed', 'true')
    expect(mes('setembro')).toHaveAttribute('aria-pressed', 'false')
  })

  it('tem um único mês no Tab e anda com as setas, Home e End', async () => {
    render(<Harness ano={2027} hoje="2026-12-31" />)

    await userEvent.tab()
    expect(mes('janeiro')).toHaveFocus()
    await userEvent.keyboard('{ArrowRight}{ArrowRight}')
    expect(mes('março')).toHaveFocus()
    await userEvent.keyboard('{ArrowDown}')
    expect(mes('setembro')).toHaveFocus()
    await userEvent.keyboard('{ArrowUp}{ArrowLeft}')
    expect(mes('fevereiro')).toHaveFocus()
    await userEvent.keyboard('{End}')
    expect(mes('dezembro')).toHaveFocus()
    await userEvent.keyboard('{ArrowRight}{Home}')
    expect(mes('janeiro')).toHaveFocus()
    await userEvent.tab()
    expect(document.body).toHaveFocus()
  })

  it('marca com Enter e Espaço sem usar o mouse', async () => {
    render(<Harness ano={2027} hoje="2026-12-31" />)

    await userEvent.tab()
    await userEvent.keyboard('{ArrowRight}{ArrowRight}{Enter}{ArrowRight}{ArrowRight} ')

    expect(screen.getByText('De março a maio de 2027')).toBeInTheDocument()
  })

  it('marcar de trás para frente ordena o intervalo', async () => {
    render(<Harness ano={2027} hoje="2026-12-31" />)

    await userEvent.click(mes('agosto'))
    await userEvent.click(mes('março'))

    expect(screen.getByText('De março a agosto de 2027')).toBeInTheDocument()
  })

  it('marcar fevereiro duas vezes em ano bissexto fica um mês só', async () => {
    render(<Harness ano={2028} hoje="2027-12-31" />)

    await userEvent.click(mes('fevereiro'))
    await userEvent.click(mes('fevereiro'))

    expect(screen.getByText('Fevereiro de 2028')).toBeInTheDocument()
  })

  it('não deixa escolher como fim um mês encerrado', async () => {
    render(<Harness ano={2027} hoje="2027-05-15" />)

    await userEvent.click(mes('janeiro'))
    expect(mes('abril')).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(mes('abril'))

    expect(screen.queryByText('De janeiro a abril de 2027')).not.toBeInTheDocument()
    expect(mes('maio')).not.toHaveAttribute('aria-disabled')
  })

  it('não passa do primeiro nem do último mês com as setas', async () => {
    render(<Harness ano={2027} hoje="2026-12-31" />)

    await userEvent.tab()
    await userEvent.keyboard('{ArrowLeft}{ArrowUp}')
    expect(mes('janeiro')).toHaveFocus()
    await userEvent.keyboard('{End}{ArrowRight}{ArrowDown}')

    expect(mes('dezembro')).toHaveFocus()
    expect(screen.getByText('Ano inteiro de 2027')).toBeInTheDocument()
  })
})
