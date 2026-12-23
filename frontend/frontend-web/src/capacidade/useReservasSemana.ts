import { useCallback, useRef, useState } from 'react'

import { useToast } from '../feedback/ToastProvider'
import { buscarPlano } from '../planner/api/planoApi'
import type { ProjetoResponse } from '../projeto/api/projetoApi'
import {
  atualizarReserva,
  criarReserva,
  type ReservaProjetoResponse,
} from '../projeto/api/reservaProjetoApi'
import type { DiaSemana } from './api/capacidadeSemanalApi'
import {
  chaveReserva,
  mensagemErro,
  MINUTOS_RESERVA_MIN,
  MINUTOS_RESERVA_STEP,
  type MinutosDraft,
} from './rascunhoSemana'
import { formatarDataIso } from './semana'

type Opcoes = {
  projetosAtivos: ProjetoResponse[]
  setErro: (erro: string | null) => void
  relerResolvidaSilencioso: () => Promise<void>
}

/** Estado e ações das reservas por projeto da semana. */
export function useReservasSemana({ projetosAtivos, setErro, relerResolvidaSilencioso }: Opcoes) {
  const toast = useToast()
  const [reservas, setReservas] = useState<ReservaProjetoResponse[]>([])
  const [minutosDraft, setMinutosDraft] = useState<MinutosDraft>({})
  const [novoProjetoPorDia, setNovoProjetoPorDia] = useState<Partial<Record<DiaSemana, string>>>(
    {},
  )
  const [novosMinutosPorDia, setNovosMinutosPorDia] = useState<Partial<Record<DiaSemana, number>>>(
    {},
  )
  const [salvandoReservaId, setSalvandoReservaId] = useState<string | null>(null)
  const [criandoReservaDia, setCriandoReservaDia] = useState<DiaSemana | null>(null)
  const [mostrarCtaProposta, setMostrarCtaProposta] = useState(false)

  const tempReservaSeq = useRef(0)

  /** Carga inicial: reservas salvas e os rascunhos de minutos correspondentes. */
  const carregarReservas = useCallback((reservasLista: ReservaProjetoResponse[]) => {
    setReservas(reservasLista)
    const drafts: MinutosDraft = {}
    for (const reserva of reservasLista) {
      drafts[chaveReserva(reserva.id)] = reserva.minutosReservados
    }
    setMinutosDraft(drafts)
  }, [])

  const limparReservas = useCallback(() => setReservas([]), [])

  async function verificarPropostaPendente() {
    try {
      const plano = await buscarPlano({ data: formatarDataIso(new Date()) })
      setMostrarCtaProposta(Boolean(plano?.propostaPendente && plano.propostaId))
    } catch {
      setMostrarCtaProposta(false)
    }
  }

  function nomeProjeto(projetoId: string): string {
    return projetosAtivos.find((p) => p.id === projetoId)?.nome ?? 'Projeto'
  }

  async function handleSalvarReserva(reserva: ReservaProjetoResponse) {
    const minutos = minutosDraft[chaveReserva(reserva.id)] ?? reserva.minutosReservados
    if (minutos < MINUTOS_RESERVA_MIN || minutos % MINUTOS_RESERVA_STEP !== 0) {
      setErro(`A reserva deve ser múltiplo de ${MINUTOS_RESERVA_STEP} minutos (mín. ${MINUTOS_RESERVA_MIN}).`)
      return
    }
    setErro(null)
    const snapshot = reserva
    const otimista = { ...reserva, minutosReservados: minutos }
    setSalvandoReservaId(reserva.id)
    setReservas((atual) => atual.map((r) => (r.id === reserva.id ? otimista : r)))
    setMinutosDraft((atual) => ({ ...atual, [chaveReserva(reserva.id)]: minutos }))
    try {
      const atualizada = await atualizarReserva(reserva.projetoId, reserva.id, {
        minutosReservados: minutos,
      })
      setReservas((atual) => atual.map((r) => (r.id === reserva.id ? atualizada : r)))
      setMinutosDraft((atual) => ({
        ...atual,
        [chaveReserva(reserva.id)]: atualizada.minutosReservados,
      }))
      toast.success('Reserva atualizada')
      await relerResolvidaSilencioso()
      await verificarPropostaPendente()
    } catch (error) {
      setReservas((atual) => atual.map((r) => (r.id === reserva.id ? snapshot : r)))
      setMinutosDraft((atual) => ({
        ...atual,
        [chaveReserva(reserva.id)]: snapshot.minutosReservados,
      }))
      const mensagem = mensagemErro(error, 'Não foi possível atualizar a reserva.')
      setErro(mensagem)
      toast.error(mensagem)
    } finally {
      setSalvandoReservaId(null)
    }
  }

  async function handleCriarReserva(dia: DiaSemana) {
    const projetoId = novoProjetoPorDia[dia]
    const minutos = novosMinutosPorDia[dia] ?? 60
    if (!projetoId) {
      setErro('Selecione um projeto para reservar.')
      return
    }
    if (minutos < MINUTOS_RESERVA_MIN || minutos % MINUTOS_RESERVA_STEP !== 0) {
      setErro(`A reserva deve ser múltiplo de ${MINUTOS_RESERVA_STEP} minutos (mín. ${MINUTOS_RESERVA_MIN}).`)
      return
    }
    setErro(null)
    tempReservaSeq.current += 1
    const tempId = `temp-${dia}-${tempReservaSeq.current}`
    const otimista: ReservaProjetoResponse = {
      id: tempId,
      projetoId,
      diaSemana: dia,
      minutosReservados: minutos,
      createdAt: '',
      updatedAt: '',
    }
    setCriandoReservaDia(dia)
    setReservas((atual) => [...atual, otimista])
    setMinutosDraft((atual) => ({ ...atual, [chaveReserva(tempId)]: minutos }))
    setNovoProjetoPorDia((atual) => ({ ...atual, [dia]: '' }))
    setNovosMinutosPorDia((atual) => ({ ...atual, [dia]: 60 }))
    try {
      const criada = await criarReserva(projetoId, { diaSemana: dia, minutosReservados: minutos })
      setReservas((atual) => atual.map((r) => (r.id === tempId ? criada : r)))
      setMinutosDraft((atual) => {
        const proximo = { ...atual }
        delete proximo[chaveReserva(tempId)]
        proximo[chaveReserva(criada.id)] = criada.minutosReservados
        return proximo
      })
      toast.success('Reserva criada')
      await relerResolvidaSilencioso()
      await verificarPropostaPendente()
    } catch (error) {
      setReservas((atual) => atual.filter((r) => r.id !== tempId))
      setMinutosDraft((atual) => {
        const proximo = { ...atual }
        delete proximo[chaveReserva(tempId)]
        return proximo
      })
      setNovoProjetoPorDia((atual) => ({ ...atual, [dia]: projetoId }))
      setNovosMinutosPorDia((atual) => ({ ...atual, [dia]: minutos }))
      const mensagem = mensagemErro(error, 'Não foi possível criar a reserva.')
      setErro(mensagem)
      toast.error(mensagem)
    } finally {
      setCriandoReservaDia(null)
    }
  }

  return {
    reservas,
    minutosDraft,
    setMinutosDraft,
    novoProjetoPorDia,
    setNovoProjetoPorDia,
    novosMinutosPorDia,
    setNovosMinutosPorDia,
    salvandoReservaId,
    criandoReservaDia,
    mostrarCtaProposta,
    carregarReservas,
    limparReservas,
    nomeProjeto,
    handleSalvarReserva,
    handleCriarReserva,
  }
}

export type ReservasSemana = ReturnType<typeof useReservasSemana>
