import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { abrirEmNovaAba } from './navegacaoExterna'

function abaFalsa() {
  return { opener: {} as unknown, close: vi.fn(), location: { href: 'about:blank' } }
}

describe('abrirEmNovaAba', () => {
  let abrir: ReturnType<typeof vi.spyOn>

  beforeEach(() => {
    abrir = vi.spyOn(window, 'open')
  })
  afterEach(() => {
    abrir.mockRestore()
  })

  it('abre about:blank de forma síncrona, zera o opener e navega a aba para a URL', async () => {
    const aba = abaFalsa()
    abrir.mockReturnValue(aba as unknown as Window)
    let resolver: (url: string) => void = () => undefined
    const promessa = abrirEmNovaAba(() => new Promise<string>((r) => (resolver = r)))

    expect(abrir).toHaveBeenCalledWith('about:blank', '_blank')
    expect(aba.opener).toBeNull()
    expect(aba.location.href).toBe('about:blank')
    resolver('https://github.com/settings/installations/7')
    await promessa

    expect(aba.location.href).toBe('https://github.com/settings/installations/7')
    expect(aba.close).not.toHaveBeenCalled()
  })

  it('falha ao obter a URL fecha a aba em branco e propaga o erro', async () => {
    const aba = abaFalsa()
    abrir.mockReturnValue(aba as unknown as Window)

    await expect(abrirEmNovaAba(() => Promise.reject(new Error('fora')))).rejects.toThrow('fora')

    expect(aba.close).toHaveBeenCalledTimes(1)
    expect(aba.location.href).toBe('about:blank')
  })

  it('aba bloqueada pelo navegador: tenta de novo com noopener ao ter a URL', async () => {
    abrir.mockReturnValue(null)

    await abrirEmNovaAba(async () => 'https://github.com/x')

    expect(abrir).toHaveBeenLastCalledWith('https://github.com/x', '_blank', 'noopener,noreferrer')
  })

  it('aba bloqueada e falha ao obter a URL: propaga o erro sem abrir nada', async () => {
    abrir.mockReturnValue(null)

    await expect(abrirEmNovaAba(() => Promise.reject(new Error('fora')))).rejects.toThrow('fora')

    expect(abrir).toHaveBeenCalledTimes(1)
  })
})
