import { describe, expect, it, beforeEach, vi } from 'vitest'

import {
  clearAccessToken,
  getAccessToken,
  houveSaidaExplicita,
  marcarSaidaExplicita,
  setAccessToken,
  subscribeAccessToken,
} from './tokenStore'

describe('tokenStore', () => {
  beforeEach(() => {
    clearAccessToken()
  })

  it('guarda e devolve o access token', () => {
    setAccessToken('jwt-abc')
    expect(getAccessToken()).toBe('jwt-abc')
  })

  it('limpa o access token no logout', () => {
    setAccessToken('jwt-abc')
    clearAccessToken()
    expect(getAccessToken()).toBeNull()
  })

  it('notifica assinantes quando o token muda ou é limpo', () => {
    const listener = vi.fn()
    const unsubscribe = subscribeAccessToken(listener)

    setAccessToken('jwt-abc')
    clearAccessToken()
    unsubscribe()
    setAccessToken('jwt-xyz')

    expect(listener).toHaveBeenCalledTimes(2)
    expect(listener).toHaveBeenNthCalledWith(1, 'jwt-abc')
    expect(listener).toHaveBeenNthCalledWith(2, null)
  })

  it('começa vazio', () => {
    expect(getAccessToken()).toBeNull()
  })

  it('não notifica depois de unsubscribe', () => {
    const listener = vi.fn()
    const unsubscribe = subscribeAccessToken(listener)
    unsubscribe()
    setAccessToken('jwt')
    expect(listener).not.toHaveBeenCalled()
  })

  it('notifica todos os assinantes', () => {
    const a = vi.fn()
    const b = vi.fn()
    subscribeAccessToken(a)
    subscribeAccessToken(b)
    setAccessToken('jwt')
    expect(a).toHaveBeenCalledWith('jwt')
    expect(b).toHaveBeenCalledWith('jwt')
  })

  it('setAccessToken vazio ainda persiste a string', () => {
    setAccessToken('')
    expect(getAccessToken()).toBe('')
  })

  it('saída explícita: marcada no logout e desfeita ao entrar de novo', () => {
    setAccessToken('')
    expect(houveSaidaExplicita()).toBe(false)

    marcarSaidaExplicita()
    clearAccessToken()
    expect(houveSaidaExplicita()).toBe(true)

    setAccessToken('jwt-novo')
    expect(houveSaidaExplicita()).toBe(false)
  })

  it('limpar o token sem marcar saída (sessão expirada) não conta como saída explícita', () => {
    setAccessToken('jwt-abc')
    clearAccessToken()

    expect(houveSaidaExplicita()).toBe(false)
  })
})
