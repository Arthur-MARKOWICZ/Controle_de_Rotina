import type { components } from '../../api/schema'
import { lerErroApi } from './lerErroApi'
import { apiFetch, readApiJson } from '../session/apiClient'

export type SessaoAtiva = components['schemas']['SessaoResponse']

export async function listarSessoes(): Promise<SessaoAtiva[]> {
  const response = await apiFetch('/auth/sessoes')
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar as sessões.')
  }
  return readApiJson<SessaoAtiva[]>(response)
}

export async function encerrarSessao(id: string): Promise<void> {
  const response = await apiFetch(`/auth/sessoes/${encodeURIComponent(id)}`, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível encerrar a sessão. Tente novamente.')
  }
}

export async function encerrarOutrasSessoes(): Promise<void> {
  const response = await apiFetch('/auth/sessoes/revogar-outras', { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível encerrar as outras sessões. Tente novamente.')
  }
}
