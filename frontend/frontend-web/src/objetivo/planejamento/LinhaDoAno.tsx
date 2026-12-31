import { useRef, useState, type KeyboardEvent } from 'react'

import { mesBloqueado, MESES, type PeriodoPlano } from './planejamento'

type Props = {
  /** Nome da meta, para o grupo de meses. */
  rotulo: string
  ano: number
  hojeIso: string
  periodo: PeriodoPlano
  onMarcar: (mes: number) => void
}

/** Mesmo corte do CSS: 6 colunas, 4 no celular. */
function colunas(): number {
  return window.matchMedia?.('(max-width: 600px)')?.matches ? 4 : 6
}

/** Os 12 meses como botões; só um entra no Tab e as setas movem o foco. */
export function LinhaDoAno({ rotulo, ano, hojeIso, periodo, onMarcar }: Props) {
  const [foco, setFoco] = useState(0)
  const botoes = useRef<(HTMLButtonElement | null)[]>([])

  function aoTeclar(event: KeyboardEvent, indice: number) {
    const passo: Record<string, number> = {
      ArrowLeft: indice - 1,
      ArrowRight: indice + 1,
      ArrowUp: indice - colunas(),
      ArrowDown: indice + colunas(),
      Home: 0,
      End: 11,
    }
    const destino = passo[event.key]
    if (destino == null) {
      return
    }
    event.preventDefault()
    if (destino >= 0 && destino <= 11) {
      botoes.current[destino]?.focus()
    }
  }

  return (
    <div className="linha-do-ano" role="group" aria-label={`Meses de ${rotulo}`}>
      {MESES.map((nome, indice) => {
        const mes = indice + 1
        const marcado =
          periodo.tipo === 'MESES' && mes >= periodo.inicio && mes <= (periodo.fim ?? periodo.inicio)
        // `aria-disabled`, e não `disabled`, para as setas ainda passarem por ele.
        const bloqueado = mesBloqueado(periodo, mes, ano, hojeIso)
        return (
          <button
            key={nome}
            ref={(el) => {
              botoes.current[indice] = el
            }}
            type="button"
            className={marcado ? 'linha-do-ano__mes linha-do-ano__mes--marcado' : 'linha-do-ano__mes'}
            aria-label={marcado ? `${nome}, no período` : nome}
            aria-pressed={marcado}
            aria-disabled={bloqueado || undefined}
            tabIndex={indice === foco ? 0 : -1}
            onFocus={() => setFoco(indice)}
            onKeyDown={(e) => aoTeclar(e, indice)}
            onClick={() => {
              if (!bloqueado) {
                onMarcar(mes)
              }
            }}
          >
            {nome.slice(0, 3)}
          </button>
        )
      })}
    </div>
  )
}
