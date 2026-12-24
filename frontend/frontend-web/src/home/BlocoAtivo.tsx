import { ArrowsOutIcon, CheckIcon, StopIcon } from '@phosphor-icons/react'
import { useEffect, useLayoutEffect, useRef, type ReactNode } from 'react'
import { useLocation } from 'react-router-dom'

import { formatarTempoRestante, type RelogioPausa } from '../execucao/data'
import type { PreferenciaPomodoro } from '../execucao/pomodoroPreference'
import { useTempoBloco } from '../execucao/useTempoBloco'
import { tituloPorRota } from '../layout/documentTitle'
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
  onModoFoco?: () => void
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

export function BlocoAtivo({
  titulo,
  duracaoMinutos,
  iniciadoEm,
  ocupado,
  onConcluir,
  onAbortar,
  onModoFoco,
  classeConclusao = '',
  efeitosConclusao = null,
  pausa = {},
  pomodoro,
}: BlocoAtivoProps) {
  const { restantes, excedidos } = useTempoBloco(iniciadoEm, duracaoMinutos, pausa)
  const pct = percentualDecorrido(duracaoMinutos, restantes)
  const emPausa = Boolean(pausa.pausaAtiva)
  // Com o Pomodoro desligado, quem diz "Pausado" é a linha `role="status"` dos controles.
  const pausaPomodoro = emPausa && pomodoro?.preferencia.ligado !== false
  const barraRef = useRef<HTMLElement>(null)
  const { pathname } = useLocation()
  const tempoAba = emPausa
    ? 'Pausado'
    : excedidos > 0
      ? `+${excedidos} min`
      : formatarTempoRestante(restantes)
  const tituloAba = iniciadoEm ? `${tempoAba} · ${titulo}` : null

  // `pathname` nas deps: reaplica depois do `DocumentTitle` a cada troca de rota.
  useEffect(() => {
    if (!tituloAba) {
      return
    }
    document.title = tituloAba
    return () => {
      document.title = tituloPorRota(pathname)
    }
  }, [tituloAba, pathname])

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
          <p className="bloco-ativo__rotulo">{pausaPomodoro ? 'Pausa Pomodoro' : 'Agora'}</p>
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
        {onModoFoco ? (
          <button
            type="button"
            className="btn btn--ghost btn--touch"
            onClick={(event) => {
              // Safari não foca botão no clique; o modo foco devolve o foco a quem o tinha.
              event.currentTarget.focus()
              onModoFoco()
            }}
          >
            <ArrowsOutIcon aria-hidden />
            Modo foco
          </button>
        ) : null}
      </div>
    </section>
  )
}
