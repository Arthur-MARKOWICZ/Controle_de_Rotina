/** Leva o navegador para fora do app (ex.: página de instalação do GitHub). Isolado para os testes. */
export function irParaUrlExterna(url: string): void {
  window.location.assign(url)
}

/**
 * Abre uma nova aba JÁ no clique (síncrono, senão o navegador bloqueia o popup) e a leva para a URL
 * quando `obterUrl` resolver. `opener` é zerado na hora, o que equivale a `noopener`. Se `obterUrl`
 * falhar, a aba em branco é fechada e o erro propaga. Se o navegador bloqueou a aba, tenta abrir de
 * novo ao final. Isolado para os testes.
 */
export async function abrirEmNovaAba(obterUrl: () => Promise<string>): Promise<void> {
  const aba = window.open('about:blank', '_blank')
  if (aba) {
    aba.opener = null
  }
  let url: string
  try {
    url = await obterUrl()
  } catch (error) {
    aba?.close()
    throw error
  }
  if (aba) {
    aba.location.href = url
  } else {
    window.open(url, '_blank', 'noopener,noreferrer')
  }
}
