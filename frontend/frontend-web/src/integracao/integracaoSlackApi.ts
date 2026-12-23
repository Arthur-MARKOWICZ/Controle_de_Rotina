import { lerErroApi } from '../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../auth/session/apiClient'

export type StatusIntegracaoSlack = {
  disponivel: boolean
  conectado: boolean
  situacao: 'ATIVA' | 'REVOGADA' | null
  /** `null` = mensagem direta. */
  canal: string | null
  erroEnvio: string | null
  conectadoEm: string | null
}

const BASE = '/integracoes/slack'

const json = (method: string, corpo: unknown) => ({
  method,
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(corpo),
})

/** `GET /integracoes/slack`: disponível, conectado, destino e problema do último envio. */
export async function buscarStatusSlack(): Promise<StatusIntegracaoSlack> {
  const response = await apiFetch(BASE)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar a integração com o Slack.')
  }
  return readApiJson<StatusIntegracaoSlack>(response)
}

/** `GET /integracoes/slack/instalar`: URL de autorização do Slack, com `state` assinado. */
export async function pedirUrlAutorizacaoSlack(): Promise<string> {
  const response = await apiFetch(`${BASE}/instalar`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível iniciar a conexão com o Slack.')
  }
  return (await readApiJson<{ url: string }>(response)).url
}

/** `POST /integracoes/slack/conexoes`: troca o `code` do retorno pela conexão do usuário. */
export async function confirmarConexaoSlack(code: string, state: string): Promise<StatusIntegracaoSlack> {
  const response = await apiFetch(`${BASE}/conexoes`, json('POST', { code, state }))
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível concluir a conexão com o Slack.')
  }
  return readApiJson<StatusIntegracaoSlack>(response)
}

/** `PUT /integracoes/slack/destino`: envia o teste e grava o destino (`null` = mensagem direta). */
export async function salvarDestinoSlack(canal: string | null): Promise<StatusIntegracaoSlack> {
  const response = await apiFetch(`${BASE}/destino`, json('PUT', { canal }))
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível salvar o destino.')
  }
  return readApiJson<StatusIntegracaoSlack>(response)
}

/** `DELETE /integracoes/slack`: apaga a conexão. */
export async function desconectarSlack(): Promise<void> {
  const response = await apiFetch(BASE, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível desconectar o Slack.')
  }
}
