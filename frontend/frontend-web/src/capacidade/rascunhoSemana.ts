import { ApiError } from '../auth/api/authApi'
import type { ReservaProjetoResponse } from '../projeto/api/reservaProjetoApi'
import type { CapacidadeOverrideResponse } from './api/capacidadeOverrideApi'
import type { CapacidadeResolvidaResponse } from './api/capacidadeResolvidaApi'
import type { CapacidadeSemanalResponse, DiaSemana } from './api/capacidadeSemanalApi'
import { parseDataIsoLocal } from './semana'

export const DIAS: { valor: DiaSemana; label: string; curto: string }[] = [
  { valor: 'SEGUNDA', label: 'Segunda', curto: 'Seg' },
  { valor: 'TERCA', label: 'Terça', curto: 'Ter' },
  { valor: 'QUARTA', label: 'Quarta', curto: 'Qua' },
  { valor: 'QUINTA', label: 'Quinta', curto: 'Qui' },
  { valor: 'SEXTA', label: 'Sexta', curto: 'Sex' },
  { valor: 'SABADO', label: 'Sábado', curto: 'Sáb' },
  { valor: 'DOMINGO', label: 'Domingo', curto: 'Dom' },
]

export const DIAS_UTEIS: DiaSemana[] = ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA', 'SEXTA']
export const FIM_DE_SEMANA: DiaSemana[] = ['SABADO', 'DOMINGO']
export const HORAS_MAX = 16
export const HORAS_STEP = 1
export const BARRA_ESCALA_MIN = 8
export const MINUTOS_RESERVA_MIN = 15
export const MINUTOS_RESERVA_STEP = 15

export type RascunhoHoras = Record<DiaSemana, number>
export type MinutosDraft = Record<string, number>

export function mapaPorDia(
  lista: CapacidadeSemanalResponse[],
): Partial<Record<DiaSemana, CapacidadeSemanalResponse>> {
  const mapa: Partial<Record<DiaSemana, CapacidadeSemanalResponse>> = {}
  for (const item of lista) {
    if (item.ativo) {
      mapa[item.diaSemana] = item
    }
  }
  return mapa
}

export function rascunhoDeCapacidades(lista: CapacidadeSemanalResponse[]): RascunhoHoras {
  const rascunho = {} as RascunhoHoras
  for (const { valor } of DIAS) {
    const item = lista.find((c) => c.diaSemana === valor && c.ativo)
    rascunho[valor] = item?.horas ?? 0
  }
  return rascunho
}

export function mapaOverridePorData(
  lista: CapacidadeOverrideResponse[],
): Record<string, CapacidadeOverrideResponse> {
  const mapa: Record<string, CapacidadeOverrideResponse> = {}
  for (const item of lista) {
    if (item.ativo) {
      mapa[item.data] = item
    }
  }
  return mapa
}

export function mapaResolvidaPorData(
  lista: CapacidadeResolvidaResponse[],
): Record<string, CapacidadeResolvidaResponse> {
  const mapa: Record<string, CapacidadeResolvidaResponse> = {}
  for (const item of lista) {
    mapa[item.data] = item
  }
  return mapa
}

export function formatarDataBr(iso: string): string {
  return parseDataIsoLocal(iso).toLocaleDateString('pt-BR', {
    day: '2-digit',
    month: '2-digit',
  })
}

export function totalHoras(rascunho: RascunhoHoras): number {
  return DIAS.reduce((acc, { valor }) => acc + rascunho[valor], 0)
}

export function mensagemErro(error: unknown, fallback: string): string {
  if (error instanceof ApiError || error instanceof Error) {
    return error.message
  }
  return fallback
}

export function reservasDoDia(
  reservas: ReservaProjetoResponse[],
  dia: DiaSemana,
): ReservaProjetoResponse[] {
  return reservas.filter((r) => r.diaSemana === dia)
}

export function somaMinutosReservados(reservas: ReservaProjetoResponse[]): number {
  return reservas.reduce((acc, r) => acc + r.minutosReservados, 0)
}

export function chaveReserva(reservaId: string): string {
  return reservaId
}

export function diasAlterados(
  rascunho: RascunhoHoras,
  porDia: Partial<Record<DiaSemana, CapacidadeSemanalResponse>>,
): DiaSemana[] {
  return DIAS.map(({ valor }) => valor).filter((dia) => {
    const salvo = porDia[dia]
    const horasSalvas = salvo?.horas ?? 0
    const temRegistro = salvo != null
    if (!temRegistro && rascunho[dia] === 0) {
      return false
    }
    if (!temRegistro) {
      return true
    }
    return rascunho[dia] !== horasSalvas
  })
}

export function mesclarSemanaisSalvas(
  atuais: CapacidadeSemanalResponse[],
  respostas: CapacidadeSemanalResponse[],
): CapacidadeSemanalResponse[] {
  let proximo = [...atuais]
  for (const item of respostas) {
    proximo = proximo.filter((c) => !(c.diaSemana === item.diaSemana && c.ativo && c.id !== item.id))
    const idx = proximo.findIndex((c) => c.id === item.id)
    if (idx >= 0) {
      proximo[idx] = item
    } else {
      proximo.push(item)
    }
  }
  return proximo
}

export function textoDiasAlterados(n: number): string {
  return n === 1 ? '1 dia alterado' : `${n} dias alterados`
}
