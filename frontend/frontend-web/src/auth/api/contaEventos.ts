import type { UsuarioResponse } from './authApi'

/** Avisa a tela quando uma chamada devolve a conta (ex.: troca de e-mail no perfil). */
type Ouvinte = (conta: UsuarioResponse) => void

const ouvintes = new Set<Ouvinte>()

export function aoMudarConta(ouvinte: Ouvinte): () => void {
  ouvintes.add(ouvinte)
  return () => {
    ouvintes.delete(ouvinte)
  }
}

export function notificarConta(conta: UsuarioResponse): UsuarioResponse {
  ouvintes.forEach((ouvinte) => ouvinte(conta))
  return conta
}
