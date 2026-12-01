import { describe, expect, it } from 'vitest'

import {
  estadoMetrica,
  interpretarValorExato,
  mensagemMetaInvalida,
  percentualMetrica,
  rotuloEstadoMetrica,
  xpMetricaDia,
} from './metrica'

describe('xpMetricaDia', () => {
  it('é 0 com valor 0 e sobe com o valor', () => {
    expect(xpMetricaDia(0, 20)).toBe(0)
    expect(xpMetricaDia(10, 20)).toBe(5)
    expect(xpMetricaDia(20, 20)).toBe(10)
  })

  it('tem teto na meta e mínimo de 1 XP', () => {
    expect(xpMetricaDia(25, 20)).toBe(10)
    expect(xpMetricaDia(1, 100)).toBe(1)
  })

  it('devolve 0 para meta inválida ou valor negativo', () => {
    expect(xpMetricaDia(5, 0)).toBe(0)
    expect(xpMetricaDia(-3, 20)).toBe(0)
  })
})

describe('estado e rótulo', () => {
  it('classifica vazio, parcial, completo e superou', () => {
    expect(estadoMetrica(0, 20)).toBe('VAZIO')
    expect(estadoMetrica(12, 20)).toBe('PARCIAL')
    expect(estadoMetrica(20, 20)).toBe('COMPLETO')
    expect(rotuloEstadoMetrica(0, 20)).toBe('')
    expect(rotuloEstadoMetrica(12, 20)).toBe('Parcial')
    expect(rotuloEstadoMetrica(20, 20)).toBe('Meta batida')
    expect(rotuloEstadoMetrica(25, 20)).toBe('Superou +5')
  })

  it('limita a barra a 100% e a 0%', () => {
    expect(percentualMetrica(12, 20)).toBe(60)
    expect(percentualMetrica(25, 20)).toBe(100)
    expect(percentualMetrica(-1, 20)).toBe(0)
    expect(percentualMetrica(5, 0)).toBe(0)
  })
})

describe('validações', () => {
  it('valida a meta entre 1 e 100000', () => {
    expect(mensagemMetaInvalida('')).toBe('Informe uma meta entre 1 e 100000.')
    expect(mensagemMetaInvalida(0)).toBe('Informe uma meta entre 1 e 100000.')
    expect(mensagemMetaInvalida(100001)).toBe('Informe uma meta entre 1 e 100000.')
    expect(mensagemMetaInvalida(1.5)).not.toBeNull()
    expect(mensagemMetaInvalida(1)).toBeNull()
    expect(mensagemMetaInvalida(100000)).toBeNull()
  })

  it('interpreta o valor exato só para inteiros a partir de 0', () => {
    expect(interpretarValorExato('25')).toBe(25)
    expect(interpretarValorExato(' 0 ')).toBe(0)
    expect(interpretarValorExato('')).toBeNull()
    expect(interpretarValorExato('-1')).toBeNull()
    expect(interpretarValorExato('2,5')).toBeNull()
    expect(interpretarValorExato('abc')).toBeNull()
    expect(interpretarValorExato('99999999999')).toBeNull()
  })
})
