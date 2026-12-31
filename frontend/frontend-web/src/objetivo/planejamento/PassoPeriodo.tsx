import { InlineAlert } from '../../feedback/InlineAlert'
import { LinhaDoAno } from './LinhaDoAno'
import {
  textoPeriodo,
  type AcaoPlanejamento,
  type ErrosMeta,
  type MetaPlano,
} from './planejamento'

type Props = {
  metas: MetaPlano[]
  ano: number
  hojeIso: string
  erros: Record<string, ErrosMeta>
  erroApi: { metaId: string | null; mensagem: string } | null
  dispatch: (acao: AcaoPlanejamento) => void
}

export function PassoPeriodo({ metas, ano, hojeIso, erros, erroApi, dispatch }: Props) {
  return (
    <>
      <p className="plano-dia-meta">Marque o mês inicial e o final. Sem marcar, vale o ano inteiro.</p>
      {metas.map((meta) => {
        const nome = meta.titulo.trim()
        const sem = meta.periodo.tipo === 'SEM'
        return (
          <fieldset key={meta.id} className="planejar-meta">
            <legend>{nome}</legend>
            {sem ? null : (
              <LinhaDoAno
                rotulo={nome}
                ano={ano}
                hojeIso={hojeIso}
                periodo={meta.periodo}
                onMarcar={(mes) => dispatch({ tipo: 'marcarMes', id: meta.id, mes })}
              />
            )}
            <p className="planejar-meta__periodo" aria-live="polite">
              {textoPeriodo(meta.periodo, ano)}
            </p>
            <label className="planejar-opcao">
              <input
                type="checkbox"
                checked={sem}
                onChange={(e) => dispatch({ tipo: 'semPeriodo', id: meta.id, sem: e.target.checked })}
              />
              Sem período
            </label>
            {erros[meta.id]?.periodo ? <InlineAlert>{erros[meta.id].periodo!}</InlineAlert> : null}
            {erroApi?.metaId === meta.id ? <InlineAlert>{erroApi.mensagem}</InlineAlert> : null}
          </fieldset>
        )
      })}
    </>
  )
}
