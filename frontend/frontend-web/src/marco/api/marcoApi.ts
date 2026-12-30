import type { components } from '../../api/schema'
import { lerErroApi } from '../../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../../auth/session/apiClient'

type Schemas = components['schemas']

export type MarcoResponse = Schemas['MarcoResponse']

export type SemanasCumpridasResponse = Schemas['SemanasCumpridasResponse']

/** `GET /historico/marcos`: todos os marcos, do mais recente ao mais antigo. */
export async function listarMarcos(): Promise<MarcoResponse[]> {
  const response = await apiFetch('/historico/marcos')
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar os marcos.')
  }
  return readApiJson(response)
}

/** `GET /historico/semanas-cumpridas`: total e as 26 últimas semanas encerradas. */
export async function consultarSemanasCumpridas(): Promise<SemanasCumpridasResponse> {
  const response = await apiFetch('/historico/semanas-cumpridas')
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar as semanas cumpridas.')
  }
  return readApiJson(response)
}
