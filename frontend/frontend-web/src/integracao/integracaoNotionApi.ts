import type { components } from '../api/schema'
import { lerErroApi } from '../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../auth/session/apiClient'

type Schemas = components['schemas']

export type StatusIntegracaoNotion = Schemas['StatusIntegracaoNotionResponse']
export type BaseNotion = Schemas['BaseNotionResponse']
export type ColunasNotion = Schemas['ColunasNotionResponse']
export type PedidoImportacaoNotion = Schemas['PedidoImportacaoNotionRequest']
export type PreviaNotion = Schemas['PreviaNotionResponse']
export type ResultadoImportacaoNotion = Schemas['ResultadoImportacaoNotionResponse']

const BASE = '/integracoes/notion'

const json = (method: string, corpo: unknown) => ({
  method,
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(corpo),
})

async function pedir<T>(caminho: string, fallback: string, init?: RequestInit): Promise<T> {
  const response = await apiFetch(`${BASE}${caminho}`, init)
  if (!response.ok) {
    throw await lerErroApi(response, fallback)
  }
  return readApiJson<T>(response)
}

export const buscarStatusNotion = () =>
  pedir<StatusIntegracaoNotion>('', 'Não foi possível carregar a integração com o Notion.')

/** `PUT /integracoes/notion`: o token vai só no corpo. */
export const conectarNotion = (token: string) =>
  pedir<StatusIntegracaoNotion>('', 'Não foi possível conectar o Notion.', json('PUT', { token }))

export async function desconectarNotion(): Promise<void> {
  const response = await apiFetch(BASE, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível desconectar o Notion.')
  }
}

export const listarBasesNotion = () =>
  pedir<BaseNotion[]>('/bases', 'Não foi possível listar as bases do Notion.')

export const buscarColunasNotion = (baseId: string) =>
  pedir<ColunasNotion>(`/bases/${encodeURIComponent(baseId)}/colunas`, 'Não foi possível ler as colunas da base.')

export const preverImportacaoNotion = (pedido: PedidoImportacaoNotion) =>
  pedir<PreviaNotion>('/previa', 'Não foi possível montar a prévia.', json('POST', pedido))

export const importarNotion = (pedido: PedidoImportacaoNotion) =>
  pedir<ResultadoImportacaoNotion>('/importacoes', 'Não foi possível importar do Notion.', json('POST', pedido))
