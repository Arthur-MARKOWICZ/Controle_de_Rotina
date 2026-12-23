import { formatarCapacidadeMinutos } from '../planner/data'

/** Explica em texto por que a capacidade do dia diminuiu. */
export function AvisoOcupacao({ minutos }: { minutos: number }) {
  return (
    <p className="plano-dia-reservas-hint" role="note">
      {formatarCapacidadeMinutos(minutos)} descontada por compromissos no Google
    </p>
  )
}
