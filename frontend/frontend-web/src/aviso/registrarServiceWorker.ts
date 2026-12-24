/** Registra o sw.js (instalação e avisos). Sem suporte ou recusado, o app segue igual. */
export async function registrarServiceWorker(): Promise<void> {
  try {
    await navigator.serviceWorker?.register('/sw.js')
  } catch {
    // contexto inseguro ou service worker bloqueado pelo navegador
  }
}
