import type { MarcoResponse } from './api/marcoApi'

/** 1 → "1 semana cumprida"; 12 → "12 semanas cumpridas". */
export function textoSemanasCumpridas(total: number): string {
  return total === 1 ? '1 semana cumprida' : `${total} semanas cumpridas`
}

export function textoMarco({ tipo, limite, objetivoTitulo }: MarcoResponse): string {
  return tipo === 'SEMANAS_CUMPRIDAS' ? textoSemanasCumpridas(limite) : `${limite}h em ${objetivoTitulo}`
}

export function chaveMarco({ tipo, objetivoId, limite }: MarcoResponse): string {
  return `${tipo}:${objetivoId}:${limite}`
}
