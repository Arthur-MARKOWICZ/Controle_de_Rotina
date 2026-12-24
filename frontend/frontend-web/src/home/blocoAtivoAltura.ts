export const BLOCO_ATIVO_ALTURA_VAR = '--bloco-ativo-altura'

export function alturaBlocoAtivoPx(elemento: HTMLElement): number {
  const medida = elemento.getBoundingClientRect().height || elemento.offsetHeight
  if (!Number.isFinite(medida) || medida < 0) {
    return 0
  }
  return Math.ceil(medida)
}

export function aplicarAlturaBlocoAtivo(
  elemento: HTMLElement,
  raiz: HTMLElement = document.documentElement,
): void {
  raiz.style.setProperty(BLOCO_ATIVO_ALTURA_VAR, `${alturaBlocoAtivoPx(elemento)}px`)
}

export function limparAlturaBlocoAtivo(raiz: HTMLElement = document.documentElement): void {
  raiz.style.removeProperty(BLOCO_ATIVO_ALTURA_VAR)
}

/** Observa a barra e publica a altura em `--bloco-ativo-altura`. Sempre devolve o cleanup. */
export function observarAlturaBlocoAtivo(
  elemento: HTMLElement,
  raiz: HTMLElement = document.documentElement,
): () => void {
  const atualizar = () => aplicarAlturaBlocoAtivo(elemento, raiz)
  atualizar()

  const noResize = () => atualizar()
  window.addEventListener('resize', noResize)

  let observer: ResizeObserver | null = null
  if (typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => atualizar())
    observer.observe(elemento)
  }

  return () => {
    observer?.disconnect()
    window.removeEventListener('resize', noResize)
    limparAlturaBlocoAtivo(raiz)
  }
}
