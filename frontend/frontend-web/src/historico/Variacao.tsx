import { ArrowDownIcon, ArrowUpIcon } from '@phosphor-icons/react'

import { formatarVariacaoPercentual, variacaoPercentual } from './variacao'

/** Chip de variação percentual com seta (alta/queda) e cor por tendência. */
export function Variacao({ atual, anterior }: { atual: number; anterior: number }) {
  const variacao = variacaoPercentual(atual, anterior)
  const tendencia = variacao == null || variacao === 0 ? 'estavel' : variacao > 0 ? 'alta' : 'queda'
  return (
    <span className={`historico-variacao historico-variacao--${tendencia}`}>
      {tendencia === 'alta' ? <ArrowUpIcon aria-hidden weight="bold" /> : null}
      {tendencia === 'queda' ? <ArrowDownIcon aria-hidden weight="bold" /> : null}
      {formatarVariacaoPercentual(variacao)}
    </span>
  )
}
