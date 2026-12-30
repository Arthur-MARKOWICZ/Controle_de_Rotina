import type { MarcoResponse } from './api/marcoApi'
import { chaveMarco, textoMarco } from './textoMarco'

type Props = {
  marcos: MarcoResponse[]
  /** Primeiro e último dia do período (YYYY-MM-DD, inclusivos). */
  inicio: string
  fim: string
}

/** Pé do card de resumo: uma linha por marco alcançado no período, ou nada. */
export function MarcosDoPeriodo({ marcos, inicio, fim }: Props) {
  const doPeriodo = marcos.filter(({ alcancadoEm }) => alcancadoEm >= inicio && alcancadoEm <= fim)
  if (doPeriodo.length === 0) {
    return null
  }
  return (
    <div className="marcos-periodo">
      {doPeriodo.map((marco) => {
        const [, mes, dia] = marco.alcancadoEm.split('-')
        return (
          <p key={chaveMarco(marco)}>
            <strong>{textoMarco(marco)}</strong>{' '}
            <span className="marcos-periodo__data">
              · marco de {dia}/{mes}
            </span>
          </p>
        )
      })}
    </div>
  )
}
