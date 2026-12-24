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
})
