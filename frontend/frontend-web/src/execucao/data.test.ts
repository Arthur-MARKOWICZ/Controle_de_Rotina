import { describe, expect, it } from 'vitest'

import {
  formatarTempoRestante,
  minutosExcedidos,
  minutosRestantes,
  segundosFocoDecorridos,
} from './data'

describe('execucao/data', () => {
  describe('minutosRestantes', () => {
    it('T11: calcula restante a partir de iniciadoEm + duração', () => {
      const iniciadoEm = '2026-10-27T14:00:00.000Z'
      const agora = new Date('2026-10-27T14:28:00.000Z')

      expect(minutosRestantes(iniciadoEm, 60, agora)).toBe(32)
    })

    it('não retorna negativo quando o tempo esgota', () => {
      const iniciadoEm = '2026-10-27T14:00:00.000Z'
      const agora = new Date('2026-10-27T16:00:00.000Z')

      expect(minutosRestantes(iniciadoEm, 60, agora)).toBe(0)
    })
  })

  describe('minutosExcedidos', () => {
    it('é zero dentro do tempo e conta minutos além da duração', () => {
      const iniciadoEm = '2026-10-27T14:00:00.000Z'

      expect(minutosExcedidos(iniciadoEm, 60, new Date('2026-10-27T14:59:00.000Z'))).toBe(0)
      expect(minutosExcedidos(iniciadoEm, 60, new Date('2026-10-27T15:05:00.000Z'))).toBe(5)
    })
  })

  describe('formatarTempoRestante', () => {
    it('formata minutos e horas', () => {
      expect(formatarTempoRestante(45)).toBe('45min')
      expect(formatarTempoRestante(60)).toBe('1h')
      expect(formatarTempoRestante(92)).toBe('1h32')
    })
  })

  it('iniciadoEm inválido ou duração < 1 zera o restante', () => {
    const agora = new Date('2026-10-27T14:10:00.000Z')
    expect(minutosRestantes('não-é-data', 60, agora)).toBe(0)
    expect(minutosRestantes('2026-10-27T14:00:00.000Z', 0, agora)).toBe(0)
  })

  it('minutosExcedidos é 0 com instant inválido', () => {
    expect(minutosExcedidos('boom', 60, new Date('2026-10-27T16:00:00.000Z'))).toBe(0)
  })

  it('formatarTempoRestante não vai abaixo de 0min', () => {
    expect(formatarTempoRestante(0)).toBe('0min')
    expect(formatarTempoRestante(-8)).toBe('0min')
    expect(formatarTempoRestante(120)).toBe('2h')
  })

  it('desconta pausas encerradas do tempo de foco', () => {
    const iniciadoEm = '2026-10-27T14:00:00.000Z'
    const agora = new Date('2026-10-27T14:30:00.000Z')
    expect(segundosFocoDecorridos(iniciadoEm, agora, { segundosPausaAcumulados: 600 })).toBe(20 * 60)
    expect(minutosRestantes(iniciadoEm, 60, agora, { segundosPausaAcumulados: 600 })).toBe(40)
  })

  it('congela o foco durante pausa ativa', () => {
    const iniciadoEm = '2026-10-27T14:00:00.000Z'
    const pausa = {
      pausaAtiva: true,
      pausaIniciadaEm: '2026-10-27T14:20:00.000Z',
      segundosPausaAcumulados: 0,
    }
    expect(segundosFocoDecorridos(iniciadoEm, new Date('2026-10-27T14:25:00.000Z'), pausa)).toBe(20 * 60)
    expect(minutosExcedidos(iniciadoEm, 60, new Date('2026-10-27T15:10:00.000Z'), pausa)).toBe(0)
  })

  it('pausaIniciadaEm inválida não congela o relógio', () => {
    const iniciadoEm = '2026-10-27T14:00:00.000Z'
    const agora = new Date('2026-10-27T14:10:00.000Z')
    expect(
      segundosFocoDecorridos(iniciadoEm, agora, { pausaAtiva: true, pausaIniciadaEm: 'nao-e-data' }),
    ).toBe(10 * 60)
  })
})
