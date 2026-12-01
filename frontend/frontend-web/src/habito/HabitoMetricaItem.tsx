import { MinusIcon, PlusIcon } from '@phosphor-icons/react'
import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'

import { ConclusaoEfeitos } from '../conclusao/ConclusaoEfeitos'
import { classesConclusao, duracaoConclusaoMs, movimentoReduzido } from '../conclusao/useConclusaoAnimada'
import { InlineAlert } from '../feedback/InlineAlert'
import { useToast } from '../feedback/ToastProvider'
import { dataHojeIso } from '../planner/data'
import { useXpProgress } from '../xp/XpProgressContext'
import {
  definirValorMetrica,
  lancarMetrica,
  type HabitoDoDia,
  type MetricaDia,
} from './api/habitoApi'
import {
  estadoMetrica,
  interpretarValorExato,
  MENSAGEM_VALOR_INVALIDO,
  percentualMetrica,
  rotuloEstadoMetrica,
  xpMetricaDia,
} from './metrica'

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
  const toast = useToast()
  const { progresso, aplicarProgresso } = useXpProgress()
  const meta = habito.metaDiaria ?? 1
  const unidade = habito.unidade ?? ''
  const valorServidor = habito.valor ?? 0
  const editavel = data === dataHojeIso()

  const [valor, setValor] = useState(valorServidor)
  const [xp, setXp] = useState(habito.xpDoDia ?? xpMetricaDia(valorServidor, meta))
  // A sequência muda com o lançamento (0 → 1 no primeiro toque, volta ao desfazer): vale a do servidor.
  const [streak, setStreak] = useState(habito.streakAtual)
  const [editando, setEditando] = useState(false)
  const [texto, setTexto] = useState('')
  const [erroValor, setErroValor] = useState<string | null>(null)

  const confirmadoRef = useRef({ valor: valorServidor, xp: habito.xpDoDia ?? 0 })
  const filaRef = useRef<Promise<void>>(Promise.resolve())
  const pendentesRef = useRef(0)
  const nivelRef = useRef<number | null>(progresso?.nivel ?? null)
  nivelRef.current = progresso?.nivel ?? nivelRef.current
  const montadoRef = useRef(true)
  const efeitoTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const [efeito, setEfeito] = useState<{ celebra: boolean; xp: number; reduzido: boolean } | null>(
    null,
  )
  const tituloId = useId()
  const campoId = useId()

  useEffect(() => {
    montadoRef.current = true
    return () => {
      montadoRef.current = false
      if (efeitoTimerRef.current) {
        clearTimeout(efeitoTimerRef.current)
      }
    }
  }, [])

  /** Chip de XP (ganho > 0) e celebração (cruzou a meta): só depois da confirmação do servidor. */
  function mostrarEfeito(celebra: boolean, xp: number) {
    if (!montadoRef.current || (!celebra && xp <= 0)) {
      return
    }
    const reduzido = movimentoReduzido()
    if (reduzido && !celebra) {
      return
    }
    const ms = duracaoConclusaoMs(reduzido)
    if (ms <= 0) {
      return
    }
    if (efeitoTimerRef.current) {
      clearTimeout(efeitoTimerRef.current)
    }
    setEfeito({ celebra, xp, reduzido })
    efeitoTimerRef.current = setTimeout(() => {
      efeitoTimerRef.current = null
      setEfeito(null)
    }, ms)
  }

  // O servidor mudou por fora (refetch da lista, outro dispositivo): adota enquanto não há toque em voo.
  useEffect(() => {
    if (pendentesRef.current > 0) {
      return
    }
    confirmadoRef.current = { valor: valorServidor, xp: habito.xpDoDia ?? 0 }
    setValor(valorServidor)
    setXp(habito.xpDoDia ?? xpMetricaDia(valorServidor, meta))
    setStreak(habito.streakAtual)
  }, [valorServidor, habito.xpDoDia, habito.streakAtual, meta])

  function enfileirar(chamada: () => Promise<MetricaDia>, mensagemFalha: string) {
    pendentesRef.current += 1
    filaRef.current = filaRef.current.then(async () => {
      try {
        const resposta = await chamada()
        const estadoAntes = estadoMetrica(confirmadoRef.current.valor, resposta.metaDia)
        const nivelAntes = nivelRef.current
        confirmadoRef.current = { valor: resposta.valor, xp: resposta.xpDoDia }
        setStreak(resposta.streakAtual)
        aplicarProgresso(resposta.progresso)
        nivelRef.current = resposta.progresso.nivel
        if (nivelAntes != null && resposta.progresso.nivel > nivelAntes) {
          toast.success(`Nível ${resposta.progresso.nivel}!`)
        }
        mostrarEfeito(
          estadoAntes !== 'COMPLETO' && resposta.estado === 'COMPLETO',
          resposta.xpDoDia - resposta.xpAnterior,
        )
      } catch (error) {
        toast.error(error instanceof Error && error.message ? error.message : mensagemFalha)
      } finally {
        pendentesRef.current -= 1
        if (pendentesRef.current === 0) {
          setValor(confirmadoRef.current.valor)
          setXp(confirmadoRef.current.xp)
        }
      }
    })
  }

  function lancar(delta: number) {
    if (!editavel || valor + delta < 0) {
      return
    }
    const proximo = valor + delta
    setValor(proximo)
    setXp(xpMetricaDia(proximo, meta))
    enfileirar(() => lancarMetrica(habito.id, delta), 'Não foi possível registrar o lançamento.')
  }

  function abrirEdicao() {
    if (!editavel) {
      return
    }
    setTexto(String(valor))
    setErroValor(null)
    setEditando(true)
  }

  function confirmarValor(event: FormEvent) {
    event.preventDefault()
    const exato = interpretarValorExato(texto)
    if (exato === null) {
      setErroValor(MENSAGEM_VALOR_INVALIDO)
      return
    }
    setEditando(false)
    setErroValor(null)
    setValor(exato)
    setXp(xpMetricaDia(exato, meta))
    enfileirar(() => definirValorMetrica(habito.id, exato), 'Não foi possível registrar o valor.')
  }

  const estado = estadoMetrica(valor, meta)
  const rotulo = rotuloEstadoMetrica(valor, meta)
  const percentual = percentualMetrica(valor, meta)
  const classesEfeito = !efeito
    ? ''
    : efeito.celebra
      ? classesConclusao('animando', { reduzido: efeito.reduzido, recolhe: false })
      : 'conclusao--xp-solto conclusao--movimento'
  const resumo = `${valor}/${meta}${unidade ? ` ${unidade}` : ''}`

  return (
    <li
      className={[
        'habito-do-dia__item habito-metrica',
        `habito-metrica--${estado.toLowerCase()}`,
        classesEfeito,
      ]
        .filter(Boolean)
        .join(' ')}
      aria-labelledby={tituloId}
    >
      {efeito?.celebra ? (
        <ConclusaoEfeitos xp={efeito.xp} reduzido={efeito.reduzido} />
      ) : efeito ? (
        <span className="conclusao__xp" aria-hidden="true">{`+${efeito.xp} XP`}</span>
      ) : null}
      <div className="habito-do-dia__corpo">
        <Link id={tituloId} to={`/habitos/${habito.id}`} className="habito-do-dia__nome">
          {habito.titulo}
        </Link>
        <p className="habito-do-dia__meta">
          {habito.horarioPreferencial
            ? `preferência ${habito.horarioPreferencial.slice(0, 5)} · `
            : ''}
          streak {streak}
        </p>
        <div className="habito-metrica__linha">
          {editando ? (
            <form className="habito-metrica__form" onSubmit={confirmarValor} noValidate>
              <label htmlFor={campoId} className="visually-hidden">
                {`Valor de hoje de ${habito.titulo}`}
              </label>
              <input
                id={campoId}
                type="text"
                inputMode="numeric"
                className="habito-metrica__input"
                value={texto}
                autoFocus
                aria-invalid={erroValor ? true : undefined}
                onChange={(e) => setTexto(e.target.value)}
              />
              <button type="submit" className="btn btn--primary btn--sm">
                Salvar
              </button>
              <button
                type="button"
                className="btn btn--ghost btn--sm"
                onClick={() => setEditando(false)}
              >
                Cancelar
              </button>
            </form>
          ) : (
            <button
              type="button"
              className="habito-metrica__valor"
              onClick={abrirEdicao}
              disabled={!editavel}
              aria-label={editavel ? `Valor de hoje: ${resumo}. Tocar para editar` : `Valor: ${resumo}`}
            >
              {resumo}
            </button>
          )}
          {rotulo ? (
            <span className={`habito-metrica__estado habito-metrica__estado--${estado.toLowerCase()}`}>
              {rotulo}
            </span>
          ) : null}
          {xp > 0 ? <span className="habito-metrica__xp">{`+${xp} XP`}</span> : null}
        </div>
        {erroValor ? (
          <InlineAlert>{erroValor}</InlineAlert>
        ) : null}
        <div
          className="habito-metrica__barra"
          role="progressbar"
          aria-label={`Progresso de ${habito.titulo}`}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={percentual}
        >
          <span style={{ width: `${percentual}%` }} />
        </div>
      </div>
      {editavel ? (
        <div className="habito-do-dia__acoes">
          <button
            type="button"
            className="btn btn--secondary btn--sm"
            disabled={valor <= 0}
            onClick={() => lancar(-1)}
            aria-label={`Desfazer 1 de ${habito.titulo}`}
          >
            <MinusIcon aria-hidden />1
          </button>
          <button
            type="button"
            className="btn btn--primary btn--sm"
            onClick={() => lancar(1)}
            aria-label={`Adicionar 1 a ${habito.titulo}`}
          >
            <PlusIcon aria-hidden />1
          </button>
          <button
            type="button"
            className="btn btn--primary btn--sm"
            onClick={() => lancar(5)}
            aria-label={`Adicionar 5 a ${habito.titulo}`}
          >
            <PlusIcon aria-hidden />5
          </button>
        </div>
      ) : null}
    </li>
  )
}
