import { lerErroApi } from '../../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../../auth/session/apiClient'
import type { EsperaResumo } from '../../pendencia/api/espera'
import type { HabitoResumoResponse } from '../../planner/api/planoApi'
import type { Prioridade, StatusTarefa } from '../../tarefa/validation/tarefaForm'
import type { XpConclusao } from '../../xp/types'

export type StatusExecucao = 'NAO_INICIADO' | 'EM_ANDAMENTO' | 'CONCLUIDO' | 'ABORTADO'

export type TarefaResumoExecucao = {
  id: string
  titulo: string
  prioridade: Prioridade
  status: StatusTarefa
  duracaoMinutos: number
  projetoId?: string | null
  projetoNome?: string | null
  /** Esperas da própria tarefa. Ausente em payloads antigos. */
  esperas?: EsperaResumo[]
  /** Bloqueada por espera própria, de pai ou do projeto de origem. */
  bloqueada?: boolean
}

export type BlocoExecucaoResponse = {
  id: string
  duracaoMinutos: number
  ordem: number
  horaInicio?: string | null
  foraDaJanela?: boolean
}

export type ExecucaoResponse = {
  id: string | null
  blocoPlanoId: string | null
  status: StatusExecucao
  iniciadoEm: string | null
  concluidoEm: string | null
  abortadoEm: string | null
  xp?: XpConclusao | null
  pausaAtiva?: boolean
  pausaIniciadaEm?: string | null
  segundosPausaAcumulados?: number
}

export type ItemExecucaoResponse = {
  bloco: BlocoExecucaoResponse
  tarefaResumo: TarefaResumoExecucao | null
  habitoResumo?: HabitoResumoResponse | null
  execucao: ExecucaoResponse
}

export function tituloDoItemExecucao(item: ItemExecucaoResponse): string {
  return item.habitoResumo?.titulo ?? item.tarefaResumo?.titulo ?? 'Bloco'
}

export type PlanoAprovadoResumoResponse = {
  id: string
  data: string
  versao: number
}

export type ExecucoesDoDiaResponse = {
  planoAprovado: PlanoAprovadoResumoResponse | null
  itens: ItemExecucaoResponse[]
}

export function buildExecucoesQuery(data?: string): string {
  if (!data) {
    return '/execucoes'
  }
  const query = new URLSearchParams()
  query.set('data', data)
  return `/execucoes?${query.toString()}`
}

export async function listarExecucoes(data?: string): Promise<ExecucoesDoDiaResponse> {
  const response = await apiFetch(buildExecucoesQuery(data))
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar as execuções.')
  }
  return readApiJson<ExecucoesDoDiaResponse>(response)
}

/**
 * Sessão em andamento do usuário em qualquer plano (aprovado ou avulso), sem filtro de data.
 * `null` quando não há sessão (204).
 */
export async function buscarSessaoAtiva(): Promise<ItemExecucaoResponse | null> {
  const response = await apiFetch('/execucoes/ativa')
  if (response.status === 204) {
    return null
  }
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar a sessão ativa.')
  }
  return readApiJson<ItemExecucaoResponse>(response)
}

export async function iniciarExecucao(blocoId: string): Promise<ExecucaoResponse> {
  const response = await apiFetch('/execucoes/iniciar', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ blocoId }),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível iniciar a execução.')
  }
  return readApiJson<ExecucaoResponse>(response)
}

export async function concluirExecucao(id: string): Promise<ExecucaoResponse> {
  const response = await apiFetch(`/execucoes/${id}/concluir`, {
    method: 'POST',
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível concluir a execução.')
  }
  return readApiJson<ExecucaoResponse>(response)
}

export async function abortarExecucao(id: string): Promise<ExecucaoResponse> {
  const response = await apiFetch(`/execucoes/${id}/abortar`, {
    method: 'POST',
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível abortar a execução.')
  }
  return readApiJson<ExecucaoResponse>(response)
}

export async function pausarExecucao(id: string): Promise<ExecucaoResponse> {
  const response = await apiFetch(`/execucoes/${id}/pausar`, {
    method: 'POST',
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível iniciar a pausa Pomodoro.')
  }
  return readApiJson<ExecucaoResponse>(response)
}

export async function retomarExecucao(id: string): Promise<ExecucaoResponse> {
  const response = await apiFetch(`/execucoes/${id}/retomar`, {
    method: 'POST',
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível retomar o foco Pomodoro.')
  }
  return readApiJson<ExecucaoResponse>(response)
}
