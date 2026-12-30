import { describe, expect, it } from 'vitest'

import {
  mensagemEncerrarTodas,
  nomeDispositivo,
  textoEntrouEm,
  textoUltimaRenovacao,
} from './sessoesFormatacao'

describe('sessoesFormatacao', () => {
  it('usa Dispositivo não identificado quando o nome falta', () => {
    expect(nomeDispositivo(null)).toBe('Dispositivo não identificado')
    expect(nomeDispositivo('  ')).toBe('Dispositivo não identificado')
    expect(nomeDispositivo('Chrome no Windows')).toBe('Chrome no Windows')
  })

  it('formata Entrou em dd/mm/aaaa, hh:mm', () => {
    expect(textoEntrouEm('2026-12-12T11:14:00Z')).toMatch(/^Entrou em \d{2}\/\d{2}\/\d{4}, \d{2}:\d{2}$/)
  })

  it('mostra há menos de 15 min abaixo de 15 minutos', () => {
    const agora = Date.parse('2026-12-30T12:00:00Z')
    expect(textoUltimaRenovacao('2026-12-30T11:54:00Z', agora)).toBe('Última renovação: há menos de 15 min')
  })

  it('mostra há X min entre 15 e 59', () => {
    const agora = Date.parse('2026-12-30T12:00:00Z')
    expect(textoUltimaRenovacao('2026-12-30T11:28:00Z', agora)).toBe('Última renovação: há 32 min')
  })

  it('mostra há X h entre 1 h e 23 h', () => {
    const agora = Date.parse('2026-12-30T12:00:00Z')
    expect(textoUltimaRenovacao('2026-12-30T09:00:00Z', agora)).toBe('Última renovação: há 3 h')
  })

  it('mostra data a partir de 24 h e texto quando não há registro', () => {
    const agora = Date.parse('2026-12-30T12:00:00Z')
    expect(textoUltimaRenovacao('2026-12-28T12:00:00Z', agora)).toMatch(/^Última renovação: \d{2}\/\d{2}\/\d{4}/)
    expect(textoUltimaRenovacao(null, agora)).toBe('Última renovação: não registrada')
  })

  it('usa singular quando há só uma outra sessão', () => {
    expect(mensagemEncerrarTodas(1)).toContain('A outra sessão será encerrada.')
    expect(mensagemEncerrarTodas(2)).toContain('As outras 2 sessões serão encerradas.')
  })
})
