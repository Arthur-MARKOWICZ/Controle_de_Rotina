const ACCESS_TOKEN_KEY = 'controle_rotina_access_token'

type TokenListener = (token: string | null) => void

const listeners = new Set<TokenListener>()

function notify(token: string | null): void {
  for (const listener of listeners) {
    listener(token)
  }
}

/** Observa mudanças do access token (ex.: limpeza após refresh falhar). */
export function subscribeAccessToken(listener: TokenListener): () => void {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export function getAccessToken(): string | null {
  return sessionStorage.getItem(ACCESS_TOKEN_KEY)
}

const SAIDA_KEY = 'controle_rotina_saida_em'

/** Instante da última saída neste navegador: o token é por aba, isto é como as outras ficam sabendo. */
export function ultimaSaida(): string | null {
  return localStorage.getItem(SAIDA_KEY)
}

function registrarSaida(): void {
  localStorage.setItem(SAIDA_KEY, String(Date.now()))
}

// Em memória de propósito: um reload (ou link colado) volta a preservar o destino no login.
let saidaExplicita = false

/** O usuário clicou em sair: o login não deve devolvê-lo à rota em que estava. */
export function marcarSaidaExplicita(): void {
  saidaExplicita = true
  registrarSaida()
}

export function houveSaidaExplicita(): boolean {
  return saidaExplicita
}

export function setAccessToken(token: string): void {
  saidaExplicita = false
  sessionStorage.setItem(ACCESS_TOKEN_KEY, token)
  notify(token)
}

export function clearAccessToken(): void {
  sessionStorage.removeItem(ACCESS_TOKEN_KEY)
  notify(null)
}

const AVISO_CONTA_EXCLUIDA_KEY = 'controle_rotina_conta_excluida'

/** Encerra a sessão local porque a conta não existe mais; o login mostra o aviso uma vez. */
export function encerrarSessaoContaExcluida(): void {
  sessionStorage.setItem(AVISO_CONTA_EXCLUIDA_KEY, '1')
  registrarSaida()
  clearAccessToken()
}

export function temAvisoContaExcluida(): boolean {
  return sessionStorage.getItem(AVISO_CONTA_EXCLUIDA_KEY) === '1'
}

export function limparAvisoContaExcluida(): void {
  sessionStorage.removeItem(AVISO_CONTA_EXCLUIDA_KEY)
}
