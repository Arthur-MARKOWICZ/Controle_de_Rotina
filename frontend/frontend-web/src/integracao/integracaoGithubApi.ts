import type { components } from '../api/schema'
import { lerErroApi } from '../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../auth/session/apiClient'

type Schemas = components['schemas']

export type StatusIntegracaoGithub = Schemas['StatusIntegracaoGithubResponse']
export type RepositorioGithub = Schemas['RepositorioGithubResponse']
export type GithubSugestaoResponse = Schemas['GithubSugestaoResponse']
export type AceitarSugestaoRequest = Schemas['AceitarSugestaoRequest']
export type TarefaDeSugestaoResponse = Schemas['TarefaResponse']

const BASE = '/integracoes/github'

/** `GET /integracoes/github`: disponível, conectado e conta. */
export async function buscarStatusGithub(): Promise<StatusIntegracaoGithub> {
  const response = await apiFetch(BASE)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar a integração com o GitHub.')
  }
  return readApiJson<StatusIntegracaoGithub>(response)
}

/** `GET /integracoes/github/repositorios`: repositórios que a instalação do usuário acessa. */
export async function listarRepositoriosGithub(): Promise<RepositorioGithub[]> {
  const response = await apiFetch(`${BASE}/repositorios`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar os repositórios do GitHub.')
  }
  return readApiJson<RepositorioGithub[]>(response)
}

/** `GET /integracoes/github/instalar`: URL da instalação do App no GitHub, com `state` assinado. */
export async function pedirUrlInstalacaoGithub(): Promise<string> {
  const response = await apiFetch(`${BASE}/instalar`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível iniciar a conexão com o GitHub.')
  }
  const body = await readApiJson<Schemas['UrlInstalacaoGithubResponse']>(response)
  return body.url
}

/** `GET /integracoes/github/gerenciar`: URL da página da instalação no GitHub (liberar/retirar repositórios). */
export async function pedirUrlGerenciarGithub(): Promise<string> {
  const response = await apiFetch(`${BASE}/gerenciar`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível abrir a página do GitHub.')
  }
  const body = await readApiJson<Schemas['UrlGerenciarGithubResponse']>(response)
  return body.url
}

/** `POST /integracoes/github/instalacoes`: liga a instalação que voltou do GitHub ao usuário. */
export async function confirmarInstalacaoGithub(
  installationId: number,
  state: string,
): Promise<StatusIntegracaoGithub> {
  const body: Schemas['ConfirmarInstalacaoGithubRequest'] = { installationId, state }
  const response = await apiFetch(`${BASE}/instalacoes`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível concluir a conexão com o GitHub.')
  }
  return readApiJson<StatusIntegracaoGithub>(response)
}

/** `DELETE /integracoes/github`: desinstala o App no GitHub e apaga a conexão. */
export async function desconectarGithub(): Promise<void> {
  const response = await apiFetch(BASE, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível desconectar o GitHub.')
  }
}

/** `GET /integracoes/github/sugestoes`: sugestões pendentes (filtro opcional por projeto). */
export async function listarSugestoesGithub(projetoId?: string): Promise<GithubSugestaoResponse[]> {
  const params = new URLSearchParams()
  if (projetoId) {
    params.set('projetoId', projetoId)
  }
  const query = params.toString()
  const response = await apiFetch(`${BASE}/sugestoes${query ? `?${query}` : ''}`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar as sugestões do GitHub.')
  }
  return readApiJson<GithubSugestaoResponse[]>(response)
}

/** `POST /integracoes/github/sugestoes/{id}/aceitar`: cria tarefa a partir da sugestão. */
export async function aceitarSugestaoGithub(
  id: string,
  body?: AceitarSugestaoRequest,
): Promise<TarefaDeSugestaoResponse> {
  const response = await apiFetch(`${BASE}/sugestoes/${id}/aceitar`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body ?? {}),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível aceitar a sugestão.')
  }
  return readApiJson<TarefaDeSugestaoResponse>(response)
}

/** `POST /integracoes/github/sugestoes/{id}/descartar`: marca a sugestão como descartada. */
export async function descartarSugestaoGithub(id: string): Promise<void> {
  const response = await apiFetch(`${BASE}/sugestoes/${id}/descartar`, { method: 'POST' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível descartar a sugestão.')
  }
}
