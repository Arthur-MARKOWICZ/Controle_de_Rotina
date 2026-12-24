import { renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { useViewportEstreita } from './useViewportEstreita'

function stubMatchMedia(matches: boolean | ((consulta: string) => boolean)) {
  const matchMedia = vi.fn().mockImplementation((consulta: string) => ({
    matches: typeof matches === 'function' ? matches(consulta) : matches,
    media: consulta,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }))
  vi.stubGlobal('matchMedia', matchMedia)
  return matchMedia
}

describe('useViewportEstreita', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('sem matchMedia assume desktop', () => {
    vi.stubGlobal('matchMedia', undefined)
    const { result } = renderHook(() => useViewportEstreita(640))
    expect(result.current).toBe(false)
  })

  it('consulta abaixo do corte marca viewport estreita', () => {
    stubMatchMedia((consulta) => consulta.includes('639'))
    const { result } = renderHook(() => useViewportEstreita(640))
    expect(result.current).toBe(true)
  })

  it('consulta larga permanece desktop', () => {
    stubMatchMedia(false)
    const { result } = renderHook(() => useViewportEstreita(900))
    expect(result.current).toBe(false)
  })

  it('corte 900 usa max-width 899.98px', () => {
    const matchMedia = stubMatchMedia(false)
    renderHook(() => useViewportEstreita(900))
    expect(matchMedia).toHaveBeenCalledWith('(max-width: 899.98px)')
  })

  it('não registra listener quando matchMedia falta', () => {
    vi.stubGlobal('matchMedia', undefined)
    expect(() => renderHook(() => useViewportEstreita(640))).not.toThrow()
  })

  it('remove o listener ao desmontar', () => {
    const removeEventListener = vi.fn()
    vi.stubGlobal(
      'matchMedia',
      vi.fn().mockReturnValue({
        matches: false,
        media: '',
        addEventListener: vi.fn(),
        removeEventListener,
      }),
    )
    const { unmount } = renderHook(() => useViewportEstreita(640))
    unmount()
    expect(removeEventListener).toHaveBeenCalled()
  })

  it('corte 640 usa max-width 639.98px', () => {
    const matchMedia = stubMatchMedia(false)
    renderHook(() => useViewportEstreita(640))
    expect(matchMedia).toHaveBeenCalledWith('(max-width: 639.98px)')
  })
})
