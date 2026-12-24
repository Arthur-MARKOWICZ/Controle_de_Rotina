import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import * as apiClient from '../../auth/session/apiClient'
import { listarJanelas, salvarJanelas, type JanelaHorario } from './janelaHorarioApi'

vi.mock('../../auth/session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../auth/session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

const janela: JanelaHorario = { diaSemana: 'SEGUNDA', inicio: '19:00', fim: '22:00' }

function responder(corpo: unknown, status = 200) {
  vi.mocked(apiClient.apiFetch).mockResolvedValue(
    new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } }),
  )
}

describe('janelaHorarioApi', () => {
  beforeEach(() => {
    vi.mocked(apiClient.apiFetch).mockReset()
  })

  it('lista via GET /capacidades/janelas', async () => {
    responder([janela])

    expect(await listarJanelas()).toEqual([janela])
    expect(apiClient.apiFetch).toHaveBeenCalledWith('/capacidades/janelas')
  })

  it('substitui a semana via PUT com a lista no corpo, inclusive vazia', async () => {
    responder([])

    await salvarJanelas([])

    expect(apiClient.apiFetch).toHaveBeenCalledWith('/capacidades/janelas', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: '[]',
    })
  })

  it.each([
    [400, 'As janelas não podem se sobrepor.'],
    [401, 'Sessão expirada.'],
    [404, 'Não encontrado.'],
    [409, 'Conflito.'],
    [500, 'Erro interno.'],
  ])('propaga %i como ApiError com o detalhe', async (status, detail) => {
    responder({ title: 'Erro', detail }, status)

    await expect(salvarJanelas([janela])).rejects.toMatchObject({ status, message: detail })
  })

  it('rejeita HTML do proxy e JSON inválido', async () => {
    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('<!doctype html>', { status: 200, headers: { 'Content-Type': 'text/html' } }),
    )
    await expect(listarJanelas()).rejects.toBeInstanceOf(ApiError)

    vi.mocked(apiClient.apiFetch).mockResolvedValue(
      new Response('não-é-json', { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )
    await expect(listarJanelas()).rejects.toThrow()
  })
})
