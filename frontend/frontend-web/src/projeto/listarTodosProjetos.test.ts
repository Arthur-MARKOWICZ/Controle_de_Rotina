import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as projetoApi from './api/projetoApi'
import { listarTodosProjetos } from './listarTodosProjetos'

vi.mock('./api/projetoApi')

const proj = (id: string) => ({ id }) as projetoApi.ProjetoResponse

function simular(porStatus: Record<string, string[][]>) {
  vi.mocked(projetoApi.listarProjetos).mockImplementation((async ({ status, page = 0 }: projetoApi.ListarProjetosParams = {}) => {
    const paginas = porStatus[status ?? ''] ?? [[]]
    return {
      content: (paginas[page] ?? []).map(proj),
      page: { number: page, size: 100, totalElements: 0, totalPages: paginas.length },
    }
  }) as typeof projetoApi.listarProjetos)
}

describe('listarTodosProjetos', () => {
  beforeEach(() => {
    vi.mocked(projetoApi.listarProjetos).mockReset()
  })

  it('junta ativos e arquivados', async () => {
    simular({ ATIVO: [['a']], ARQUIVADO: [['b']] })
    expect((await listarTodosProjetos()).map((p) => p.id).sort()).toEqual(['a', 'b'])
  })

  it('percorre todas as páginas de cada status com size 100', async () => {
    simular({ ATIVO: [['a'], ['b'], ['c']], ARQUIVADO: [['d'], ['e']] })
    expect((await listarTodosProjetos()).map((p) => p.id).sort()).toEqual(['a', 'b', 'c', 'd', 'e'])
    expect(projetoApi.listarProjetos).toHaveBeenCalledWith({ status: 'ATIVO', page: 2, size: 100 })
    expect(projetoApi.listarProjetos).toHaveBeenCalledWith({ status: 'ARQUIVADO', page: 1, size: 100 })
  })

  it('lista vazia (totalPages 0) devolve vazio com uma chamada por status', async () => {
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({
      content: [],
      page: { number: 0, size: 100, totalElements: 0, totalPages: 0 },
    } as never)
    expect(await listarTodosProjetos()).toEqual([])
    expect(projetoApi.listarProjetos).toHaveBeenCalledTimes(2)
  })

  it('falha em qualquer página rejeita com o erro original', async () => {
    vi.mocked(projetoApi.listarProjetos).mockImplementation((async ({ page = 0 }: projetoApi.ListarProjetosParams = {}) => {
      if (page === 1) {
        throw new ApiError(500, 'falhou')
      }
      return { content: [], page: { number: 0, size: 100, totalElements: 0, totalPages: 2 } }
    }) as typeof projetoApi.listarProjetos)
    await expect(listarTodosProjetos()).rejects.toMatchObject({ status: 500, message: 'falhou' })
  })

  it('arquivados falhando derruba a listagem mesmo com ativos ok', async () => {
    vi.mocked(projetoApi.listarProjetos).mockImplementation((async ({ status }: projetoApi.ListarProjetosParams = {}) => {
      if (status === 'ARQUIVADO') {
        throw new ApiError(503, 'fora')
      }
      return { content: [proj('a')], page: { number: 0, size: 100, totalElements: 1, totalPages: 1 } }
    }) as typeof projetoApi.listarProjetos)
    await expect(listarTodosProjetos()).rejects.toMatchObject({ status: 503, message: 'fora' })
  })

  it('401 na listagem propaga ApiError com o status', async () => {
    vi.mocked(projetoApi.listarProjetos).mockRejectedValue(new ApiError(401, 'sessão expirada'))
    const erro = await listarTodosProjetos().catch((e: unknown) => e)
    expect(erro).toBeInstanceOf(ApiError)
    expect(erro).toMatchObject({ status: 401, message: 'sessão expirada' })
  })

  it('resposta sem page (malformada) rejeita em vez de ficar em loop', async () => {
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({ content: [] } as never)
    await expect(listarTodosProjetos()).rejects.toThrow()
  })
})
