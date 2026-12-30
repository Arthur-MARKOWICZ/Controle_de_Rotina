import { useEffect, useRef } from 'react'

import { Skeleton } from '../feedback/Skeleton'
import { consultarSemanasCumpridas, type MarcoResponse } from './api/marcoApi'
import { ErroMarcos } from './ErroMarcos'
import { FaixaSemanas } from './FaixaSemanas'
import { MarcosLista } from './MarcosLista'
import { textoSemanasCumpridas } from './textoMarco'
import { useCarga, type Carga } from './useCarga'

type Props = {
  marcos: Carga<MarcoResponse[]>
  onTentarDeNovo: () => void
  /** Leva o foco ao título ao abrir, quando o botão que trouxe até aqui saiu da tela. */
  focarTitulo?: boolean
}

/** Visão Marcos do Histórico: total de semanas, faixa das últimas 26 e lista completa. */
export function VisaoMarcos({ marcos, onTentarDeNovo, focarTitulo = false }: Props) {
  const tituloSemanas = useRef<HTMLHeadingElement>(null)
  const tituloLista = useRef<HTMLHeadingElement>(null)
  const { carga: semanas, recarregar } = useCarga(
    consultarSemanasCumpridas,
    'Não foi possível carregar as semanas cumpridas.',
  )

  useEffect(() => {
    if (focarTitulo) {
      tituloSemanas.current?.focus()
    }
  }, [focarTitulo])

  return (
    <>
      <section className="historico-card card" aria-labelledby="marcos-semanas-titulo">
        <header>
          <h2 id="marcos-semanas-titulo" ref={tituloSemanas} tabIndex={-1}>
            {semanas.tipo === 'pronto' ? textoSemanasCumpridas(semanas.dados.total) : 'Semanas cumpridas'}
          </h2>
          <p className="historico-periodo">
            Últimas 26 semanas · cada coluna é uma semana, preenchida quando foi cumprida
          </p>
        </header>
        {semanas.tipo === 'carregando' ? <Skeleton variant="historico-calibracao" /> : null}
        {semanas.tipo === 'erro' ? (
          <ErroMarcos mensagem={semanas.mensagem} titulo={tituloSemanas} onTentarDeNovo={recarregar} />
        ) : null}
        {semanas.tipo === 'pronto' ? <FaixaSemanas semanas={semanas.dados.semanas} /> : null}
      </section>

      <section className="historico-card card" aria-labelledby="marcos-lista-titulo">
        <h2 id="marcos-lista-titulo" ref={tituloLista} tabIndex={-1}>
          Marcos
        </h2>
        {marcos.tipo === 'carregando' ? <Skeleton variant="historico-calibracao" /> : null}
        {marcos.tipo === 'erro' ? (
          <ErroMarcos mensagem={marcos.mensagem} titulo={tituloLista} onTentarDeNovo={onTentarDeNovo} />
        ) : null}
        {marcos.tipo === 'pronto' && marcos.dados.length > 0 ? <MarcosLista marcos={marcos.dados} /> : null}
        {marcos.tipo === 'pronto' && marcos.dados.length === 0 ? (
          <p className="historico-vazio">
            Seus marcos aparecem aqui. Uma semana é cumprida quando você conclui ao menos 80% dos minutos do plano
            aprovado, com plano em pelo menos 3 dias. As horas concluídas em cada objetivo também viram marcos.
          </p>
        ) : null}
      </section>
    </>
  )
}
