import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { PageHeader } from '../../layout/PageHeader'
import {
  buscarPanoramaHabitos,
  type ClassificacaoHabito,
  type HabitoPanorama,
} from '../api/habitoApi'

const ROTULO: Record<ClassificacaoHabito, string> = {
  EM_DIA: 'Em dia',
  ATENCAO: 'Atenção',
  PARADO: 'Parado',
}

const MENSAGEM_ERRO = 'Não foi possível carregar o histórico dos hábitos.'

function explicacao(h: HabitoPanorama): string {
  const aderencia = h.aderencia14d == null ? 'sem dias previstos ainda' : `aderência ${h.aderencia14d}%`
  if (h.classificacao === 'PARADO') {
    return `Parado há ${h.diasSemCumprimento} dias · ${aderencia}`
  }
  if (
    h.classificacao === 'ATENCAO' &&
    h.aderencia14d != null &&
    h.aderenciaAnterior14d != null &&
    h.aderencia14d >= 50
  ) {
    return `Atenção · aderência caiu de ${h.aderenciaAnterior14d}% para ${h.aderencia14d}%`
  }
  return h.classificacao === 'ATENCAO' ? `Atenção · ${aderencia}` : `Em dia · ${aderencia}`
}

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro' }
  | { tipo: 'ok'; itens: HabitoPanorama[] }

/** Como estou indo em todos os hábitos ativos, do mais arriscado ao mais em dia. */
export function HabitosHistoricoPage() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [tentativa, setTentativa] = useState(0)

  useEffect(() => {
    let ativo = true
    setEstado({ tipo: 'carregando' })
    buscarPanoramaHabitos()
      .then((itens) => ativo && setEstado({ tipo: 'ok', itens }))
      .catch(() => ativo && setEstado({ tipo: 'erro' }))
    return () => {
      ativo = false
    }
  }, [tentativa])

  const itens = estado.tipo === 'ok' ? estado.itens : []
  const total = (c: ClassificacaoHabito) => itens.filter((i) => i.classificacao === c).length

  return (
    <main className="habitos-page">
      <PageHeader
        ajudaSecao="habitos"
        title="Histórico dos hábitos"
        description="Como você está indo nas últimas duas semanas, do que mais precisa de atenção ao que está em dia."
        actions={
          <Link to="/habitos" className="btn btn--secondary">
            ← Hábitos
          </Link>
        }
      />

      {estado.tipo === 'carregando' ? <Skeleton variant="tarefas-lista" /> : null}

      {estado.tipo === 'erro' ? (
        <div className="habito-historico__erro">
          <InlineAlert>{MENSAGEM_ERRO}</InlineAlert>
          <button type="button" className="btn btn--secondary btn--sm" onClick={() => setTentativa((n) => n + 1)}>
            Tentar de novo
          </button>
        </div>
      ) : null}

      {estado.tipo === 'ok' && itens.length === 0 ? (
        <div className="habitos-empty" role="status">
          <p>Nenhum hábito ativo para acompanhar.</p>
          <Link to="/habitos/nova" className="btn btn--primary">
            Criar hábito
          </Link>
        </div>
      ) : null}

      {estado.tipo === 'ok' && itens.length > 0 ? (
        <>
          <ul className="habito-panorama__totais" aria-label="Totais">
            {(['EM_DIA', 'ATENCAO', 'PARADO'] as const).map((c) => (
              <li key={c} className={`habito-panorama__total habito-panorama__total--${c.toLowerCase()}`}>
                <b>{total(c)}</b> {ROTULO[c]}
              </li>
            ))}
          </ul>
          <ul className="habito-panorama__lista">
            {itens.map((h) => (
              <li key={h.id} className={`habito-panorama__item habito-panorama__item--${h.classificacao.toLowerCase()}`}>
                <div>
                  <p className="habito-panorama__nome">{h.titulo}</p>
                  <p className="habito-panorama__texto">
                    {explicacao(h)}
                  </p>
                </div>
                <Link to={`/habitos/${h.id}`} className="btn btn--ghost btn--sm" aria-label={`Ver ${h.titulo}`}>
                  Ver
                </Link>
              </li>
            ))}
          </ul>
        </>
      ) : null}
    </main>
  )
}
