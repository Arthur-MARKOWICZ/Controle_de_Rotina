import { MinusIcon, PlusIcon } from '@phosphor-icons/react'
import { useEffect, useId, useRef, type KeyboardEvent } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import type { MetricaDia } from './api/habitoApi'
import { interpretarValorExato, percentualMetrica } from './metrica'
import { useHabitoMetrica, type EfeitoMetrica, type HabitoMetricaFonte } from './useHabitoMetrica'

type Props = {
  habito: HabitoMetricaFonte
  data: string
  bloqueado?: boolean
  onAtualizado?: (resposta: MetricaDia) => void
  onValorAlterado?: (valor: number) => void
  onEfeito?: (efeito: EfeitoMetrica) => void
}

/**
 * Contador de quantidade para o card de `/habitos`.
 * Sem `<li>`: o card já é o item da lista. Foco, Esc e aria-live valem só neste contexto.
 */
export function HabitoMetricaControle({
  habito,
  data,
  bloqueado = false,
  onAtualizado,
  onValorAlterado,
  onEfeito,
}: Props) {
  const metrica = useHabitoMetrica({
    habito,
    data,
    editavel: !bloqueado,
    anunciar: !bloqueado,
    onAtualizado,
    onValorAlterado,
  })
  const campoId = useId()
  const erroId = useId()
  const valorBtnRef = useRef<HTMLButtonElement>(null)
  const campoRef = useRef<HTMLInputElement>(null)
  const maisUmRef = useRef<HTMLButtonElement>(null)
  const menosUmRef = useRef<HTMLButtonElement>(null)
  const devolverFocoRef = useRef(false)
  const menosTinhaFocoRef = useRef(false)
  const focoMovidoParaMaisRef = useRef(false)

  useEffect(() => {
    onEfeito?.(bloqueado ? null : metrica.efeito)
  }, [bloqueado, metrica.efeito, onEfeito])

  useEffect(() => {
    if (!metrica.editando && devolverFocoRef.current) {
      devolverFocoRef.current = false
      valorBtnRef.current?.focus()
    }
  }, [metrica.editando])

  useEffect(() => {
    if (metrica.erroValor) {
      campoRef.current?.focus()
    }
  }, [metrica.erroValor])

  useEffect(() => {
    if (metrica.valor <= 0) {
      if (menosTinhaFocoRef.current) {
        menosTinhaFocoRef.current = false
        maisUmRef.current?.focus()
        focoMovidoParaMaisRef.current = true
      }
      return
    }
    menosTinhaFocoRef.current = false
    if (!focoMovidoParaMaisRef.current) {
      return
    }
    focoMovidoParaMaisRef.current = false
    if (document.activeElement === maisUmRef.current || document.activeElement === document.body) {
      menosUmRef.current?.focus()
    }
  }, [metrica.valor])

  function fecharEDevolverFoco() {
    devolverFocoRef.current = true
    metrica.fecharEdicao()
  }

  function onTeclaCampo(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'Escape') {
      event.preventDefault()
      event.stopPropagation()
      fecharEDevolverFoco()
    }
  }

  const meta = habito.metaDiaria ?? metrica.meta
  const unidade = habito.unidade ?? ''
  const resumoBloqueado = `—/${meta}${unidade ? ` ${unidade}` : ''}`
  const percentual = bloqueado ? 0 : metrica.percentual
  const textoBarra = `${percentual}%, ${bloqueado ? '—' : metrica.valor} de ${meta}${unidade ? ` ${unidade}` : ''}`

  return (
    <div
      className={[
        'habito-metrica',
        bloqueado ? '' : `habito-metrica--${metrica.estado.toLowerCase()}`,
      ]
        .filter(Boolean)
        .join(' ')}
      role="group"
      aria-label={`Progresso de hoje de ${habito.titulo}`}
      aria-busy={!bloqueado && metrica.salvando ? true : undefined}
      aria-disabled={bloqueado ? true : undefined}
    >
      <div className="habito-metrica__linha">
        {metrica.editando && !bloqueado ? (
          <form
            className="habito-metrica__form"
            onSubmit={(event) => {
              const valido = interpretarValorExato(metrica.texto) !== null
              metrica.confirmarValor(event)
              if (valido) {
                devolverFocoRef.current = true
              }
            }}
            noValidate
          >
            <label htmlFor={campoId} className="visually-hidden">
              {`Valor de hoje de ${habito.titulo}`}
            </label>
            <input
              ref={campoRef}
              id={campoId}
              type="text"
              inputMode="numeric"
              className="habito-metrica__input"
              value={metrica.texto}
              autoFocus
              aria-invalid={metrica.erroValor ? true : undefined}
              aria-describedby={metrica.erroValor ? erroId : undefined}
              onChange={(e) => metrica.setTexto(e.target.value)}
              onKeyDown={onTeclaCampo}
            />
            <button type="submit" className="btn btn--primary btn--sm">
              Salvar
            </button>
            <button
              type="button"
              className="btn btn--ghost btn--sm"
              onClick={fecharEDevolverFoco}
            >
              Cancelar
            </button>
          </form>
        ) : (
          <button
            ref={valorBtnRef}
            type="button"
            className="habito-metrica__valor"
            onClick={() => {
              focoMovidoParaMaisRef.current = false
              metrica.abrirEdicao()
            }}
            disabled={bloqueado || !metrica.editavel}
            aria-label={
              bloqueado
                ? `Valor de hoje de ${habito.titulo} indisponível`
                : `Valor de hoje: ${metrica.resumo}. Tocar para editar`
            }
          >
            {bloqueado ? resumoBloqueado : metrica.resumo}
          </button>
        )}
        {!bloqueado && metrica.xp > 0 ? (
          <span className="habito-metrica__xp">{`+${metrica.xp} XP`}</span>
        ) : null}
      </div>
      {metrica.erroValor && !bloqueado ? (
        <div id={erroId}>
          <InlineAlert>{metrica.erroValor}</InlineAlert>
        </div>
      ) : null}
      {bloqueado ? null : (
        <div
          className="habito-metrica__barra"
          role="progressbar"
          aria-label={`Progresso de ${habito.titulo}`}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={percentualMetrica(metrica.valor, meta)}
          aria-valuetext={textoBarra}
        >
          <span style={{ width: `${percentual}%` }} />
        </div>
      )}
      <div className="habito-metrica__acoes">
        <button
          ref={menosUmRef}
          type="button"
          className="btn btn--secondary btn--sm"
          disabled={bloqueado || metrica.valor <= 0}
          onClick={() => {
            const tinhaFoco = document.activeElement === menosUmRef.current
            menosTinhaFocoRef.current = tinhaFoco && metrica.valor - 1 <= 0
            focoMovidoParaMaisRef.current = false
            metrica.lancar(-1)
          }}
          aria-label={`Desfazer 1 de ${habito.titulo}`}
        >
          <MinusIcon aria-hidden />1
        </button>
        <button
          ref={maisUmRef}
          type="button"
          className="btn btn--primary btn--sm"
          disabled={bloqueado}
          onClick={() => {
            focoMovidoParaMaisRef.current = false
            metrica.lancar(1)
          }}
          aria-label={`Adicionar 1 a ${habito.titulo}`}
        >
          <PlusIcon aria-hidden />1
        </button>
        <button
          type="button"
          className="btn btn--primary btn--sm"
          disabled={bloqueado}
          onClick={() => {
            focoMovidoParaMaisRef.current = false
            metrica.lancar(5)
          }}
          aria-label={`Adicionar 5 a ${habito.titulo}`}
        >
          <PlusIcon aria-hidden />5
        </button>
      </div>
      {bloqueado ? null : (
        <p className="visually-hidden" aria-live="polite">
          {metrica.anuncio}
        </p>
      )}
    </div>
  )
}
