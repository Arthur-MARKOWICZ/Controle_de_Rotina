import { lerErroApi } from '../auth/api/lerErroApi'
import { apiFetch, readApiJson } from '../auth/session/apiClient'

// Tipos locais: trocar pelos gerados de api/schema após o contrato ser regenerado.
export type StatusIntegracaoGoogle = {
  disponivel: boolean
  conectado: boolean
  situacao: 'ATIVA' | 'REVOGADA' | null
  conectadoEm: string | null
  permissaoAgenda: boolean
  janelaOcupacao: { inicio: string; fim: string } | null
}

const BASE = '/integracoes/google'

/** `GET /integracoes/google`: disponível, conectado e situação. */
export async function buscarStatusGoogle(): Promise<StatusIntegracaoGoogle> {
  const response = await apiFetch(BASE)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível carregar a integração com o Google Calendar.')
  }
  return readApiJson<StatusIntegracaoGoogle>(response)
}

/** `GET /integracoes/google/instalar`: URL de consentimento; `ocupacao` pede também a leitura da agenda. */
export async function pedirUrlConsentimentoGoogle(ocupacao = false): Promise<string> {
  const response = await apiFetch(`${BASE}/instalar${ocupacao ? '?ocupacao=true' : ''}`)
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível iniciar a conexão com o Google.')
  }
  return (await readApiJson<{ url: string }>(response)).url
}

/** `POST /integracoes/google/conexoes`: troca o `code` do retorno pela conexão do usuário. */
export async function confirmarConexaoGoogle(code: string, state: string): Promise<StatusIntegracaoGoogle> {
  const response = await apiFetch(`${BASE}/conexoes`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ code, state }),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível concluir a conexão com o Google.')
  }
  return readApiJson<StatusIntegracaoGoogle>(response)
}

/** `DELETE /integracoes/google`: apaga o calendário no Google e a conexão. */
export async function desconectarGoogle(): Promise<void> {
  const response = await apiFetch(BASE, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível desconectar o Google.')
  }
}

/** `PUT /integracoes/google/ocupacao`: janela diária (`HH:mm`) do desconto de compromissos. */
export async function salvarOcupacaoGoogle(inicio: string, fim: string): Promise<StatusIntegracaoGoogle> {
  const response = await apiFetch(`${BASE}/ocupacao`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ inicio, fim }),
  })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível salvar o desconto de compromissos.')
  }
  return readApiJson<StatusIntegracaoGoogle>(response)
}

/** `DELETE /integracoes/google/ocupacao`: desativa o desconto e apaga a ocupação guardada. */
export async function desativarOcupacaoGoogle(): Promise<void> {
  const response = await apiFetch(`${BASE}/ocupacao`, { method: 'DELETE' })
  if (!response.ok) {
    throw await lerErroApi(response, 'Não foi possível desativar o desconto de compromissos.')
  }
}
