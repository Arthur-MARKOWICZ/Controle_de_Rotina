import { ApiError } from '../../auth/api/authApi'
import type { Passo } from './planejamento'

export type ErroDoLote = { metaId: string | null; mensagem: string; passo: Passo | null }

function passoDoErro(erro: ApiError): Passo {
  const campo = typeof erro.propriedades.campo === 'string' ? erro.propriedades.campo : ''
  const titulo = erro.title ?? ''
  if (campo.startsWith('habito') || /hábito|alvo diário|unidade/i.test(titulo)) {
    return 3
  }
  return /^(inicio|prazo)/.test(campo) || /período|prazo/i.test(titulo) ? 2 : 1
}

/** Liga o erro da API à meta (pelo `indice` na lista enviada) e ao passo do campo que falhou. */
export function lerErroDoLote(erro: unknown, idsEnviados: string[]): ErroDoLote {
  if (!(erro instanceof ApiError)) {
    return { metaId: null, mensagem: 'Não foi possível criar as metas. Tente novamente.', passo: null }
  }
  const indice = erro.propriedades.indice
  const metaId = typeof indice === 'number' ? (idsEnviados[indice] ?? null) : null
  return { metaId, mensagem: erro.message, passo: metaId ? passoDoErro(erro) : null }
}
