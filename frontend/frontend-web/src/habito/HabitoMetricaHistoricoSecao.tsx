import { useCallback, useEffect, useId, useState } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import { formatarDataCurtaPtBr, formatarDiaSemanaCurto } from '../historico/formatacao'
import { buscarHistoricoMetrica, type HabitoMetricaHistoricoDia } from './api/habitoApi'
import { rotuloEstadoMetrica } from './metrica'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'ok'; dias: HabitoMetricaHistoricoDia[] }

type Props = {
  habitoId: string
  unidade?: string | null
}

/** Histórico dos últimos 84 dias de um hábito por quantidade: valor/meta, estado e XP. */
export function HabitoMetricaHistoricoSecao({ habitoId, unidade }: Props) {
  const tituloId = useId()
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [tentativa, setTentativa] = useState(0)

  const recarregar = useCallback(() => setTentativa((n) => n + 1), [])

  useEffect(() => {
    let ativo = true
    setEstado({ tipo: 'carregando' })
    buscarHistoricoMetrica(habitoId)
      .then((dias) => {
        if (ativo) {
          setEstado({ tipo: 'ok', dias })
        }
      })
      .catch((error: unknown) => {
        if (ativo) {
          setEstado({
            tipo: 'erro',
            mensagem:
              error instanceof Error && error.message
                ? error.message
                : 'Não foi possível carregar o histórico.',
          })
        }
      })
    return () => {
      ativo = false
    }
  }, [habitoId, tentativa])

  return (
    <section className="habito-historico" aria-labelledby={tituloId}>
      <h3 id={tituloId} className="habito-historico__titulo">
        Histórico
      </h3>
      {estado.tipo === 'carregando' ? (
        <p className="plano-dia-meta" role="status">
          Carregando histórico…
        </p>
      ) : null}
      {estado.tipo === 'erro' ? (
        <div className="habito-historico__erro">
          <InlineAlert>{estado.mensagem}</InlineAlert>
          <button type="button" className="btn btn--secondary btn--sm" onClick={recarregar}>
            Tentar de novo
          </button>
        </div>
      ) : null}
      {estado.tipo === 'ok' && estado.dias.length === 0 ? (
        <p className="habito-historico__vazio">Nenhum registro ainda.</p>
      ) : null}
      {estado.tipo === 'ok' && estado.dias.length > 0 ? (
        <ul className="habito-historico__lista">
          {estado.dias.map((dia) => {
            const rotulo = rotuloEstadoMetrica(dia.valor, dia.metaDia)
            const bateu = dia.valor >= dia.metaDia
            return (
              <li key={dia.data} className="habito-historico__item">
                <span className="habito-historico__data">
                  {formatarDiaSemanaCurto(dia.data)}, {formatarDataCurtaPtBr(dia.data)}
                </span>
                <span className="habito-historico__tempo">
                  {`${dia.valor}/${dia.metaDia}${unidade ? ` ${unidade}` : ''}`}
                </span>
                <span
                  className={
                    dia.superou
                      ? 'habito-historico__resultado habito-historico__resultado--superou'
                      : bateu
                        ? 'habito-historico__resultado habito-historico__resultado--ok'
                        : 'habito-historico__resultado habito-historico__resultado--falta'
                  }
                >
                  {`${rotulo} · +${dia.xp} XP`}
                </span>
              </li>
            )
          })}
        </ul>
      ) : null}
    </section>
  )
}
