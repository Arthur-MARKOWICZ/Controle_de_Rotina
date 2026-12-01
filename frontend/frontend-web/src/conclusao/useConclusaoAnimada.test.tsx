import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  classesConclusao,
  definirDuracaoConclusaoPadrao,
  useConclusaoAnimada,
} from './useConclusaoAnimada'

function simularMovimentoReduzido(reduz: boolean) {
  vi.stubGlobal(
    'matchMedia',
    vi.fn().mockImplementation((query: string) => ({
      matches: reduz && query.includes('reduce'),
      media: query,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })),
  )
}

describe('useConclusaoAnimada', () => {
  beforeEach(() => {
    definirDuracaoConclusaoPadrao(null)
    simularMovimentoReduzido(false)
  })
  afterEach(() => {
    definirDuracaoConclusaoPadrao(0)
    vi.unstubAllGlobals()
  })

  it('vai de ocioso a animando e a saindo e chama onSaiu uma vez', async () => {
    const onSaiu = vi.fn().mockResolvedValue(undefined)
    const { result } = renderHook(() => useConclusaoAnimada({ onSaiu, duracao: 30 }))
    expect(result.current.estado).toBe('ocioso')

    await act(async () => {
      await result.current.concluir(async () => 'ok')
    })
    expect(result.current.estado).toBe('animando')
    expect(onSaiu).not.toHaveBeenCalled()

    await waitFor(() => expect(onSaiu).toHaveBeenCalledTimes(1))
    await waitFor(() => expect(result.current.estado).toBe('ocioso'))
    expect(onSaiu).toHaveBeenCalledTimes(1)
  })

  it('devolve o resultado da promessa a quem chamou', async () => {
    const { result } = renderHook(() => useConclusaoAnimada({ duracao: 0 }))
    let retorno: string | undefined
    await act(async () => {
      retorno = await result.current.concluir(async () => 'execucao-1')
    })
    expect(retorno).toBe('execucao-1')
  })

  it('ignora o segundo concluir durante a animação: a API é chamada uma vez', async () => {
    const acao = vi.fn().mockResolvedValue('ok')
    const { result } = renderHook(() => useConclusaoAnimada({ duracao: 40 }))
    await act(async () => {
      await result.current.concluir(acao)
    })
    let segundo: unknown = 'nao-chamou'
    await act(async () => {
      segundo = await result.current.concluir(acao)
    })
    expect(acao).toHaveBeenCalledTimes(1)
    expect(segundo).toBeUndefined()
    expect(result.current.estado).toBe('animando')
    await waitFor(() => expect(result.current.estado).toBe('ocioso'))
  })

  it('ignora o segundo concluir enquanto a primeira chamada ainda não respondeu', async () => {
    let resolver: (valor: string) => void = () => undefined
    const acao = vi.fn().mockImplementation(
      () => new Promise<string>((resolve) => (resolver = resolve)),
    )
    const { result } = renderHook(() => useConclusaoAnimada({ duracao: 0 }))
    let primeira: Promise<string | undefined> = Promise.resolve(undefined)
    act(() => {
      primeira = result.current.concluir(acao)
    })
    await act(async () => {
      await result.current.concluir(acao)
    })
    expect(acao).toHaveBeenCalledTimes(1)
    expect(result.current.estado).toBe('ocioso')
    await act(async () => {
      resolver('ok')
      await primeira
    })
  })

  it('não chama onSaiu se desmontar no meio da animação', async () => {
    const onSaiu = vi.fn()
    const { result, unmount } = renderHook(() => useConclusaoAnimada({ onSaiu, duracao: 30 }))
    await act(async () => {
      await result.current.concluir(async () => 'ok')
    })
    unmount()
    await new Promise((resolve) => setTimeout(resolve, 80))
    expect(onSaiu).not.toHaveBeenCalled()
  })

  it('duracao 0 vai direto a saindo, sem passar por animando', async () => {
    const estados: string[] = []
    const onSaiu = vi.fn().mockImplementation(() => new Promise(() => undefined))
    const { result } = renderHook(() => {
      const retorno = useConclusaoAnimada({ onSaiu, duracao: 0 })
      estados.push(retorno.estado)
      return retorno
    })
    await act(async () => {
      await result.current.concluir(async () => 'ok')
    })
    expect(result.current.estado).toBe('saindo')
    expect(estados).not.toContain('animando')
    expect(onSaiu).toHaveBeenCalledTimes(1)
  })

  it('promessa rejeitada deixa ocioso, relança a falha e não chama onSaiu', async () => {
    const onSaiu = vi.fn()
    const { result } = renderHook(() => useConclusaoAnimada({ onSaiu, duracao: 30 }))
    await act(async () => {
      await expect(
        result.current.concluir(async () => {
          throw new Error('Conflito: já concluída')
        }),
      ).rejects.toThrow('Conflito: já concluída')
    })
    expect(result.current.estado).toBe('ocioso')
    expect(onSaiu).not.toHaveBeenCalled()
  })

  it('erro 500 não anima e permite nova tentativa depois', async () => {
    const onSaiu = vi.fn()
    const { result } = renderHook(() => useConclusaoAnimada({ onSaiu, duracao: 0 }))
    await act(async () => {
      await expect(
        result.current.concluir(async () => {
          throw new Error('Erro interno do servidor')
        }),
      ).rejects.toThrow('Erro interno do servidor')
    })
    expect(onSaiu).not.toHaveBeenCalled()
    await act(async () => {
      await result.current.concluir(async () => 'ok')
    })
    expect(onSaiu).toHaveBeenCalledTimes(1)
  })

  it('HTML do proxy (erro de parse) deixa ocioso e não chama onSaiu', async () => {
    const onSaiu = vi.fn()
    const { result } = renderHook(() => useConclusaoAnimada({ onSaiu, duracao: 30 }))
    await act(async () => {
      await expect(
        result.current.concluir(async () => JSON.parse('<!doctype html><html></html>')),
      ).rejects.toThrow(SyntaxError)
    })
    expect(result.current.estado).toBe('ocioso')
    expect(onSaiu).not.toHaveBeenCalled()
  })

  it('movimento reduzido marca o hook como reduzido e ainda segura o estado final', async () => {
    simularMovimentoReduzido(true)
    const { result } = renderHook(() => useConclusaoAnimada({}))
    await act(async () => {
      await result.current.concluir(async () => 'ok')
    })
    expect(result.current.reduzido).toBe(true)
    expect(result.current.estado).toBe('animando')
  })
})

describe('classesConclusao', () => {
  it('é vazia quando ocioso', () => {
    expect(classesConclusao('ocioso')).toBe('')
  })

  it('usa a classe de meta com movimento por padrão', () => {
    const classes = classesConclusao('animando')
    expect(classes).toContain('conclusao--meta')
    expect(classes).toContain('conclusao--movimento')
    expect(classes).not.toContain('conclusao--parcial')
  })

  it('troca para parcial e para reduzido sem classe de movimento', () => {
    const classes = classesConclusao('animando', { parcial: true, reduzido: true })
    expect(classes).toContain('conclusao--parcial')
    expect(classes).toContain('conclusao--reduzido')
    expect(classes).not.toContain('conclusao--movimento')
    expect(classes).not.toContain('conclusao--meta')
  })
})
