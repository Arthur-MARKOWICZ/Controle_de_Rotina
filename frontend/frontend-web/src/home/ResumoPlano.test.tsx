import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { ResumoPlano } from './ResumoPlano'

const base = {
  barra: <p>barra de capacidade</p>,
  reservas: null,
  naoCouberam: 0,
  conflito: null,
  removidos: [] as string[],
  onDispensarRemovido: vi.fn(),
}

describe('ResumoPlano', () => {
  it('sem avisos mostra só a barra e nenhuma lista de chips', () => {
    render(<ResumoPlano {...base} />)

    expect(screen.getByText('barra de capacidade')).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Avisos do plano' })).not.toBeInTheDocument()
  })

  it('chip de reservas abre e fecha a explicação', async () => {
    const user = userEvent.setup()
    render(<ResumoPlano {...base} reservas="Reservas do projeto X: 2h" />)
    expect(screen.queryByRole('note')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Reservas aplicadas' }))
    expect(screen.getByRole('note')).toHaveTextContent('Reservas do projeto X: 2h')
    await user.click(screen.getByRole('button', { name: 'Reservas aplicadas' }))

    expect(screen.queryByRole('note')).not.toBeInTheDocument()
  })

  it('reservas vazias ou nulas não geram chip', () => {
    const { rerender } = render(<ResumoPlano {...base} reservas="" />)
    expect(screen.queryByRole('button', { name: 'Reservas aplicadas' })).not.toBeInTheDocument()
    rerender(<ResumoPlano {...base} reservas={undefined} />)
    expect(screen.queryByRole('button', { name: 'Reservas aplicadas' })).not.toBeInTheDocument()
  })

  it('itens que não couberam usam singular e plural', () => {
    const { rerender } = render(<ResumoPlano {...base} naoCouberam={1} />)
    expect(screen.getByText('1 item não coube')).toBeInTheDocument()
    rerender(<ResumoPlano {...base} naoCouberam={3} />)
    expect(screen.getByText('3 itens não couberam')).toBeInTheDocument()
  })

  it('chip de conflito reflete aberto e chama onAlternar', async () => {
    const user = userEvent.setup()
    const onAlternar = vi.fn()
    render(<ResumoPlano {...base} conflito={{ aberto: false, onAlternar }} />)

    const chip = screen.getByRole('button', { name: /conflito no plano/i })
    expect(chip).toHaveAttribute('aria-expanded', 'false')
    await user.click(chip)

    expect(onAlternar).toHaveBeenCalledTimes(1)
  })

  it('sem conflito não mostra o chip', () => {
    render(<ResumoPlano {...base} naoCouberam={2} />)

    expect(screen.queryByRole('button', { name: /conflito no plano/i })).not.toBeInTheDocument()
  })

  it('removidos viram chips dispensáveis, um por título', async () => {
    const user = userEvent.setup()
    const onDispensarRemovido = vi.fn()
    render(<ResumoPlano {...base} removidos={['Estudar', 'Ler']} onDispensarRemovido={onDispensarRemovido} />)

    expect(screen.getByText(/Removido: Estudar/)).toBeInTheDocument()
    expect(screen.getByText(/Removido: Ler/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Dispensar aviso de Ler' }))

    expect(onDispensarRemovido).toHaveBeenCalledWith('Ler')
  })

  it('lista de removidos vazia não gera chips', () => {
    render(<ResumoPlano {...base} removidos={[]} />)

    expect(screen.queryByText(/Removido:/)).not.toBeInTheDocument()
  })
})
