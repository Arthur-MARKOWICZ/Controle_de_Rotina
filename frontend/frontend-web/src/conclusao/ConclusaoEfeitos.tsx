import type { TipoResultadoConclusaoHabito } from '../habito/resultadoConclusaoHabito'

type Props = {
  /** Ganho de XP desta conclusão; sem valor (ou 0) não mostra o "+N XP" flutuante. */
  xp?: number | null
  /** Selo de hábito ("Meta batida" / "Parcial 25/30 min"); tarefa e Finalizar não têm. */
  selo?: { tipo: TipoResultadoConclusaoHabito; rotulo: string } | null
  /** Movimento reduzido: sem varredura nem "+N XP" flutuante (o toast continua informando). */
  reduzido?: boolean
}

/** Camadas visuais da conclusão. O "+N XP" é decorativo; o selo é texto real. */
export function ConclusaoEfeitos({ xp, selo, reduzido = false }: Props) {
  const mostrarXp = !reduzido && xp != null && xp > 0
  return (
    <>
      {reduzido ? null : <span className="conclusao__varredura" aria-hidden="true" />}
      <svg className="conclusao__check" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
        <circle cx="12" cy="12" r="11" className="conclusao__check-fundo" />
        <path d="M7 12.5l3.2 3.2L17 8.8" pathLength="1" className="conclusao__check-traco" />
      </svg>
      {mostrarXp ? (
        <span className="conclusao__xp" aria-hidden="true">
          +{xp} XP
        </span>
      ) : null}
      {selo ? (
        <span
          className={`badge conclusao__selo conclusao__selo--${selo.tipo === 'PARCIAL' ? 'parcial' : 'meta'}`}
          aria-label={selo.rotulo}
        >
          {selo.rotulo}
        </span>
      ) : null}
    </>
  )
}
