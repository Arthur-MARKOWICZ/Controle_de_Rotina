import { act, render as renderizar, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { type ReactElement } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { POMODORO_PADRAO } from '../execucao/pomodoroPreference'
import { BLOCO_ATIVO_ALTURA_VAR, limparAlturaBlocoAtivo } from './blocoAtivoAltura'
import { BlocoAtivo } from './BlocoAtivo'

function iniciadoHa(minutos: number): string {
  return new Date(Date.now() - minutos * 60_000).toISOString()
}

const render = (ui: ReactElement) => renderizar(ui, { wrapper: MemoryRouter })

describe('BlocoAtivo (T3)', () => {
  afterEach(() => {
    vi.useRealTimers()
    limparAlturaBlocoAtivo()
  })

  it('destaca bloco em andamento com tempo restante e progresso', () => {
    render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={60}
        iniciadoEm={iniciadoHa(28)}
        ocupado={false}
        onConcluir={() => undefined}
        onAbortar={() => undefined}
      />,
    )

    expect(screen.getByRole('region', { name: /agora/i })).toHaveTextContent(/agora\s*estudar spring/i)
    expect(screen.getByLabelText(/tempo restante/i)).toHaveTextContent(/32min/i)

    const bar = screen.getByRole('progressbar')
    expect(bar).toHaveAttribute('aria-valuenow', '47')
  })

  it('dispara Concluir e Abortar', async () => {
    const onConcluir = vi.fn()
    const onAbortar = vi.fn()
    const user = userEvent.setup()

    render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={60}
        iniciadoEm={iniciadoHa(28)}
        ocupado={false}
        onConcluir={onConcluir}
        onAbortar={onAbortar}
      />,
    )

    await user.click(screen.getByRole('button', { name: /concluir estudar spring/i }))
    await user.click(screen.getByRole('button', { name: /abortar estudar spring/i }))

    expect(onConcluir).toHaveBeenCalledOnce()
    expect(onAbortar).toHaveBeenCalledOnce()
  })

  it('ícones das ações são decorativos (T5)', () => {
    render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={60}
        iniciadoEm={iniciadoHa(28)}
        ocupado={false}
        onConcluir={() => undefined}
        onAbortar={() => undefined}
      />,
    )

    for (const nome of [/concluir estudar spring/i, /abortar estudar spring/i]) {
      const icone = screen.getByRole('button', { name: nome }).querySelector('svg')
      expect(icone).toHaveAttribute('aria-hidden', 'true')
    }
  })

  it('T11: cronômetro local decrementa e mostra +N min ao estourar', () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-10-20T14:58:00.000Z'))

    render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={60}
        iniciadoEm="2026-10-20T14:00:00.000Z"
        ocupado={false}
        onConcluir={() => undefined}
        onAbortar={() => undefined}
      />,
    )

    expect(screen.getByLabelText(/tempo restante/i)).toHaveTextContent(/2min/)

    act(() => {
      vi.advanceTimersByTime(60_000)
    })
    expect(screen.getByLabelText(/tempo restante/i)).toHaveTextContent(/1min/)

    act(() => {
      vi.advanceTimersByTime(3 * 60_000)
    })
    expect(screen.queryByLabelText(/tempo restante/i)).not.toBeInTheDocument()
    expect(screen.getByLabelText(/tempo excedido/i)).toHaveTextContent('+2 min')
  })

  it('deveDesabilitarAcoesQuandoOcupado', async () => {
    const onConcluir = vi.fn()
    const onAbortar = vi.fn()
    const user = userEvent.setup()

    render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={60}
        iniciadoEm={iniciadoHa(10)}
        ocupado
        onConcluir={onConcluir}
        onAbortar={onAbortar}
      />,
    )

    const concluir = screen.getByRole('button', { name: /concluir estudar spring/i })
    const abortar = screen.getByRole('button', { name: /abortar estudar spring/i })
    expect(concluir).toBeDisabled()
    expect(abortar).toBeDisabled()
    await user.click(concluir)
    await user.click(abortar)
    expect(onConcluir).not.toHaveBeenCalled()
    expect(onAbortar).not.toHaveBeenCalled()
  })

  it('deveMostrarDuracaoIntegralQuandoInicioAindaNulo', () => {
    render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={60}
        iniciadoEm={null}
        ocupado={false}
        onConcluir={() => undefined}
        onAbortar={() => undefined}
      />,
    )

    expect(screen.getByLabelText(/tempo restante/i)).toHaveTextContent(/1h/)
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '0')
    expect(screen.queryByLabelText(/tempo excedido/i)).not.toBeInTheDocument()
  })

  it('deveMarcarProgressoCheioQuandoDuracaoZero', () => {
    render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={0}
        iniciadoEm={iniciadoHa(1)}
        ocupado={false}
        onConcluir={() => undefined}
        onAbortar={() => undefined}
      />,
    )

    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '100')
  })

  it('publica a altura da barra em --bloco-ativo-altura', () => {
    const { unmount } = render(
      <BlocoAtivo
        titulo="Estudar Spring"
        duracaoMinutos={60}
        iniciadoEm={iniciadoHa(10)}
        ocupado={false}
        onConcluir={() => undefined}
        onAbortar={() => undefined}
      />,
    )

    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toMatch(/px$/)
    unmount()
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('')
  })
})

describe('BlocoAtivo pausado', () => {
  it.each([
    [false, 1, 0],
    [true, 0, 1],
  ])('deveNaoRepetirRotuloQuandoPomodoroLigado=%s', (ligado, pausados, pausaPomodoro) => {
    render(
      <BlocoAtivo
        titulo="Estudar"
        duracaoMinutos={60}
        iniciadoEm={iniciadoHa(5)}
        ocupado={false}
        onConcluir={vi.fn()}
        onAbortar={vi.fn()}
        pausa={{ pausaAtiva: true, pausaIniciadaEm: new Date().toISOString() }}
        pomodoro={{
          preferencia: { ...POMODORO_PADRAO, ligado },
          fase: 'pausa',
          ciclosFocoFeitos: 0,
          segundosFocoNoCiclo: 0,
          segundosPausaDecorridos: 0,
          onAlternar: vi.fn(),
          onSalvarPreferencia: vi.fn(() => true),
          onIniciarPausa: vi.fn(),
          onPularPausa: vi.fn(),
          onRetomarFoco: vi.fn(),
        }}
      />,
    )
    expect(screen.queryAllByText('Pausado')).toHaveLength(pausados)
    expect(screen.queryAllByText('Pausa Pomodoro')).toHaveLength(pausaPomodoro)
  })
})
