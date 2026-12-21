import type { components } from '../api/schema'
import { lerErroApi } from '../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../auth/session/apiClient'

export type AutorizacaoDispositivo = components['schemas']['AutorizacaoDispositivoResponse']
export type AgenteConectado = components['schemas']['AgenteResponse']

const BASE = '/auth/dispositivo'

function autorizacaoUrl(userCode: string): string {
  return `${BASE}/autorizacoes/${encodeURIComponent(userCode)}`
}

export async function consultarAutorizacao(userCode: string): Promise<AutorizacaoDispositivo> {
  const response = await apiFetch(autorizacaoUrl(userCode))
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível consultar o código.')
  }
  return readApiJson<AutorizacaoDispositivo>(response)
}

async function decidir(userCode: string, acao: 'aprovar' | 'negar'): Promise<void> {
  const response = await apiFetch(`${autorizacaoUrl(userCode)}/${acao}`, { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível registrar a decisão.')
  }
}

export const aprovarAutorizacao = (userCode: string) => decidir(userCode, 'aprovar')

export const negarAutorizacao = (userCode: string) => decidir(userCode, 'negar')

export async function listarAgentes(): Promise<AgenteConectado[]> {
  const response = await apiFetch(`${BASE}/agentes`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar os agentes.')
  }
  return readApiJson<AgenteConectado[]>(response)
}

export async function revogarAgente(id: string): Promise<void> {
  const response = await apiFetch(`${BASE}/agentes/${encodeURIComponent(id)}`, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível revogar o agente.')
  }
}
