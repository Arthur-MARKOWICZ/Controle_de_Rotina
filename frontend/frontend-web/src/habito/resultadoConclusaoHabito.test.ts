import { describe, expect, it } from 'vitest'

import { resultadoConclusaoHabito, seloConclusaoHabito } from './resultadoConclusaoHabito'

describe('resultadoConclusaoHabito', () => {
  it('devolve PARCIAL com o rotulo "Parcial 25/30 min" quando faltou tempo', () => {
    expect(resultadoConclusaoHabito(25, 30)).toEqual({
      tipo: 'PARCIAL',
      rotulo: 'Parcial 25/30 min',
    })
  })

  it('devolve META no limite exato (30 de 30)', () => {
    expect(resultadoConclusaoHabito(30, 30)).toEqual({ tipo: 'META', rotulo: 'Meta batida' })
  })

  it('devolve META quando passou da meta (60 de 30), sem rotulo de parcial', () => {
    const resultado = resultadoConclusaoHabito(60, 30)
    expect(resultado.tipo).toBe('META')
    expect(resultado.rotulo).not.toMatch(/Parcial/)
  })

  it('devolve META com duracao 1 e minutos 1', () => {
    expect(resultadoConclusaoHabito(1, 1).tipo).toBe('META')
  })

  it.each([
    ['zero', 0, 30],
    ['negativo', -5, 30],
    ['NaN', Number.NaN, 30],
  ])('lanca RangeError para minutos %s, sem devolver selo', (_nome, minutos, duracao) => {
    expect(() => resultadoConclusaoHabito(minutos, duracao)).toThrow(RangeError)
    expect(() => resultadoConclusaoHabito(minutos, duracao)).toThrow(/Minutos inválidos/)
  })

  it('lanca RangeError para duracao 0', () => {
    expect(() => resultadoConclusaoHabito(10, 0)).toThrow(RangeError)
    expect(() => resultadoConclusaoHabito(10, 0)).toThrow(/Duração inválida/)
  })
})

describe('seloConclusaoHabito', () => {
  it('devolve o mesmo resultado quando os dados são válidos', () => {
    expect(seloConclusaoHabito(25, 30)).toEqual(resultadoConclusaoHabito(25, 30))
  })

  it('devolve null (sem selo) quando os minutos são inválidos', () => {
    expect(seloConclusaoHabito(0, 30)).toBeNull()
    expect(seloConclusaoHabito(Number.NaN, 30)).toBeNull()
  })

  it('devolve null quando a duração é inválida', () => {
    expect(seloConclusaoHabito(10, 0)).toBeNull()
  })
})
