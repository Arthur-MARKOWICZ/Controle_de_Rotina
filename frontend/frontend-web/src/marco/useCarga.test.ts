import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

import { useCarga } from './useCarga'

const ERRO_PADRAO = 'Não foi possível carregar.'

/** Promessa resolvida ou rejeitada pelo teste, na hora que ele quiser. */
function pendente<T>() {
  let resolver!: (valor: T) => void
  let rejeitar!: (motivo: unknown) => void
  const promessa = new Promise<T>((resolve, reject) => {
    resolver = resolve
    rejeitar = reject
  })
  return { promessa, resolver, rejeitar }
}

function montar<T>(carregar: () => Promise<T>) {
  const estados: unknown[] = []
  const hook = renderHook(() => {
    const retorno = useCarga(carregar, ERRO_PADRAO)
    estados.push(retorno.carga)
    return retorno
  })
  return { ...hook, estados }
}

describe('useCarga', () => {
  it('começa carregando, sem marcar repetição, e entrega os dados', async () => {
    const { result } = montar(vi.fn().mockResolvedValue(['a']))
    expect(result.current.carga).toEqual({ tipo: 'carregando' })

    await waitFor(() => expect(result.current.carga).toEqual({ tipo: 'pronto', dados: ['a'] }))
  })

  it('lista vazia é um resultado pronto, não um erro', async () => {
    const { result } = montar(vi.fn().mockResolvedValue([]))

    await waitFor(() => expect(result.current.carga).toEqual({ tipo: 'pronto', dados: [] }))
  })

  it('carrega uma vez por montagem, mesmo renderizando de novo', async () => {
    const carregar = vi.fn().mockResolvedValue(1)
    const { result, rerender } = montar(carregar)
    await waitFor(() => expect(result.current.carga.tipo).toBe('pronto'))

    rerender()

    expect(carregar).toHaveBeenCalledTimes(1)
  })

  it('desmontar antes do sucesso não atualiza o estado', async () => {
    const { promessa, resolver } = pendente<string>()
    const { unmount, estados } = montar(() => promessa)
    unmount()

    await act(async () => resolver('tarde'))

    expect(estados).toEqual([{ tipo: 'carregando' }])
  })

  it('desmontar antes do erro não atualiza o estado', async () => {
    const { promessa, rejeitar } = pendente<string>()
    const { unmount, estados } = montar(() => promessa)
    unmount()

    await act(async () => rejeitar(new Error('tarde')))

    expect(estados).toEqual([{ tipo: 'carregando' }])
  })

  it('recarregar depois do erro marca a repetição e recupera os dados', async () => {
    const segunda = pendente<string>()
    const carregar = vi.fn().mockRejectedValueOnce(new Error('Fora do ar.')).mockReturnValueOnce(segunda.promessa)
    const { result } = montar(carregar)
    await waitFor(() => expect(result.current.carga.tipo).toBe('erro'))

    act(() => result.current.recarregar())
    expect(result.current.carga).toEqual({ tipo: 'carregando', repetindo: true })

    await act(async () => segunda.resolver('ok'))
    expect(result.current.carga).toEqual({ tipo: 'pronto', dados: 'ok' })
    expect(carregar).toHaveBeenCalledTimes(2)
  })

  it('recarregar que falha de novo mostra o erro mais recente', async () => {
    const carregar = vi
      .fn()
      .mockRejectedValueOnce(new Error('Primeira falha.'))
      .mockRejectedValueOnce(new Error('Segunda falha.'))
    const { result } = montar(carregar)
    await waitFor(() => expect(result.current.carga.tipo).toBe('erro'))

    act(() => result.current.recarregar())

    await waitFor(() => expect(result.current.carga).toEqual({ tipo: 'erro', mensagem: 'Segunda falha.' }))
  })

  it('Error com mensagem mostra a mensagem dele', async () => {
    const { result } = montar(vi.fn().mockRejectedValue(new Error('Fora do ar.')))

    await waitFor(() => expect(result.current.carga).toEqual({ tipo: 'erro', mensagem: 'Fora do ar.' }))
  })

  it('Error sem mensagem mostra o erro padrão', async () => {
    const { result } = montar(vi.fn().mockRejectedValue(new Error('')))

    await waitFor(() => expect(result.current.carga).toEqual({ tipo: 'erro', mensagem: ERRO_PADRAO }))
  })

  it('rejeição que não é Error mostra o erro padrão', async () => {
    const { result } = montar(vi.fn().mockRejectedValue('texto interno'))

    await waitFor(() => expect(result.current.carga).toEqual({ tipo: 'erro', mensagem: ERRO_PADRAO }))
  })
})
