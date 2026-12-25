import { useEffect, useState } from 'react'

import { minutosExcedidos, minutosRestantes, type RelogioPausa } from './data'

/** Relógio de 1 s local a quem o usa; o tempo vem sempre do relógio de parede. */
export function useTempoBloco(
  iniciadoEm: string | null,
  duracaoMinutos: number,
  pausa: RelogioPausa,
) {
  const [agora, setAgora] = useState(() => new Date())
  const ativo = iniciadoEm != null
  useEffect(() => {
    if (!ativo) {
      return
    }
    const id = window.setInterval(() => setAgora(new Date()), 1000)
    return () => window.clearInterval(id)
  }, [ativo])
  return {
    restantes: iniciadoEm
      ? minutosRestantes(iniciadoEm, duracaoMinutos, agora, pausa)
      : duracaoMinutos,
    excedidos: iniciadoEm ? minutosExcedidos(iniciadoEm, duracaoMinutos, agora, pausa) : 0,
  }
}
