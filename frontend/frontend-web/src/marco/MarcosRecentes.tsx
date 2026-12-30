import { useRef } from 'react'

import { Skeleton } from '../feedback/Skeleton'
import type { MarcoResponse } from './api/marcoApi'
import { ErroMarcos } from './ErroMarcos'
import { MarcosLista } from './MarcosLista'
import type { Carga } from './useCarga'

const MAX_RECENTES = 5

type Props = {
  carga: Carga<MarcoResponse[]>
  onTentarDeNovo: () => void
  onVerTodos: () => void
}

/** Seção das visões Dia e Semana. Não aparece durante a primeira carga nem sem marcos. */
export function MarcosRecentes({ carga, onTentarDeNovo, onVerTodos }: Props) {
  const titulo = useRef<HTMLHeadingElement>(null)

  if ((carga.tipo === 'carregando' && !carga.repetindo) || (carga.tipo === 'pronto' && carga.dados.length === 0)) {
    return null
  }
  return (
    <section className="historico-card card" aria-labelledby="marcos-recentes-titulo">
      <header>
        <h2 id="marcos-recentes-titulo" ref={titulo} tabIndex={-1}>
          Marcos
        </h2>
        <p className="historico-periodo">Mais recentes · não muda com o período escolhido acima</p>
      </header>
      {carga.tipo === 'carregando' ? <Skeleton variant="historico-calibracao" /> : null}
      {carga.tipo === 'erro' ? (
        <ErroMarcos mensagem={carga.mensagem} titulo={titulo} onTentarDeNovo={onTentarDeNovo} />
      ) : null}
      {carga.tipo === 'pronto' ? (
        <>
          <MarcosLista marcos={carga.dados} limite={MAX_RECENTES} />
          {carga.dados.length > MAX_RECENTES ? (
            <button type="button" className="btn btn--secondary btn--sm marcos-ver-todos" onClick={onVerTodos}>
              Ver todos
            </button>
          ) : null}
        </>
      ) : null}
    </section>
  )
}
