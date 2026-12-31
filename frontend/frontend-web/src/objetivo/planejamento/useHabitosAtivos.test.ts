import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import * as habitoApi from '../../habito/api/habitoApi'
import { useHabitosAtivos } from './useHabitosAtivos'

vi.mock('../../habito/api/habitoApi', () => ({ listarHabitos: vi.fn() }))

function pagina(content: unknown[], totalPages = 1) {
  return { content, page: { size: 100, number: 0, totalElements: content.length, totalPages } } as never
}

const LER = { id: 'h-ler', titulo: 'Ler', tipo: 'METRICA', unidade: 'páginas' }
const MEDITAR = { id: 'h-med', titulo: 'Meditar', tipo: 'TEMPO', unidade: null }

const listar = () => vi.mocked(habitoApi.listarHabitos)

describe('useHabitosAtivos', () => {
  beforeEach(() => {
    listar().mockReset().mockResolvedValue(pagina([LER, MEDITAR]))
  })

  it('carrega os ativos, com unidade só nos de métrica', async () => {
    const { result } = renderHook(() => useHabitosAtivos(true))

    await waitFor(() => expect(result.current.opcoes).not.toBeNull())
    expect(result.current.opcoes).toEqual([
      { id: 'h-ler', titulo: 'Ler', unidade: 'páginas' },
      { id: 'h-med', titulo: 'Meditar', unidade: null },
    ])
    expect(listar()).toHaveBeenCalledWith({ status: 'ATIVO', page: 0, size: 100 })
  })

  it('não consulta nada enquanto não está ativo', () => {
    const { result } = renderHook(() => useHabitosAtivos(false))

    expect(listar()).not.toHaveBeenCalled()
    expect(result.current).toMatchObject({ opcoes: null, erro: null })
  })

  it('junta todas as páginas na ordem', async () => {
    listar().mockReset().mockResolvedValueOnce(pagina([LER], 2)).mockResolvedValueOnce(pagina([MEDITAR], 2))
    const { result } = renderHook(() => useHabitosAtivos(true))

    await waitFor(() => expect(result.current.opcoes).toHaveLength(2))
    expect(listar().mock.calls.map((c) => c[0]?.page)).toEqual([0, 1])
  })

  it('lista vazia vira opções vazias, sem consultar de novo ao reativar', async () => {
    listar().mockResolvedValue(pagina([], 0))
    const { result, rerender } = renderHook(({ ativo }) => useHabitosAtivos(ativo), {
      initialProps: { ativo: true },
    })
    await waitFor(() => expect(result.current.opcoes).toEqual([]))

    rerender({ ativo: false })
    rerender({ ativo: true })

    expect(listar()).toHaveBeenCalledTimes(1)
  })

  it('erro da API expõe a mensagem e mantém as opções nulas', async () => {
    listar().mockRejectedValue(new ApiError(500, 'Erro no servidor'))
    const { result } = renderHook(() => useHabitosAtivos(true))

    await waitFor(() => expect(result.current.erro).toBe('Erro no servidor'))
    expect(result.current.opcoes).toBeNull()
  })

  it('falha de rede usa a mensagem padrão', async () => {
    listar().mockRejectedValue(new TypeError('Failed to fetch'))
    const { result } = renderHook(() => useHabitosAtivos(true))

    await waitFor(() => expect(result.current.erro).toBe('Não foi possível carregar os hábitos.'))
  })

  it('falha na segunda página não entrega lista pela metade', async () => {
    listar()
      .mockReset()
      .mockResolvedValueOnce(pagina([LER], 2))
      .mockRejectedValueOnce(new ApiError(401, 'Sessão expirada'))
    const { result } = renderHook(() => useHabitosAtivos(true))

    await waitFor(() => expect(result.current.erro).toBe('Sessão expirada'))
    expect(result.current.opcoes).toBeNull()
  })

  it('recarregar limpa o erro e traz as opções', async () => {
    listar().mockRejectedValueOnce(new ApiError(500, 'Erro'))
    const { result } = renderHook(() => useHabitosAtivos(true))
    await waitFor(() => expect(result.current.erro).toBe('Erro'))

    act(() => result.current.recarregar())

    await waitFor(() => expect(result.current.opcoes).toHaveLength(2))
    expect(result.current.erro).toBeNull()
  })
})
