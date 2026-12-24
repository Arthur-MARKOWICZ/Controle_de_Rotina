import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { registrarServiceWorker } from './registrarServiceWorker'

function comServiceWorker(register: () => Promise<unknown>) {
  Object.defineProperty(navigator, 'serviceWorker', { configurable: true, value: { register } })
}

afterEach(() => {
  Reflect.deleteProperty(navigator, 'serviceWorker')
})

describe('registrarServiceWorker', () => {
  it('deveRegistrarOSwDaRaiz', async () => {
    const register = vi.fn().mockResolvedValue({})
    comServiceWorker(register)
    await registrarServiceWorker()
    expect(register).toHaveBeenCalledWith('/sw.js')
  })

  it('naoDeveFalharSemSuporte', async () => {
    await expect(registrarServiceWorker()).resolves.toBeUndefined()
  })

  it('deveSilenciarRegistroRejeitado', async () => {
    comServiceWorker(vi.fn().mockRejectedValue(new DOMException('inseguro', 'SecurityError')))
    await expect(registrarServiceWorker()).resolves.toBeUndefined()
  })

  it('deveSilenciarErroSincronoDoRegistro', async () => {
    comServiceWorker(() => {
      throw new TypeError('bloqueado')
    })
    await expect(registrarServiceWorker()).resolves.toBeUndefined()
  })

  it('naoDeveFalharQuandoServiceWorkerEUndefined', async () => {
    Object.defineProperty(navigator, 'serviceWorker', { configurable: true, value: undefined })
    await expect(registrarServiceWorker()).resolves.toBeUndefined()
  })

  it('deveRegistrarUmaUnicaVezSemOpcoes', async () => {
    const register = vi.fn().mockResolvedValue({})
    comServiceWorker(register)
    await registrarServiceWorker()
    expect(register).toHaveBeenCalledTimes(1)
    expect(register.mock.calls[0]).toEqual(['/sw.js'])
  })

  it('deveSerChamadoPeloMain', () => {
    const main = readFileSync(resolve(__dirname, '../main.tsx'), 'utf8')
    expect(main).toMatch(/registrarServiceWorker\(\)/)
  })
})
