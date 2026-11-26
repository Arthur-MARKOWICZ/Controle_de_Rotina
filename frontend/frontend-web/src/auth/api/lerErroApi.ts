import { ApiError } from './authApi'
import { readApiJson } from '../session/apiClient'

type ProblemDetailBody = {
  detail?: string
  title?: string
  errors?: Array<{ property?: string; message?: string }>
  [extra: string]: unknown
}

/** Campos padrão do RFC 7807 (e o `errors` de validação), que não são "propriedades extras". */
const CAMPOS_PADRAO = new Set(['type', 'title', 'status', 'detail', 'instance', 'errors'])

/** Lê ProblemDetail (RFC 7807) e monta ApiError com mensagem útil para toasts. */
export async function lerErroApi(response: Response, fallback: string): Promise<ApiError> {
  try {
    const body = await readApiJson<ProblemDetailBody>(response)
    const deCampos = mensagemDeErrors(body.errors)
    const mensagem = body.detail || body.title || deCampos || fallback
    return new ApiError(response.status, mensagem, body.title, propriedadesExtras(body))
  } catch (error) {
    if (error instanceof ApiError) {
      return error
    }
    return new ApiError(response.status, fallback)
  }
}

function propriedadesExtras(body: ProblemDetailBody): Record<string, unknown> {
  if (!body || typeof body !== 'object') {
    return {}
  }
  return Object.fromEntries(Object.entries(body).filter(([chave]) => !CAMPOS_PADRAO.has(chave)))
}

function mensagemDeErrors(
  errors: ProblemDetailBody['errors'],
): string | undefined {
  if (!errors?.length) {
    return undefined
  }
  const partes = errors
    .map((e) => e.message)
    .filter((m): m is string => Boolean(m && m.trim()))
  return partes.length > 0 ? partes.join(' ') : undefined
}
