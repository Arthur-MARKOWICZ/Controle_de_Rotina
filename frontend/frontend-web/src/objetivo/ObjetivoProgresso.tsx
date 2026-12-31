import type { ReactNode } from 'react'

import type { ObjetivoResponse } from './api/objetivoApi'
import { normalizarProgresso, rotuloCumprido } from './progressoObjetivo'

type Props = {
  titulo: string
  progresso: ObjetivoResponse['progresso'] | undefined
  /** `compacto` no card da lista, `destaque` no detalhe. */
  tamanho: 'compacto' | 'destaque'
  /** O que mostrar quando não há progresso a medir. Sem isso, não renderiza nada. */
  semProgresso?: ReactNode
  /** Encerrada diz só "cumprido"; ativa, "cumprido até hoje" (não é o total da meta). */
  encerrada?: boolean
}

/** Barra de progresso do objetivo, ponderada por tempo (percentual vindo da API). */
export function ObjetivoProgresso({ titulo, progresso, tamanho, semProgresso = null, encerrada = false }: Props) {
  const dados = normalizarProgresso(progresso)

  if (!dados) {
    return semProgresso ? (
      <p className={`objetivo-progresso objetivo-progresso--vazio objetivo-progresso--${tamanho}`}>
        {semProgresso}
      </p>
    ) : null
  }

  const cumprido = `${dados.pct}% ${rotuloCumprido(encerrada)}`

  return (
    <div className={`objetivo-progresso objetivo-progresso--${tamanho}`}>
      <div
        className="objetivo-progresso__track"
        role="progressbar"
        aria-label={`Progresso de ${titulo}`}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={dados.pct}
        aria-valuetext={`${cumprido}, ${dados.texto}`}
      >
        <div className="objetivo-progresso__fill" style={{ width: `${dados.pct}%` }} />
      </div>
      <p className="objetivo-progresso__legenda" aria-hidden="true">
        <strong>{dados.pct}%</strong> {rotuloCumprido(encerrada)} · {dados.texto}
      </p>
    </div>
  )
}
