import { lerErroApi } from '../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../auth/session/apiClient'

export type StatusIcalFeed = {
  ativo: boolean
  /** `HH:mm`; `null` = blocos como evento de dia inteiro. */
  inicioDia: string | null
  criadoEm: string | null
}

const BASE = '/calendario/feed'

/** `GET /calendario/feed`: nunca traz o token. */
export async function buscarStatusIcalFeed(): Promise<StatusIcalFeed> {
  const response = await apiFetch(BASE)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar o feed do calendário.')
  }
  return readApiJson<StatusIcalFeed>(response)
}

/** `POST /calendario/feed`: a URL só existe nesta resposta e invalida a anterior. */
export async function gerarIcalFeed(): Promise<string> {
  const response = await apiFetch(BASE, { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível gerar a URL.')
  }
  const { token } = await readApiJson<{ token: string }>(response)
  return `${window.location.origin}${BASE}.ics?token=${token}`
}

/** `PUT /calendario/feed`: grava ou limpa (`null`) o horário de início do dia. */
export async function configurarIcalFeed(inicioDia: string | null): Promise<StatusIcalFeed> {
  const response = await apiFetch(BASE, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ inicioDia }),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível salvar o horário.')
  }
  return readApiJson<StatusIcalFeed>(response)
}

/** `DELETE /calendario/feed`: a URL passa a responder 404. */
export async function desativarIcalFeed(): Promise<void> {
  const response = await apiFetch(BASE, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível desativar o feed.')
  }
}
