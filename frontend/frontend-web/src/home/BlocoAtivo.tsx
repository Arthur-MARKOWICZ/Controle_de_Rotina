import { CheckIcon, StopIcon } from '@phosphor-icons/react'
import { useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react'

import {
  formatarTempoRestante,
  minutosExcedidos,
  minutosRestantes,
  type RelogioPausa,
} from '../execucao/data'
import type { PreferenciaPomodoro } from '../execucao/pomodoroPreference'
import { observarAlturaBlocoAtivo } from './blocoAtivoAltura'
import { PomodoroControles, type FasePomodoro } from './PomodoroControles'

type BlocoAtivoProps = {
  titulo: string
  duracaoMinutos: number
  /** `null` enquanto o início ainda não foi confirmado pela API. */
  iniciadoEm: string | null
  ocupado: boolean
  onConcluir: () => void
  onAbortar: () => void
  /** Classes da animação de conclusão (`classesConclusao`). */
  classeConclusao?: string
  /** Camadas visuais da conclusão (`ConclusaoEfeitos`). */
  efeitosConclusao?: ReactNode
  pausa?: RelogioPausa
  pomodoro?: {
    preferencia: PreferenciaPomodoro
    fase: FasePomodoro
    ciclosFocoFeitos: number
    segundosFocoNoCiclo: number
    segundosPausaDecorridos: number
    onAlternar: (ligado: boolean) => void
    onSalvarPreferencia: (proxima: PreferenciaPomodoro) => boolean
    onIniciarPausa: () => void
    onPularPausa: () => void
    onRetomarFoco: () => void
  }
}

function percentualDecorrido(duracaoMinutos: number, restantes: number): number {
  if (duracaoMinutos <= 0) {
    return 100
  }
  const decorrido = Math.max(0, duracaoMinutos - restantes)
  return Math.min(100, Math.round((decorrido / duracaoMinutos) * 100))
}

/** Relógio local: só este componente re-renderiza a cada segundo. */
function useAgora(ativo: boolean): Date {
  const [agora, setAgora] = useState(() => new Date())
  useEffect(() => {
    if (!ativo) {
      return
    }
    const id = window.setInterval(() => setAgora(new Date()), 1000)
    return () => window.clearInterval(id)
  }, [ativo])
  return agora
}

export function BlocoAtivo({
  titulo,
  duracaoMinutos,
  iniciadoEm,
  ocupado,
  onConcluir,
  onAbortar,
  classeConclusao = '',
  efeitosConclusao = null,
  pausa = {},
  pomodoro,
}: BlocoAtivoProps) {
  const agora = useAgora(iniciadoEm != null)
  const restantes = iniciadoEm
    ? minutosRestantes(iniciadoEm, duracaoMinutos, agora, pausa)
    : duracaoMinutos
  const excedidos = iniciadoEm ? minutosExcedidos(iniciadoEm, duracaoMinutos, agora, pausa) : 0
  const pct = percentualDecorrido(duracaoMinutos, restantes)
  const emPausa = Boolean(pausa.pausaAtiva)
  const barraRef = useRef<HTMLElement>(null)

  useLayoutEffect(() => {
    const barra = barraRef.current
    if (!barra) {
      return
    }
    return observarAlturaBlocoAtivo(barra)
  }, [])

  return (
    <section
      ref={barraRef}
      className={classeConclusao ? `bloco-ativo ${classeConclusao}` : 'bloco-ativo'}
      role="region"
      aria-label="Agora"
    >
      {efeitosConclusao}
      <div className="bloco-ativo__cabecalho">
        <div className="bloco-ativo__texto">
          <p className="bloco-ativo__rotulo">{emPausa ? 'Pausa Pomodoro' : 'Agora'}</p>
          <p className="bloco-ativo__titulo">{titulo}</p>
        </div>
        {excedidos > 0 ? (
          <p className="bloco-ativo__tempo bloco-ativo__tempo--excedido" aria-label="Tempo excedido">
            +{excedidos} min
          </p>
        ) : (
          <p className="bloco-ativo__tempo" aria-label="Tempo restante">
            {formatarTempoRestante(restantes)}
            <span className="bloco-ativo__tempo-rotulo"> restantes</span>
          </p>
        )}
      </div>
      <div
        className="bloco-ativo__progresso"
        role="progressbar"
        aria-valuenow={pct}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-label={`Progresso: ${pct}%`}
      >
        <div className="bloco-ativo__progresso-fill" style={{ width: `${pct}%` }} />
      </div>
      {pomodoro ? (
        <PomodoroControles
          preferencia={pomodoro.preferencia}
          fase={pomodoro.fase}
          ciclosFocoFeitos={pomodoro.ciclosFocoFeitos}
          segundosFocoNoCiclo={pomodoro.segundosFocoNoCiclo}
          segundosPausaDecorridos={pomodoro.segundosPausaDecorridos}
          ocupado={ocupado}
          onAlternar={pomodoro.onAlternar}
          onSalvarPreferencia={pomodoro.onSalvarPreferencia}
          onIniciarPausa={pomodoro.onIniciarPausa}
          onPularPausa={pomodoro.onPularPausa}
          onRetomarFoco={pomodoro.onRetomarFoco}
        />
      ) : null}
      <div className="bloco-ativo__acoes">
        <button
          type="button"
          className="btn btn--primary btn--touch"
          onClick={onConcluir}
          disabled={ocupado}
          aria-busy={ocupado}
          aria-label={`Concluir ${titulo}`}
        >
          <CheckIcon aria-hidden />
          Concluir
        </button>
        <button
          type="button"
          className="btn btn--ghost btn--danger btn--touch"
          onClick={onAbortar}
          disabled={ocupado}
          aria-label={`Abortar ${titulo}`}
        >
          <StopIcon aria-hidden />
          Abortar
        </button>
      </div>
    </section>
  )
}
