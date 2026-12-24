const CHAVE = 'aviso-bloco-ligado'

/** Preferência por aparelho: só existe neste navegador. */
export function lerAvisoLigado(): boolean {
  return localStorage.getItem(CHAVE) === '1'
}

export function gravarAvisoLigado(ligado: boolean): void {
  if (ligado) localStorage.setItem(CHAVE, '1')
  else localStorage.removeItem(CHAVE)
}

export function suportaNotificacao(): boolean {
  return 'Notification' in window && 'serviceWorker' in navigator
}

export function avisoAtivo(): boolean {
  return suportaNotificacao() && Notification.permission === 'granted' && lerAvisoLigado()
}
