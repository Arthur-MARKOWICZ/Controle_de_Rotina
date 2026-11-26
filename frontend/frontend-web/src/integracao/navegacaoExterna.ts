/** Leva o navegador para fora do app (ex.: página de instalação do GitHub). Isolado para os testes. */
export function irParaUrlExterna(url: string): void {
  window.location.assign(url)
}
