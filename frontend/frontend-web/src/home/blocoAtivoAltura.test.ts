import { afterEach, describe, expect, it, vi } from 'vitest'

import {
  BLOCO_ATIVO_ALTURA_VAR,
  alturaBlocoAtivoPx,
  aplicarAlturaBlocoAtivo,
  limparAlturaBlocoAtivo,
  observarAlturaBlocoAtivo,
} from './blocoAtivoAltura'

function barraComAltura(altura: number): HTMLElement {
  const el = document.createElement('section')
  vi.spyOn(el, 'getBoundingClientRect').mockReturnValue({
    height: altura,
    width: 320,
    top: 0,
    left: 0,
    bottom: altura,
    right: 320,
    x: 0,
    y: 0,
    toJSON: () => ({}),
  })
  Object.defineProperty(el, 'offsetHeight', { configurable: true, value: altura })
  return el
}

describe('blocoAtivoAltura', () => {
  afterEach(() => {
    limparAlturaBlocoAtivo()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('publica a altura medida na variável CSS', () => {
    aplicarAlturaBlocoAtivo(barraComAltura(278.2))
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('279px')
  })

  it('atualiza a variável quando a barra muda de tamanho', () => {
    const barra = barraComAltura(176)
    const callbacks: Array<() => void> = []
    vi.stubGlobal(
      'ResizeObserver',
      class {
        constructor(cb: () => void) {
          callbacks.push(cb)
        }
        observe() {}
        disconnect() {}
      },
    )

    const parar = observarAlturaBlocoAtivo(barra)
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('176px')

    vi.spyOn(barra, 'getBoundingClientRect').mockReturnValue({
      height: 354,
      width: 320,
      top: 0,
      left: 0,
      bottom: 354,
      right: 320,
      x: 0,
      y: 0,
      toJSON: () => ({}),
    })
    callbacks[0]?.()
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('354px')
    parar()
  })

  it('remove a variável no cleanup', () => {
    const parar = observarAlturaBlocoAtivo(barraComAltura(200))
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('200px')
    parar()
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('')
  })

  it('funciona sem ResizeObserver e ainda limpa no cleanup', () => {
    vi.stubGlobal('ResizeObserver', undefined)
    const parar = observarAlturaBlocoAtivo(barraComAltura(188))
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('188px')
    window.dispatchEvent(new Event('resize'))
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('188px')
    parar()
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('')
  })

  it('usa offsetHeight quando o retângulo vem zerado', () => {
    const barra = barraComAltura(0)
    Object.defineProperty(barra, 'offsetHeight', { configurable: true, value: 142 })
    expect(alturaBlocoAtivoPx(barra)).toBe(142)
  })

  it('trata altura inválida como zero', () => {
    expect(alturaBlocoAtivoPx(barraComAltura(Number.NaN))).toBe(0)
    expect(alturaBlocoAtivoPx(barraComAltura(-12))).toBe(0)
  })

  it('limparAlturaBlocoAtivo não deixa resíduo', () => {
    document.documentElement.style.setProperty(BLOCO_ATIVO_ALTURA_VAR, '99px')
    limparAlturaBlocoAtivo()
    expect(document.documentElement.style.getPropertyValue(BLOCO_ATIVO_ALTURA_VAR)).toBe('')
  })
})
