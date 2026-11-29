import type { components } from '../api/schema'
import { lerErroApi } from '../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../auth/session/apiClient'

type Schemas = components['schemas']

export type StatusIntegracaoGithub = Schemas['StatusIntegracaoGithubResponse']
export type RepositorioGithub = Schemas['RepositorioGithubResponse']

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
