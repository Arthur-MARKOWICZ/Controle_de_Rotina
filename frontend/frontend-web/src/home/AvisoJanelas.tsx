import { formatarCapacidadeMinutos } from '../planner/data'

/** Explica em texto quanto da capacidade declarada não cabe nas janelas de horário. */
export function AvisoJanelas({ minutos }: { minutos: number }) {
  return (
    <p className="plano-dia-reservas-hint" role="note">
      {formatarCapacidadeMinutos(minutos)} da capacidade ficou fora das janelas de horário
    </p>
  )
}
