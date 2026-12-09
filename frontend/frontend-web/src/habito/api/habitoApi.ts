import type { Pagina } from '../../api/pagina'
import { lerErroApi } from '../../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../../auth/session/apiClient'
import type { ObjetivoResumo } from '../../objetivo/api/objetivoApi'
import type { TagResumo } from '../../tag/api/tagApi'
import type { DiaSemana } from '../../capacidade/api/capacidadeSemanalApi'
import type { ExecucaoResponse, StatusExecucao } from '../../execucao/api/execucaoApi'

export type StatusHabito = 'ATIVO' | 'PAUSADO'

export type TipoHabito = 'TEMPO' | 'METRICA'

export type EstadoMetrica = 'VAZIO' | 'PARCIAL' | 'COMPLETO'

export type HabitoResponse = {
  id: string
  titulo: string
  descricao: string | null
  /** Ausente em payloads antigos (= `TEMPO`). */
  tipo?: TipoHabito
  /** Nulo em hábito `METRICA`. */
  duracaoMinutos: number | null
  unidade?: string | null
  metaDiaria?: number | null
  diasSemana: DiaSemana[]
  horarioPreferencial: string | null
  /** Ausente em servidor anterior à H-02 (= nenhum). */
  lembretesMinutosAntes?: number[]
  status: StatusHabito
  streakAtual: number
  melhorStreak: number
  createdAt: string
  updatedAt: string
  deletedAt: string | null
  deletada: boolean
  tags?: TagResumo[]
  /** Só vínculos diretos; ausente em payloads antigos. */
  objetivos?: ObjetivoResumo[]
  tagMatchScore?: number | null
  /** Posição manual na lista. Ausente em payloads antigos. */
  ordem?: number
}

export type PageHabito = Pagina<HabitoResponse>

export type ListarHabitosParams = {
  status?: StatusHabito
  incluirDeletadas?: boolean
  somenteDeletadas?: boolean
  page?: number
  size?: number
  tagIds?: string[]
}

export type CriarHabitoRequest = {
  titulo: string
  descricao?: string | null
  tipo?: TipoHabito
  /** Omitido em `METRICA`. */
  duracaoMinutos?: number
  unidade?: string
  metaDiaria?: number
  diasSemana: DiaSemana[]
  horarioPreferencial?: string | null
  lembretesMinutosAntes?: number[]
  tagIds?: string[]
  objetivoIds?: string[]
}

export type AtualizarHabitoRequest = {
  titulo?: string
  descricao?: string | null
  duracaoMinutos?: number
  unidade?: string
  metaDiaria?: number
  diasSemana?: DiaSemana[]
  horarioPreferencial?: string | null
  lembretesMinutosAntes?: number[]
  tagIds?: string[]
  objetivoIds?: string[]
}

function appendAll(params: URLSearchParams, key: string, values?: string[]) {
  if (!values?.length) {
    return
  }
  for (const value of values) {
    params.append(key, value)
  }
}

export function buildHabitosQuery(filtro: ListarHabitosParams = {}): string {
  const params = new URLSearchParams()
  if (filtro.status) {
    params.set('status', filtro.status)
  }
  if (filtro.incluirDeletadas != null) {
    params.set('incluirDeletadas', String(filtro.incluirDeletadas))
  }
  if (filtro.somenteDeletadas != null) {
    params.set('somenteDeletadas', String(filtro.somenteDeletadas))
  }
  appendAll(params, 'tagId', filtro.tagIds)
  params.set('page', String(filtro.page ?? 0))
  params.set('size', String(filtro.size ?? 20))
  return `/habitos?${params.toString()}`
}

export async function listarHabitos(filtro: ListarHabitosParams = {}): Promise<PageHabito> {
  const response = await apiFetch(buildHabitosQuery(filtro))
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar os hábitos.')
  }
  return (await response.json()) as PageHabito
}

export async function criarHabito(body: CriarHabitoRequest): Promise<HabitoResponse> {
  const response = await apiFetch('/habitos', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível criar o hábito.')
  }
  return (await response.json()) as HabitoResponse
}

export async function buscarHabito(id: string): Promise<HabitoResponse> {
  const response = await apiFetch(`/habitos/${id}`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar o hábito.')
  }
  return (await response.json()) as HabitoResponse
}

export async function atualizarHabito(
  id: string,
  body: AtualizarHabitoRequest,
): Promise<HabitoResponse> {
  const response = await apiFetch(`/habitos/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível atualizar o hábito.')
  }
  return (await response.json()) as HabitoResponse
}

export async function pausarHabito(id: string): Promise<HabitoResponse> {
  const response = await apiFetch(`/habitos/${id}/pausar`, { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível pausar o hábito.')
  }
  return (await response.json()) as HabitoResponse
}

export async function reativarHabito(id: string): Promise<HabitoResponse> {
  const response = await apiFetch(`/habitos/${id}/reativar`, { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível reativar o hábito.')
  }
  return (await response.json()) as HabitoResponse
}

export async function excluirHabito(id: string): Promise<void> {
  const response = await apiFetch(`/habitos/${id}`, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível excluir o hábito.')
  }
}

export async function restaurarHabito(id: string): Promise<HabitoResponse> {
  const response = await apiFetch(`/habitos/${id}/restore`, { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível restaurar o hábito.')
  }
  return (await response.json()) as HabitoResponse
}

export async function reordenarHabitos(ids: string[]): Promise<void> {
  const response = await apiFetch('/habitos/ordem', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ids }),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível reordenar os hábitos.')
  }
}

export type SlotExecucaoHabito = {
  blocoId: string
  execucaoId: string | null
  status: StatusExecucao
  iniciadoEm: string | null
}

export type HabitoDoDia = {
  id: string
  titulo: string
  /** Ausente em payloads antigos (= `TEMPO`). */
  tipo?: TipoHabito
  duracaoMinutos: number | null
  unidade?: string | null
  metaDiaria?: number | null
  valor?: number | null
  estado?: EstadoMetrica | null
  superou?: boolean | null
  xpDoDia?: number | null
  horarioPreferencial: string | null
  streakAtual: number
  cumprido: boolean
  noPlanoAprovado: boolean
  execucaoAvulsa: SlotExecucaoHabito | null
  execucaoNoPlano: SlotExecucaoHabito | null
}

export async function listarHabitosDoDia(data?: string): Promise<HabitoDoDia[]> {
  const params = new URLSearchParams()
  if (data) {
    params.set('data', data)
  }
  const query = params.toString()
  const response = await apiFetch(query ? `/habitos/do-dia?${query}` : '/habitos/do-dia')
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar os hábitos do dia.')
  }
  return readApiJson<HabitoDoDia[]>(response)
}

export async function iniciarHabitoAvulso(
  habitoId: string,
  data?: string,
): Promise<ExecucaoResponse> {
  const params = new URLSearchParams()
  if (data) {
    params.set('data', data)
  }
  const query = params.toString()
  const response = await apiFetch(
    query ? `/habitos/${habitoId}/iniciar?${query}` : `/habitos/${habitoId}/iniciar`,
    { method: 'POST' },
  )
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível iniciar o hábito.')
  }
  return readApiJson<ExecucaoResponse>(response)
}

/**
 * Conclui o hábito sem timer. `minutos` é o tempo que o usuário diz ter dedicado;
 * sem ele o backend usa a duração do hábito.
 */
export async function concluirHabitoDireto(
  habitoId: string,
  data?: string,
  minutos?: number,
): Promise<ExecucaoResponse> {
  const params = new URLSearchParams()
  if (data) {
    params.set('data', data)
  }
  const query = params.toString()
  const init: RequestInit =
    minutos === undefined
      ? { method: 'POST' }
      : {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ minutos }),
        }
  const response = await apiFetch(
    query
      ? `/habitos/${habitoId}/concluir-direto?${query}`
      : `/habitos/${habitoId}/concluir-direto`,
    init,
  )
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível concluir o hábito.')
  }
  return readApiJson<ExecucaoResponse>(response)
}

export type OrigemTempo = 'TIMER' | 'INFORMADO' | 'MISTO'

export type HabitoHistoricoDia = {
  data: string
  minutosDedicados: number
  metaMinutos: number
  suficiente: boolean
  origem: OrigemTempo
}

/** Cumprimentos do hábito por dia; sem datas, o backend usa os últimos 84 dias (BRT). */
export async function buscarHistoricoHabito(
  habitoId: string,
  dataDe?: string,
  dataAte?: string,
): Promise<HabitoHistoricoDia[]> {
  const params = new URLSearchParams()
  if (dataDe) {
    params.set('dataDe', dataDe)
  }
  if (dataAte) {
    params.set('dataAte', dataAte)
  }
  const query = params.toString()
  const response = await apiFetch(
    query ? `/habitos/${habitoId}/historico?${query}` : `/habitos/${habitoId}/historico`,
  )
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar o histórico.')
  }
  return readApiJson<HabitoHistoricoDia[]>(response)
}

export type ClassificacaoHabito = 'PARADO' | 'ATENCAO' | 'EM_DIA'

/** Um hábito ativo no panorama; a lista já vem ordenada por risco (parado, atenção, em dia). */
export type HabitoPanorama = {
  id: string
  titulo: string
  tipo: TipoHabito
  /** Nulo quando a janela não tem dias previstos. */
  aderencia14d: number | null
  aderenciaAnterior14d: number | null
  streakAtual: number
  melhorStreak: number
  diasSemCumprimento: number
  classificacao: ClassificacaoHabito
}

export async function buscarPanoramaHabitos(): Promise<HabitoPanorama[]> {
  const response = await apiFetch('/habitos/panorama')
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar o histórico dos hábitos.')
  }
  return readApiJson<HabitoPanorama[]>(response)
}

export type ProgressoXp = {
  xpTotal: number
  nivel: number
  xpNoNivel: number
  xpParaProximoNivel: number
}

export type MetricaDia = {
  habitoId: string
  data: string
  valor: number
  metaDia: number
  estado: EstadoMetrica
  superou: boolean
  xpDoDia: number
  xpAnterior: number
  streakAtual: number
  melhorStreak: number
  progresso: ProgressoXp
}

export type HabitoMetricaHistoricoDia = {
  data: string
  valor: number
  metaDia: number
  estado: EstadoMetrica
  superou: boolean
  xp: number
}

/** Soma `delta` (pode ser negativo) ao valor de hoje; o servidor nunca deixa abaixo de 0. */
export async function lancarMetrica(habitoId: string, delta: number): Promise<MetricaDia> {
  const response = await apiFetch(`/habitos/${habitoId}/metrica/lancamentos`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ delta }),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível registrar o lançamento.')
  }
  return readApiJson<MetricaDia>(response)
}

/** Define o valor exato de hoje. */
export async function definirValorMetrica(habitoId: string, valor: number): Promise<MetricaDia> {
  const response = await apiFetch(`/habitos/${habitoId}/metrica/dia`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ valor }),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível registrar o valor.')
  }
  return readApiJson<MetricaDia>(response)
}

/** Dias com valor > 0, do mais recente ao mais antigo; sem datas, os últimos 84 dias (BRT). */
export async function buscarHistoricoMetrica(
  habitoId: string,
  dataDe?: string,
  dataAte?: string,
): Promise<HabitoMetricaHistoricoDia[]> {
  const params = new URLSearchParams()
  if (dataDe) {
    params.set('dataDe', dataDe)
  }
  if (dataAte) {
    params.set('dataAte', dataAte)
  }
  const query = params.toString()
  const response = await apiFetch(
    query
      ? `/habitos/${habitoId}/metrica/historico?${query}`
      : `/habitos/${habitoId}/metrica/historico`,
  )
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar o histórico de métrica.')
  }
  return readApiJson<HabitoMetricaHistoricoDia[]>(response)
}
