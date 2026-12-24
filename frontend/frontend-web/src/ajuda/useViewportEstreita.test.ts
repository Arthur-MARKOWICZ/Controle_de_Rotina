import { renderHook } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

import { useViewportEstreita } from './useViewportEstreita'

describe('useViewportEstreita', () => {
  it('sem matchMedia assume desktop', () => {
    const original = window.matchMedia
    // @ts-expect-error — simula ambiente sem matchMedia
    window.matchMedia = undefined
    const { result } = renderHook(() => useViewportEstreita(640))
    expect(result.current).toBe(false)
    window.matchMedia = original
  })

  it('consulta abaixo do corte marca viewport estreita', () => {
    window.matchMedia = vi.fn().mockImplementation((consulta: string) => ({
      matches: consulta.includes('639'),
      media: consulta,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    }))
    const { result } = renderHook(() => useViewportEstreita(640))
    expect(result.current).toBe(true)
  })

  it('consulta larga permanece desktop', () => {
    window.matchMedia = vi.fn().mockReturnValue({
      matches: false,
      media: '',
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })
    const { result } = renderHook(() => useViewportEstreita(900))
    expect(result.current).toBe(false)
  })

  it('corte 900 usa max-width 899.98px', () => {
    const matchMedia = vi.fn().mockReturnValue({
      matches: false,
      media: '',
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })
    window.matchMedia = matchMedia
    renderHook(() => useViewportEstreita(900))
    expect(matchMedia).toHaveBeenCalledWith('(max-width: 899.98px)')
  })

  it('não registra listener quando matchMedia falta', () => {
    const original = window.matchMedia
    // @ts-expect-error — simula ambiente sem matchMedia
    window.matchMedia = undefined
    expect(() => renderHook(() => useViewportEstreita(640))).not.toThrow()
    window.matchMedia = original
  })

  it('remove o listener ao desmontar', () => {
    const removeEventListener = vi.fn()
    window.matchMedia = vi.fn().mockReturnValue({
      matches: false,
      media: '',
      addEventListener: vi.fn(),
      removeEventListener,
    })
    const { unmount } = renderHook(() => useViewportEstreita(640))
    unmount()
    expect(removeEventListener).toHaveBeenCalled()
  })

  it('corte 640 usa max-width 639.98px', () => {
    const matchMedia = vi.fn().mockReturnValue({
      matches: false,
      media: '',
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })
    window.matchMedia = matchMedia
    renderHook(() => useViewportEstreita(640))
    expect(matchMedia).toHaveBeenCalledWith('(max-width: 639.98px)')
  })
})
