import { useEffect, useRef, useState, type FormEvent } from 'react'

import { useToast } from '../feedback/ToastProvider'
import { dataHojeIso } from '../planner/data'
import { useXpProgress } from '../xp/XpProgressContext'
import { definirValorMetrica, lancarMetrica, type MetricaDia } from './api/habitoApi'
import {
  estadoMetrica,
  interpretarValorExato,
  MENSAGEM_VALOR_INVALIDO,
  percentualMetrica,
  rotuloEstadoMetrica,
  xpMetricaDia,
} from './metrica'
import {
  classesConclusao,
  duracaoConclusaoMs,
  movimentoReduzido,
} from '../conclusao/useConclusaoAnimada'

export type HabitoMetricaFonte = {
  id: string
  titulo: string
  unidade?: string | null
  metaDiaria?: number | null
  valor?: number | null
  xpDoDia?: number | null
  streakAtual: number
}

export type EfeitoMetrica = { celebra: boolean; xp: number; reduzido: boolean } | null

type Opcoes = {
  habito: HabitoMetricaFonte
  data: string
  /** Quando falso, toques e valor exato não disparam. */
  editavel?: boolean
  /** Anuncia o resultado da fila (só `/habitos`). */
  anunciar?: boolean
  onAtualizado?: (resposta: MetricaDia) => void
  onValorAlterado?: (valor: number) => void
}

export function textoAnuncioMetrica(
  titulo: string,
  valor: number,
  meta: number,
  unidade: string,
  xp: number,
): string {
  const unidadeTxt = unidade ? ` ${unidade}` : ''
  if (valor <= 0) {
    return `${titulo}: 0 de ${meta}${unidadeTxt}. 0 XP hoje.`
  }
  const estado = rotuloEstadoMetrica(valor, meta)
  return `${titulo}: ${valor} de ${meta}${unidadeTxt}. ${estado}. ${xp} XP hoje.`
}

export function useHabitoMetrica({
  habito,
  data,
  editavel: editavelProp,
  anunciar = false,
  onAtualizado,
  onValorAlterado,
}: Opcoes) {
  const toast = useToast()
  const { progresso, aplicarProgresso } = useXpProgress()
  const meta = habito.metaDiaria ?? 1
  const unidade = habito.unidade ?? ''
  const valorServidor = habito.valor ?? 0
  const editavel = editavelProp ?? data === dataHojeIso()

  const [valor, setValor] = useState(valorServidor)
  const [xp, setXp] = useState(habito.xpDoDia ?? xpMetricaDia(valorServidor, meta))
  const [streak, setStreak] = useState(habito.streakAtual)
  const [editando, setEditando] = useState(false)
  const [texto, setTexto] = useState('')
  const [erroValor, setErroValor] = useState<string | null>(null)
  const [salvando, setSalvando] = useState(false)
  const [anuncio, setAnuncio] = useState('')

  const confirmadoRef = useRef({
    valor: valorServidor,
    xp: habito.xpDoDia ?? 0,
    streak: habito.streakAtual,
    meta,
  })
  const filaRef = useRef<Promise<void>>(Promise.resolve())
  const pendentesRef = useRef(0)
  const ultimoFalhouRef = useRef(false)
  const nivelRef = useRef<number | null>(progresso?.nivel ?? null)
  nivelRef.current = progresso?.nivel ?? nivelRef.current
  const montadoRef = useRef(true)
  const efeitoTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const [efeito, setEfeito] = useState<EfeitoMetrica>(null)
  const onAtualizadoRef = useRef(onAtualizado)
  onAtualizadoRef.current = onAtualizado
  const onValorAlteradoRef = useRef(onValorAlterado)
  onValorAlteradoRef.current = onValorAlterado

  useEffect(() => {
    montadoRef.current = true
    return () => {
      montadoRef.current = false
      if (efeitoTimerRef.current) {
        clearTimeout(efeitoTimerRef.current)
      }
    }
  }, [])

  function mostrarEfeito(celebra: boolean, xpGanho: number) {
    if (!montadoRef.current || (!celebra && xpGanho <= 0)) {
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
    setEfeito({ celebra, xp: xpGanho, reduzido })
    efeitoTimerRef.current = setTimeout(() => {
      efeitoTimerRef.current = null
      setEfeito(null)
    }, ms)
  }

  useEffect(() => {
    if (pendentesRef.current > 0) {
      return
    }
    confirmadoRef.current = {
      valor: valorServidor,
      xp: habito.xpDoDia ?? 0,
      streak: habito.streakAtual,
      meta,
    }
    setValor(valorServidor)
    setXp(habito.xpDoDia ?? xpMetricaDia(valorServidor, meta))
    setStreak(habito.streakAtual)
  }, [valorServidor, habito.xpDoDia, habito.streakAtual, meta])

  useEffect(() => {
    onValorAlteradoRef.current?.(valor)
  }, [valor])

  function anunciarFila() {
    if (!anunciar) {
      return
    }
    const atual = confirmadoRef.current
    if (ultimoFalhouRef.current) {
      const unidadeTxt = unidade ? ` ${unidade}` : ''
      setAnuncio(
        `${habito.titulo}: não foi possível registrar. Valor de volta a ${atual.valor} de ${atual.meta}${unidadeTxt}.`,
      )
    } else {
      setAnuncio(textoAnuncioMetrica(habito.titulo, atual.valor, atual.meta, unidade, atual.xp))
    }
    ultimoFalhouRef.current = false
  }

  function enfileirar(chamada: () => Promise<MetricaDia>, mensagemFalha: string) {
    pendentesRef.current += 1
    setSalvando(true)
    filaRef.current = filaRef.current.then(async () => {
      try {
        const resposta = await chamada()
        const estadoAntes = estadoMetrica(confirmadoRef.current.valor, resposta.metaDia)
        const nivelAntes = nivelRef.current
        confirmadoRef.current = {
          valor: resposta.valor,
          xp: resposta.xpDoDia,
          streak: resposta.streakAtual,
          meta: resposta.metaDia,
        }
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
        onAtualizadoRef.current?.(resposta)
        ultimoFalhouRef.current = false
      } catch (error) {
        ultimoFalhouRef.current = true
        toast.error(error instanceof Error && error.message ? error.message : mensagemFalha)
      } finally {
        pendentesRef.current -= 1
        if (pendentesRef.current === 0) {
          setValor(confirmadoRef.current.valor)
          setXp(confirmadoRef.current.xp)
          setStreak(confirmadoRef.current.streak)
          setSalvando(false)
          anunciarFila()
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

  function fecharEdicao() {
    setEditando(false)
    setErroValor(null)
  }

  function cancelarEdicao() {
    setEditando(false)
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

  return {
    meta,
    unidade,
    valor,
    xp,
    streak,
    editavel,
    editando,
    texto,
    setTexto,
    erroValor,
    salvando,
    anuncio,
    efeito,
    estado,
    rotulo,
    percentual,
    classesEfeito,
    resumo,
    lancar,
    abrirEdicao,
    fecharEdicao,
    cancelarEdicao,
    confirmarValor,
  }
}
