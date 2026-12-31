import { afterEach, describe, expect, it, vi } from 'vitest'

import { gerarId } from './gerarId'

const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/

/** `crypto` de contexto inseguro (HTTP fora do localhost): sem `randomUUID`. */
function semRandomUuid(preencher: number) {
  const getRandomValues = vi.fn((bytes: Uint8Array) => bytes.fill(preencher))
  vi.stubGlobal('crypto', { getRandomValues })
  return getRandomValues
}

describe('gerarId', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('usa crypto.randomUUID quando existe', () => {
    vi.stubGlobal('crypto', { randomUUID: () => 'id-do-navegador' })

    expect(gerarId()).toBe('id-do-navegador')
  })

  it('não repete o id', () => {
    expect(new Set(Array.from({ length: 100 }, gerarId)).size).toBe(100)
  })

  it('sem randomUUID, monta um UUID v4 válido', () => {
    const real = globalThis.crypto
    vi.stubGlobal('crypto', { getRandomValues: real.getRandomValues.bind(real) })

    expect(gerarId()).toMatch(UUID_V4)
    expect(gerarId()).not.toBe(gerarId())
  })

  it('sem randomUUID, com bytes zerados ainda marca versão e variante', () => {
    semRandomUuid(0)

    expect(gerarId()).toBe('00000000-0000-4000-8000-000000000000')
  })

  it('sem randomUUID, com bytes no máximo ainda marca versão e variante', () => {
    semRandomUuid(0xff)

    expect(gerarId()).toBe('ffffffff-ffff-4fff-bfff-ffffffffffff')
  })

  it('sem randomUUID, pede 16 bytes aleatórios por id', () => {
    const getRandomValues = semRandomUuid(1)

    gerarId()

    expect(getRandomValues).toHaveBeenCalledTimes(1)
    expect(getRandomValues.mock.calls[0][0]).toHaveLength(16)
  })

  it('sem crypto aleatório nenhum, falha em vez de gerar um id previsível', () => {
    vi.stubGlobal('crypto', {})

    expect(gerarId).toThrow(TypeError)
  })

  it('propaga a falha do gerador de bytes', () => {
    vi.stubGlobal('crypto', {
      getRandomValues: () => {
        throw new RangeError('sem entropia')
      },
    })

    expect(gerarId).toThrow(RangeError)
  })
})
