import { afterEach, describe, expect, it, vi } from 'vitest'

import { tocarSinalPomodoro } from './pomodoroSom'

describe('pomodoroSom', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('toca um oscilador quando AudioContext existe', () => {
    const stop = vi.fn()
    const start = vi.fn()
    const close = vi.fn().mockResolvedValue(undefined)
    const osc = {
      type: '',
      frequency: { value: 0 },
      connect: vi.fn(),
      start,
      stop,
      onended: null as null | (() => void),
    }
    vi.stubGlobal(
      'AudioContext',
      class {
        createOscillator() {
          return osc
        }
        createGain() {
          return { gain: { value: 0 }, connect: vi.fn() }
        }
        destination = {}
        currentTime = 0
        close = close
      },
    )

    tocarSinalPomodoro()

    expect(start).toHaveBeenCalled()
    expect(stop).toHaveBeenCalled()
  })

  it('não lança quando AudioContext falha', () => {
    vi.stubGlobal(
      'AudioContext',
      class {
        constructor() {
          throw new Error('bloqueado')
        }
      },
    )
    expect(() => tocarSinalPomodoro()).not.toThrow()
  })

  it('não lança sem AudioContext', () => {
    vi.stubGlobal('AudioContext', undefined)
    expect(() => tocarSinalPomodoro()).not.toThrow()
  })
})
