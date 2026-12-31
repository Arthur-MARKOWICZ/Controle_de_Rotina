import { InlineAlert } from '../../feedback/InlineAlert'
import { HABITO_FORM_VAZIO } from '../../habito/validation/habitoForm'
import { HabitoNovoCampos } from './HabitoNovoCampos'
import {
  podeSomar,
  somarMarcado,
  unidadeDoHabito,
  type AcaoPlanejamento,
  type ErrosMeta,
  type HabitoPlano,
  type MetaPlano,
} from './planejamento'
import { ErroCampo } from './PassoMetas'
import type { HabitosAtivos } from './useHabitosAtivos'

type Props = {
  metas: MetaPlano[]
  habitos: HabitosAtivos
  erros: Record<string, ErrosMeta>
  erroApi: { metaId: string | null; mensagem: string } | null
  dispatch: (acao: AcaoPlanejamento) => void
}

const ESCOLHAS: { tipo: HabitoPlano['tipo']; rotulo: string; inicial: HabitoPlano }[] = [
  { tipo: 'NENHUM', rotulo: 'Sem hábito', inicial: { tipo: 'NENHUM' } },
  { tipo: 'EXISTENTE', rotulo: 'Hábito existente', inicial: { tipo: 'EXISTENTE', habitoId: '', unidade: null } },
  { tipo: 'NOVO', rotulo: 'Hábito novo', inicial: { tipo: 'NOVO', form: HABITO_FORM_VAZIO } },
]

export function PassoHabitos({ metas, habitos, erros, erroApi, dispatch }: Props) {
  return (
    <>
      <p className="plano-dia-meta">O que você vai fazer toda semana para chegar lá? É opcional.</p>
      {habitos.erro ? (
        <div className="planejar-meta__falha">
          <InlineAlert>{habitos.erro}</InlineAlert>
          <button type="button" className="btn btn--secondary btn--sm" onClick={habitos.recarregar}>
            Tentar de novo
          </button>
        </div>
      ) : null}
      {metas.map((meta) => {
        const erro = erros[meta.id] ?? {}
        const prefixo = `habito-${meta.id}`
        const escolher = (habito: HabitoPlano) => dispatch({ tipo: 'habito', id: meta.id, habito })
        const { habito } = meta
        return (
          <fieldset key={meta.id} className="planejar-meta">
            <legend>{meta.titulo.trim()}</legend>
            <div className="planejar-opcoes">
              {ESCOLHAS.map((escolha) => (
                <label key={escolha.tipo} className="planejar-opcao">
                  <input
                    type="radio"
                    name={`${prefixo}-escolha`}
                    checked={habito.tipo === escolha.tipo}
                    onChange={() => escolher(escolha.inicial)}
                  />
                  {escolha.rotulo}
                </label>
              ))}
            </div>

            {habito.tipo === 'EXISTENTE' ? (
              habitos.opcoes == null ? (
                habitos.erro ? null : <p className="plano-dia-meta">Carregando hábitos…</p>
              ) : (
                <div className="field">
                  <label htmlFor={`${prefixo}-existente`}>Hábito</label>
                  <select
                    id={`${prefixo}-existente`}
                    value={habito.habitoId}
                    aria-invalid={erro.habitoEscolha ? true : undefined}
                    onChange={(e) =>
                      escolher({
                        tipo: 'EXISTENTE',
                        habitoId: e.target.value,
                        unidade: habitos.opcoes?.find((h) => h.id === e.target.value)?.unidade ?? null,
                      })
                    }
                  >
                    <option value="">Escolha um hábito</option>
                    {habitos.opcoes.map((h) => (
                      <option key={h.id} value={h.id}>
                        {h.titulo}
                      </option>
                    ))}
                  </select>
                  <ErroCampo id={`${prefixo}-existente-erro`}>{erro.habitoEscolha}</ErroCampo>
                </div>
              )
            ) : null}

            {habito.tipo === 'NOVO' ? (
              <HabitoNovoCampos
                prefixo={prefixo}
                values={habito.form}
                erros={erro.habito ?? {}}
                onChange={(form) => escolher({ tipo: 'NOVO', form })}
              />
            ) : null}

            {podeSomar(meta) ? (
              <>
                <label className="planejar-opcao">
                  <input
                    type="checkbox"
                    checked={somarMarcado(meta)}
                    onChange={(e) => dispatch({ tipo: 'somar', id: meta.id, somar: e.target.checked })}
                  />
                  Somar do hábito
                </label>
                {somarMarcado(meta) ? (
                  <p className="plano-dia-meta">Vale a unidade do hábito: {unidadeDoHabito(habito)}.</p>
                ) : null}
              </>
            ) : null}

            {erroApi?.metaId === meta.id ? <InlineAlert>{erroApi.mensagem}</InlineAlert> : null}
          </fieldset>
        )
      })}
    </>
  )
}
