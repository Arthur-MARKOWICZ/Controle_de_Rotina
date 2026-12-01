import type { EstadoMetrica } from './api/habitoApi'

export const META_MAXIMA = 100000
export const XP_CHEIO_METRICA = 10

/** Espelho de `XpMotor.xpMetricaDia`: 0 com valor 0; senão `max(1, round(10 × min(valor, meta) / meta))`. */
export function xpMetricaDia(valor: number, meta: number): number {
  if (valor <= 0 || meta <= 0) {
    return 0
  }
  return Math.max(1, Math.round((XP_CHEIO_METRICA * Math.min(valor, meta)) / meta))
}

export function estadoMetrica(valor: number, meta: number): EstadoMetrica {
  if (valor <= 0) {
    return 'VAZIO'
  }
  return valor >= meta ? 'COMPLETO' : 'PARCIAL'
}

/** Porcentagem da barra, limitada a 100. */
export function percentualMetrica(valor: number, meta: number): number {
  if (meta <= 0) {
    return 0
  }
  return Math.min(100, Math.max(0, Math.round((valor / meta) * 100)))
}

/** Texto do marcador (além da cor): "Parcial", "Meta batida" ou "Superou +N"; vazio quando não há marcador. */
export function rotuloEstadoMetrica(valor: number, meta: number): string {
  const estado = estadoMetrica(valor, meta)
  if (estado === 'VAZIO') {
    return ''
  }
  if (estado === 'PARCIAL') {
    return 'Parcial'
  }
  return valor > meta ? `Superou +${valor - meta}` : 'Meta batida'
}

export function mensagemMetaInvalida(meta: number | ''): string | null {
  if (meta === '' || !Number.isInteger(meta) || meta < 1 || meta > META_MAXIMA) {
    return `Informe uma meta entre 1 e ${META_MAXIMA}.`
  }
  return null
}

/** Interpreta o campo de valor exato; `null` quando vazio, negativo, decimal ou fora do inteiro seguro. */
export function interpretarValorExato(texto: string): number | null {
  const limpo = texto.trim()
  if (!/^\d+$/.test(limpo)) {
    return null
  }
  const n = Number(limpo)
  return n <= 2_000_000_000 ? n : null
}

export const MENSAGEM_VALOR_INVALIDO = 'Informe um número a partir de 0.'
