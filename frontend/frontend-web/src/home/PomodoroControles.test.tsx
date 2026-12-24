import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { POMODORO_PADRAO } from '../execucao/pomodoroPreference'
import { PomodoroControles } from './PomodoroControles'

const base = {
  preferencia: POMODORO_PADRAO,
  fase: 'foco' as const,
  ciclosFocoFeitos: 0,
  segundosFocoNoCiclo: 0,
  segundosPausaDecorridos: 0,
  ocupado: false,
  onAlternar: vi.fn(),
  onSalvarPreferencia: vi.fn(() => true),
  onIniciarPausa: vi.fn(),
  onPularPausa: vi.fn(),
  onRetomarFoco: vi.fn(),
}

describe('PomodoroControles', () => {
  it('mostra o interruptor Pomodoro desligado por padrão', () => {
    render(<PomodoroControles {...base} />)
    expect(screen.getByRole('checkbox', { name: /pomodoro/i })).not.toBeChecked()
    expect(screen.queryByRole('button', { name: /configurar pomodoro/i })).not.toBeInTheDocument()
  })

  it('formulário fechado permanece oculto', async () => {
    const user = userEvent.setup()
    render(<PomodoroControles {...base} preferencia={{ ...POMODORO_PADRAO, ligado: true }} />)
    expect(screen.getByLabelText(/foco \(min\)/i)).not.toBeVisible()
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    expect(screen.getByLabelText(/foco \(min\)/i)).toBeVisible()
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    expect(screen.getByLabelText(/foco \(min\)/i)).not.toBeVisible()
  })

  it('oferece iniciar e pular pausa no fim do foco', async () => {
    const user = userEvent.setup()
    const onIniciarPausa = vi.fn()
    const onPularPausa = vi.fn()
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="oferecer-pausa"
        onIniciarPausa={onIniciarPausa}
        onPularPausa={onPularPausa}
      />,
    )
    await user.click(screen.getByRole('button', { name: /iniciar pausa pomodoro/i }))
    await user.click(screen.getByRole('button', { name: /pular pausa pomodoro/i }))
    expect(onIniciarPausa).toHaveBeenCalledOnce()
    expect(onPularPausa).toHaveBeenCalledOnce()
  })

  it('na pausa oferece retomar e encerrar', async () => {
    const user = userEvent.setup()
    const onRetomarFoco = vi.fn()
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="pausa"
        onRetomarFoco={onRetomarFoco}
      />,
    )
    await user.click(screen.getByRole('button', { name: /retomar foco pomodoro/i }))
    await user.click(screen.getByRole('button', { name: /encerrar pausa pomodoro/i }))
    expect(onRetomarFoco).toHaveBeenCalledTimes(2)
  })

  it('não salva configuração fora dos limites', async () => {
    const user = userEvent.setup()
    const onSalvarPreferencia = vi.fn(() => false)
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        onSalvarPreferencia={onSalvarPreferencia}
      />,
    )
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    const foco = screen.getByLabelText(/foco \(min\)/i)
    await user.clear(foco)
    await user.type(foco, '2')
    fireEvent.submit(screen.getByRole('button', { name: /salvar pomodoro/i }).closest('form')!)
    expect(onSalvarPreferencia).not.toHaveBeenCalled()
    expect(screen.getByRole('alert')).toHaveTextContent(/5–90/)
  })

  it('campo vazio não vira zero e não salva', async () => {
    const user = userEvent.setup()
    const onSalvarPreferencia = vi.fn(() => true)
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        onSalvarPreferencia={onSalvarPreferencia}
      />,
    )
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    await user.clear(screen.getByLabelText(/foco \(min\)/i))
    fireEvent.submit(screen.getByRole('button', { name: /salvar pomodoro/i }).closest('form')!)
    expect(screen.getByLabelText(/foco \(min\)/i)).toHaveValue(null)
    expect(onSalvarPreferencia).not.toHaveBeenCalled()
    expect(screen.getByRole('alert')).toHaveTextContent(/5–90/)
  })

  it('falha de persistência mostra erro distinto dos limites', async () => {
    const user = userEvent.setup()
    const onSalvarPreferencia = vi.fn(() => false)
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        onSalvarPreferencia={onSalvarPreferencia}
      />,
    )
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    fireEvent.submit(screen.getByRole('button', { name: /salvar pomodoro/i }).closest('form')!)
    expect(onSalvarPreferencia).toHaveBeenCalled()
    expect(screen.getByRole('alert')).toHaveTextContent(/não foi possível salvar/i)
  })

  it('ações ficam desabilitadas quando ocupado', () => {
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="oferecer-pausa"
        ocupado
      />,
    )
    expect(screen.getByRole('button', { name: /iniciar pausa pomodoro/i })).toBeDisabled()
    expect(screen.getByRole('button', { name: /pular pausa pomodoro/i })).toBeDisabled()
  })

  it('indica pausa longa no quarto ciclo', () => {
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="oferecer-pausa"
        ciclosFocoFeitos={3}
      />,
    )
    expect(screen.getByText(/pausa de 15 min/i)).toBeInTheDocument()
  })

  it('alternar chama onAlternar', async () => {
    const user = userEvent.setup()
    const onAlternar = vi.fn()
    render(<PomodoroControles {...base} onAlternar={onAlternar} />)
    await user.click(screen.getByRole('checkbox', { name: /pomodoro/i }))
    expect(onAlternar).toHaveBeenCalledWith(true)
  })

  it('configurar expõe aria-expanded e fecha com Escape devolvendo o foco', async () => {
    const user = userEvent.setup()
    render(<PomodoroControles {...base} preferencia={{ ...POMODORO_PADRAO, ligado: true }} />)
    const configurar = screen.getByRole('button', { name: /configurar pomodoro/i })
    expect(configurar).toHaveAttribute('aria-expanded', 'false')
    expect(configurar.getAttribute('aria-controls')).toBeTruthy()
    await user.click(configurar)
    expect(configurar).toHaveAttribute('aria-expanded', 'true')
    const form = screen.getByRole('button', { name: /salvar pomodoro/i }).closest('form')
    expect(configurar).toHaveAttribute('aria-controls', form?.id)
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('button', { name: /salvar pomodoro/i })).not.toBeInTheDocument()
    expect(configurar).toHaveFocus()
  })

  it('salvar move o foco para Configurar Pomodoro', async () => {
    const user = userEvent.setup()
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        onSalvarPreferencia={vi.fn(() => true)}
      />,
    )
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    await user.click(screen.getByRole('button', { name: /salvar pomodoro/i }))
    expect(screen.getByRole('button', { name: /configurar pomodoro/i })).toHaveFocus()
  })

  it('iniciar pausa move o foco para Retomar foco Pomodoro', async () => {
    const user = userEvent.setup()
    const { rerender } = render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="oferecer-pausa"
      />,
    )
    await user.click(screen.getByRole('button', { name: /iniciar pausa pomodoro/i }))
    rerender(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="pausa"
      />,
    )
    expect(screen.getByRole('button', { name: /retomar foco pomodoro/i })).toHaveFocus()
  })

  it('pular pausa move o foco para Configurar Pomodoro', async () => {
    const user = userEvent.setup()
    const { rerender } = render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="oferecer-pausa"
      />,
    )
    await user.click(screen.getByRole('button', { name: /pular pausa pomodoro/i }))
    rerender(
      <PomodoroControles {...base} preferencia={{ ...POMODORO_PADRAO, ligado: true }} fase="foco" />,
    )
    expect(screen.getByRole('button', { name: /configurar pomodoro/i })).toHaveFocus()
  })

  it('retomar e encerrar pausa devolvem o foco a Configurar Pomodoro', async () => {
    const user = userEvent.setup()
    const { rerender } = render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="pausa"
      />,
    )
    await user.click(screen.getByRole('button', { name: /retomar foco pomodoro/i }))
    rerender(
      <PomodoroControles {...base} preferencia={{ ...POMODORO_PADRAO, ligado: true }} fase="foco" />,
    )
    expect(screen.getByRole('button', { name: /configurar pomodoro/i })).toHaveFocus()

    rerender(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        fase="pausa"
      />,
    )
    await user.click(screen.getByRole('button', { name: /encerrar pausa pomodoro/i }))
    rerender(
      <PomodoroControles {...base} preferencia={{ ...POMODORO_PADRAO, ligado: true }} fase="foco" />,
    )
    expect(screen.getByRole('button', { name: /configurar pomodoro/i })).toHaveFocus()
  })

  it('erro de limite marca os campos com aria-invalid e describedby', async () => {
    const user = userEvent.setup()
    render(
      <PomodoroControles
        {...base}
        preferencia={{ ...POMODORO_PADRAO, ligado: true }}
        onSalvarPreferencia={vi.fn(() => true)}
      />,
    )
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    await user.clear(screen.getByLabelText(/foco \(min\)/i))
    fireEvent.submit(screen.getByRole('button', { name: /salvar pomodoro/i }).closest('form')!)
    const alerta = screen.getByRole('alert')
    expect(alerta).toHaveAttribute('id')
    expect(screen.getByLabelText(/foco \(min\)/i)).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText(/foco \(min\)/i)).toHaveAttribute('aria-describedby', alerta.id)
  })

  it('inputs de configuração usam o padrão field', async () => {
    const user = userEvent.setup()
    render(<PomodoroControles {...base} preferencia={{ ...POMODORO_PADRAO, ligado: true }} />)
    await user.click(screen.getByRole('button', { name: /configurar pomodoro/i }))
    expect(screen.getByLabelText(/foco \(min\)/i).closest('label')).toHaveClass('field')
  })

  it('Escape com configuração fechada não altera o estado', async () => {
    const user = userEvent.setup()
    render(<PomodoroControles {...base} preferencia={{ ...POMODORO_PADRAO, ligado: true }} />)
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('button', { name: /salvar pomodoro/i })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /configurar pomodoro/i })).toHaveAttribute(
      'aria-expanded',
      'false',
    )
  })

  it('deveUsarRotulosNeutrosQuandoPausadoComPomodoroDesligado', async () => {
    const user = userEvent.setup()
    const onRetomarFoco = vi.fn()
    render(<PomodoroControles {...base} fase="pausa" onRetomarFoco={onRetomarFoco} />)
    expect(screen.getByRole('status')).toHaveTextContent(/pausado/i)
    expect(screen.getByRole('status')).not.toHaveTextContent(/pomodoro/i)
    expect(screen.queryByRole('button', { name: /pomodoro/i })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^retomar$/i }))
    expect(onRetomarFoco).toHaveBeenCalledOnce()
  })

  it('deveFocarOInterruptorQuandoRetomaComPomodoroDesligado', async () => {
    const user = userEvent.setup()
    const { rerender } = render(<PomodoroControles {...base} fase="pausa" />)
    await user.click(screen.getByRole('button', { name: /^retomar$/i }))
    rerender(<PomodoroControles {...base} fase="foco" />)
    expect(screen.getByRole('checkbox', { name: /pomodoro/i })).toHaveFocus()
  })
})
