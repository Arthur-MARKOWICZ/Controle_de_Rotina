import { lerErroApi } from '../../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../../auth/session/apiClient'
import type { DiaSemana } from './capacidadeSemanalApi'

export type JanelaHorario = {
  diaSemana: DiaSemana
  /** HH:mm (BRT). */
  inicio: string
  fim: string
}

export async function listarJanelas(): Promise<JanelaHorario[]> {
  const response = await apiFetch('/capacidades/janelas')
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar as janelas de horário.')
  }
  return readApiJson<JanelaHorario[]>(response)
}

/** Substitui a semana inteira; lista vazia apaga todas. */
export async function salvarJanelas(janelas: JanelaHorario[]): Promise<JanelaHorario[]> {
  const response = await apiFetch('/capacidades/janelas', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(janelas),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível salvar as janelas de horário.')
  }
  return readApiJson<JanelaHorario[]>(response)
}
