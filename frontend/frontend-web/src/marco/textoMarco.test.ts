import { describe, expect, it } from 'vitest'

import type { MarcoResponse } from './api/marcoApi'
import { chaveMarco, textoMarco, textoSemanasCumpridas } from './textoMarco'

const SEMANAS: MarcoResponse = {
  tipo: 'SEMANAS_CUMPRIDAS',
  limite: 4,
  alcancadoEm: '2026-10-25',
  objetivoId: null,
  objetivoTitulo: null,
}
const HORAS: MarcoResponse = {
  tipo: 'HORAS_OBJETIVO',
  limite: 10,
  alcancadoEm: '2026-10-07',
  objetivoId: 'o-1',
  objetivoTitulo: 'Violão',
}

describe('textoSemanasCumpridas', () => {
  it.each([
    [0, '0 semanas cumpridas'],
    [1, '1 semana cumprida'],
    [2, '2 semanas cumpridas'],
    [52, '52 semanas cumpridas'],
  ])('%i → "%s"', (total, texto) => {
    expect(textoSemanasCumpridas(total)).toBe(texto)
  })
})

describe('textoMarco', () => {
  it('marco de semanas usa o limite', () => {
    expect(textoMarco(SEMANAS)).toBe('4 semanas cumpridas')
  })

  it('marco de 1 semana fica no singular', () => {
    expect(textoMarco({ ...SEMANAS, limite: 1 })).toBe('1 semana cumprida')
  })

  it('marco de horas traz o objetivo', () => {
    expect(textoMarco(HORAS)).toBe('10h em Violão')
  })
})

describe('chaveMarco', () => {
  it('distingue tipo, objetivo e limite, mas não a data', () => {
    const chaves = [SEMANAS, HORAS, { ...HORAS, objetivoId: 'o-2' }, { ...HORAS, limite: 50 }].map(chaveMarco)

    expect(new Set(chaves).size).toBe(4)
    expect(chaveMarco({ ...HORAS, alcancadoEm: '2026-01-01' })).toBe(chaveMarco(HORAS))
  })
})
