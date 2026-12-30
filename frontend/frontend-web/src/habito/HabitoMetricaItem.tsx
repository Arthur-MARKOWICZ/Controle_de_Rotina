import { MinusIcon, PlusIcon } from '@phosphor-icons/react'
import { useId } from 'react'
import { Link } from 'react-router-dom'

import { ConclusaoEfeitos } from '../conclusao/ConclusaoEfeitos'
import { InlineAlert } from '../feedback/InlineAlert'
import type { HabitoDoDia } from './api/habitoApi'
import { useHabitoMetrica } from './useHabitoMetrica'

type Props = {
  habito: HabitoDoDia
  data: string
}

/**
 * Card do hábito por quantidade: valor/meta, +1/+5/−1 e valor exato.
 * Os toques são otimistas e vão para a API em fila (um por vez); quando a fila esvazia, vale o valor
 * do servidor. Em falha, o valor volta ao último confirmado.
 */
export function HabitoMetricaItem({ habito, data }: Props) {
  const metrica = useHabitoMetrica({ habito, data })
  const tituloId = useId()
  const campoId = useId()

  return (
    <li
      className={[
        'habito-do-dia__item habito-metrica',
        `habito-metrica--${metrica.estado.toLowerCase()}`,
        metrica.classesEfeito,
      ]
        .filter(Boolean)
        .join(' ')}
      aria-labelledby={tituloId}
    >
      {metrica.efeito?.celebra ? (
        <ConclusaoEfeitos xp={metrica.efeito.xp} reduzido={metrica.efeito.reduzido} />
      ) : metrica.efeito ? (
        <span className="conclusao__xp" aria-hidden="true">{`+${metrica.efeito.xp} XP`}</span>
      ) : null}
      <div className="habito-do-dia__corpo">
        <Link id={tituloId} to={`/habitos/${habito.id}`} className="habito-do-dia__nome">
          {habito.titulo}
        </Link>
        <p className="habito-do-dia__meta">
          {habito.horarioPreferencial
            ? `preferência ${habito.horarioPreferencial.slice(0, 5)} · `
            : ''}
          streak {metrica.streak}
        </p>
        <div className="habito-metrica__linha">
          {metrica.editando ? (
            <form className="habito-metrica__form" onSubmit={metrica.confirmarValor} noValidate>
              <label htmlFor={campoId} className="visually-hidden">
                {`Valor de hoje de ${habito.titulo}`}
              </label>
              <input
                id={campoId}
                type="text"
                inputMode="numeric"
                className="habito-metrica__input"
                value={metrica.texto}
                autoFocus
                aria-invalid={metrica.erroValor ? true : undefined}
                onChange={(e) => metrica.setTexto(e.target.value)}
              />
              <button type="submit" className="btn btn--primary btn--sm">
                Salvar
              </button>
              <button
                type="button"
                className="btn btn--ghost btn--sm"
                onClick={() => metrica.cancelarEdicao()}
              >
                Cancelar
              </button>
            </form>
          ) : (
            <button
              type="button"
              className="habito-metrica__valor"
              onClick={metrica.abrirEdicao}
              disabled={!metrica.editavel}
              aria-label={
                metrica.editavel
                  ? `Valor de hoje: ${metrica.resumo}. Tocar para editar`
                  : `Valor: ${metrica.resumo}`
              }
            >
              {metrica.resumo}
            </button>
          )}
          {metrica.rotulo ? (
            <span
              className={`habito-metrica__estado habito-metrica__estado--${metrica.estado.toLowerCase()}`}
            >
              {metrica.rotulo}
            </span>
          ) : null}
          {metrica.xp > 0 ? <span className="habito-metrica__xp">{`+${metrica.xp} XP`}</span> : null}
        </div>
        {metrica.erroValor ? <InlineAlert>{metrica.erroValor}</InlineAlert> : null}
        <div
          className="habito-metrica__barra"
          role="progressbar"
          aria-label={`Progresso de ${habito.titulo}`}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={metrica.percentual}
        >
          <span style={{ width: `${metrica.percentual}%` }} />
        </div>
      </div>
      {metrica.editavel ? (
        <div className="habito-do-dia__acoes">
          <button
            type="button"
            className="btn btn--secondary btn--sm"
            disabled={metrica.valor <= 0}
            onClick={() => metrica.lancar(-1)}
            aria-label={`Desfazer 1 de ${habito.titulo}`}
          >
            <MinusIcon aria-hidden />1
          </button>
          <button
            type="button"
            className="btn btn--primary btn--sm"
            onClick={() => metrica.lancar(1)}
            aria-label={`Adicionar 1 a ${habito.titulo}`}
          >
            <PlusIcon aria-hidden />1
          </button>
          <button
            type="button"
            className="btn btn--primary btn--sm"
            onClick={() => metrica.lancar(5)}
            aria-label={`Adicionar 5 a ${habito.titulo}`}
          >
            <PlusIcon aria-hidden />5
          </button>
        </div>
      ) : null}
    </li>
  )
}
