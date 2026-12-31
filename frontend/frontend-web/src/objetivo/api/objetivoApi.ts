import type { components } from '../../api/schema'
import { ApiError } from '../../auth/api/authApi'
import { lerErroApi } from '../../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../../auth/session/apiClient'

type Schemas = components['schemas']

export type ObjetivoResponse = Schemas['ObjetivoResponse']

export type StatusObjetivo = ObjetivoResponse['status']

export type CriarObjetivoRequest = Schemas['CriarObjetivoRequest']

export type AtualizarObjetivoRequest = Schemas['AtualizarObjetivoRequest']

export type PageObjetivo = Schemas['PagedModelObjetivoResponse']

export type ObjetivoResumo = Schemas['ObjetivoResumoResponse']

export type ObjetivoItens = Schemas['ObjetivoItensResponse']

export type ObjetivoEvolucao = Schemas['ObjetivoEvolucaoResponse']

export type PontoEvolucao = Schemas['PontoEvolucaoResponse']

export type Lancamento = Schemas['LancamentoResponse']

export type CriarLancamentoRequest = Schemas['CriarLancamentoRequest']

export type AtualizarLancamentoRequest = Schemas['AtualizarLancamentoRequest']

export type PageLancamento = Schemas['PagedModelLancamentoResponse']

export type CriarObjetivosLoteRequest = Schemas['CriarObjetivosLoteRequest']

export type ItemLote = Schemas['ItemLoteObjetivoRequest']

export type ListarObjetivosParams = {
  /** Só metas cujo período toca o ano (2000 a 2100). Não combina com `semPeriodo`. */
  ano?: number
  /** Só metas sem início e sem prazo. */
  semPeriodo?: boolean
  /** Vários status viram `status` repetido na query. `ATIVO` não pode vir junto com encerrados. */
  status?: StatusObjetivo[]
  page?: number
  size?: number
}

export function buildObjetivosQuery(filtro: ListarObjetivosParams = {}): string {
  const params = new URLSearchParams()
  for (const status of filtro.status ?? []) {
    params.append('status', status)
  }
  if (filtro.ano != null) {
    params.set('ano', String(filtro.ano))
  }
  if (filtro.semPeriodo) {
    params.set('semPeriodo', 'true')
  }
  params.set('page', String(filtro.page ?? 0))
  params.set('size', String(filtro.size ?? 20))
  return `/objetivos?${params.toString()}`
}

export async function listarObjetivos(filtro: ListarObjetivosParams = {}): Promise<PageObjetivo> {
  const response = await apiFetch(buildObjetivosQuery(filtro))
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar as metas.')
  }
  return readApiJson<PageObjetivo>(response)
}

export async function criarObjetivo(body: CriarObjetivoRequest): Promise<ObjetivoResponse> {
  const response = await apiFetch('/objetivos', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível criar a meta.')
  }
  return readApiJson<ObjetivoResponse>(response)
}

export async function buscarObjetivo(id: string): Promise<ObjetivoResponse> {
  const response = await apiFetch(`/objetivos/${id}`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar a meta.')
  }
  return readApiJson<ObjetivoResponse>(response)
}

export async function listarItensObjetivo(id: string): Promise<ObjetivoItens> {
  const response = await apiFetch(`/objetivos/${id}/itens`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar os itens vinculados.')
  }
  return readApiJson<ObjetivoItens>(response)
}

export async function obterEvolucaoObjetivo(id: string): Promise<ObjetivoEvolucao> {
  const response = await apiFetch(`/objetivos/${id}/evolucao`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar a evolução.')
  }
  return readApiJson<ObjetivoEvolucao>(response)
}

export async function atualizarObjetivo(
  id: string,
  body: AtualizarObjetivoRequest,
): Promise<ObjetivoResponse> {
  const response = await apiFetch(`/objetivos/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível atualizar a meta.')
  }
  return readApiJson<ObjetivoResponse>(response)
}

async function transicionar(id: string, acao: string, fallback: string): Promise<ObjetivoResponse> {
  const response = await apiFetch(`/objetivos/${id}/${acao}`, { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, fallback)
  }
  return readApiJson<ObjetivoResponse>(response)
}

export function concluirObjetivo(id: string): Promise<ObjetivoResponse> {
  return transicionar(id, 'concluir', 'Não foi possível concluir a meta.')
}

export function arquivarObjetivo(id: string): Promise<ObjetivoResponse> {
  return transicionar(id, 'arquivar', 'Não foi possível arquivar a meta.')
}

export function reabrirObjetivo(id: string): Promise<ObjetivoResponse> {
  return transicionar(id, 'reabrir', 'Não foi possível reabrir a meta.')
}

export async function listarLancamentos(
  objetivoId: string,
  page = 0,
  size = 20,
): Promise<PageLancamento> {
  const response = await apiFetch(`/objetivos/${objetivoId}/lancamentos?page=${page}&size=${size}`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar os lançamentos.')
  }
  return readApiJson<PageLancamento>(response)
}

/** O `id` vem de quem chama: repetir a mesma requisição não duplica. */
export async function criarLancamento(
  objetivoId: string,
  body: CriarLancamentoRequest,
): Promise<Lancamento> {
  const response = await apiFetch(`/objetivos/${objetivoId}/lancamentos`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível lançar o avanço.')
  }
  return readApiJson<Lancamento>(response)
}

export async function corrigirLancamento(
  objetivoId: string,
  id: string,
  body: AtualizarLancamentoRequest,
): Promise<Lancamento> {
  const response = await apiFetch(`/objetivos/${objetivoId}/lancamentos/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível corrigir o lançamento.')
  }
  return readApiJson<Lancamento>(response)
}

export async function removerLancamento(objetivoId: string, id: string): Promise<void> {
  const response = await apiFetch(`/objetivos/${objetivoId}/lancamentos/${id}`, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível remover o lançamento.')
  }
}

/** Onde o erro de validação aconteceu: `metas[1].titulo` vira `{ indice: 1, campo: 'titulo' }`. */
async function lerCampoDoLote(response: Response): Promise<{ indice: number; campo: string } | null> {
  try {
    const corpo = await readApiJson<{ errors?: { property?: string }[] }>(response)
    for (const erro of corpo.errors ?? []) {
      const achado = /^metas\[(\d+)\]\.?(.*)$/.exec(erro.property ?? '')
      if (achado) {
        return { indice: Number(achado[1]), campo: achado[2] }
      }
    }
  } catch {
    // Corpo que não é JSON não diz a meta; a mensagem geral já cobre.
  }
  return null
}

/** Cria todas as metas ou nenhuma. Os ids vêm de quem chama: repetir a requisição não duplica. */
export async function criarObjetivosLote(body: CriarObjetivosLoteRequest): Promise<ObjetivoResponse[]> {
  const response = await apiFetch('/objetivos/lote', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    const copia = response.clone()
    const erro = await lerErroApi(response, 'Não foi possível criar as metas.')
    const campo = await lerCampoDoLote(copia)
    throw new ApiError(erro.status, erro.message, erro.title, { ...erro.propriedades, ...campo })
  }
  return readApiJson<ObjetivoResponse[]>(response)
}
