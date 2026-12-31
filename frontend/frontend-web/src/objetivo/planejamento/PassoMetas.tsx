import { TrashIcon } from '@phosphor-icons/react'
import { useEffect, useRef, useState, type ReactNode } from 'react'

import { InlineAlert } from '../../feedback/InlineAlert'
import { TITULO_MAX, UNIDADE_MAX } from '../validation/objetivoForm'
import { gerarId } from '../gerarId'
import { LIMITE_METAS, type AcaoPlanejamento, type ErrosMeta, type MetaPlano } from './planejamento'

type Props = {
  metas: MetaPlano[]
  erros: Record<string, ErrosMeta>
  erroApi: { metaId: string | null; mensagem: string } | null
  dispatch: (acao: AcaoPlanejamento) => void
}

export function ErroCampo({ id, children }: { id: string; children?: ReactNode }) {
  return children ? (
    <p id={id} className="field-error">
      {children}
    </p>
  ) : null
}

export function PassoMetas({ metas, erros, erroApi, dispatch }: Props) {
  const [focar, setFocar] = useState<string | null>(null)
  const nomes = useRef<Record<string, HTMLInputElement | null>>({})
  const cheio = metas.length >= LIMITE_METAS

  useEffect(() => {
    if (focar) {
      nomes.current[focar]?.focus()
      setFocar(null)
    }
  }, [focar])

  function adicionar(depoisDe?: string) {
    if (cheio) {
      return
    }
    const id = gerarId()
    dispatch({ tipo: 'adicionar', id, depoisDe })
    setFocar(id)
  }

  return (
    <>
      <ol className="planejar-lista">
        {metas.map((meta, indice) => {
          const n = indice + 1
          const erro = erros[meta.id] ?? {}
          const alterar = (campos: Partial<MetaPlano>) => dispatch({ tipo: 'alterar', id: meta.id, campos })
          const campo = (nome: string, mensagem?: string) =>
            mensagem ? { 'aria-invalid': true, 'aria-describedby': `meta-${meta.id}-${nome}-erro` } : {}
          return (
            <li key={meta.id} className="planejar-linha">
              <div className="field planejar-linha__nome">
                <label htmlFor={`meta-${meta.id}-titulo`}>Nome da meta {n}</label>
                <input
                  id={`meta-${meta.id}-titulo`}
                  ref={(el) => {
                    nomes.current[meta.id] = el
                  }}
                  type="text"
                  maxLength={TITULO_MAX}
                  placeholder="Ex.: Ler mais"
                  value={meta.titulo}
                  {...campo('titulo', erro.titulo)}
                  onChange={(e) => alterar({ titulo: e.target.value })}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                      e.preventDefault()
                      adicionar(meta.id)
                    }
                  }}
                />
                <ErroCampo id={`meta-${meta.id}-titulo-erro`}>{erro.titulo}</ErroCampo>
              </div>
              <div className="field">
                <label htmlFor={`meta-${meta.id}-valor`}>Alvo {n} (opcional)</label>
                <input
                  id={`meta-${meta.id}-valor`}
                  type="text"
                  inputMode="numeric"
                  placeholder="Ex.: 12"
                  value={meta.alvoValor}
                  {...campo('valor', erro.alvoValor)}
                  onChange={(e) => alterar({ alvoValor: e.target.value })}
                />
                <ErroCampo id={`meta-${meta.id}-valor-erro`}>{erro.alvoValor}</ErroCampo>
              </div>
              <div className="field">
                <label htmlFor={`meta-${meta.id}-unidade`}>Unidade {n}</label>
                <input
                  id={`meta-${meta.id}-unidade`}
                  type="text"
                  maxLength={UNIDADE_MAX}
                  placeholder="Ex.: livros"
                  value={meta.alvoUnidade}
                  {...campo('unidade', erro.alvoUnidade)}
                  onChange={(e) => alterar({ alvoUnidade: e.target.value })}
                />
                <ErroCampo id={`meta-${meta.id}-unidade-erro`}>{erro.alvoUnidade}</ErroCampo>
              </div>
              <button
                type="button"
                className="btn btn--ghost btn--icon planejar-linha__remover"
                aria-label={`Remover meta ${n}`}
                onClick={() => dispatch({ tipo: 'remover', id: metas.length === 1 ? gerarId() : meta.id })}
              >
                <TrashIcon aria-hidden />
              </button>
              {erroApi?.metaId === meta.id ? (
                <div className="planejar-linha__erro">
                  <InlineAlert>{erroApi.mensagem}</InlineAlert>
                </div>
              ) : null}
            </li>
          )
        })}
      </ol>
      <button type="button" className="btn btn--secondary" disabled={cheio} onClick={() => adicionar()}>
        Adicionar meta
      </button>
      {cheio ? <p className="plano-dia-meta">Máximo de {LIMITE_METAS} metas por vez.</p> : null}
    </>
  )
}
