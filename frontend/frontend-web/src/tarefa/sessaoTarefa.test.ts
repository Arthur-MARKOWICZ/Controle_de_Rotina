import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as execucaoApi from '../execucao/api/execucaoApi'
import type { ItemExecucaoResponse, StatusExecucao } from '../execucao/api/execucaoApi'
import { tarefa } from '../test/revisaoFixtures'
import { blocoAbertoNoAprovado, podeSessaoTarefa } from './sessaoTarefa'

vi.mock('../execucao/api/execucaoApi', () => ({ listarExecucoes: vi.fn() }))
vi.mock('../planner/data', () => ({ dataHojeIso: () => '2026-10-20' }))

function item(tarefaId: string, status: StatusExecucao, blocoId = 'b-1'): ItemExecucaoResponse {
  return {
    bloco: { id: blocoId, duracaoMinutos: 30, ordem: 1 },
    tarefaResumo: { id: tarefaId, titulo: 'x', prioridade: 'MEDIA', status: 'PENDENTE', duracaoMinutos: 30 },
    execucao: { id: null, blocoPlanoId: null, status, iniciadoEm: null, concluidoEm: null, abortadoEm: null },
  }
}

const com = (...itens: ItemExecucaoResponse[]) =>
  vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({ planoAprovado: null, itens })

describe('podeSessaoTarefa', () => {
  it.each(['PENDENTE', 'EM_PROGRESSO', 'ATRASADA'] as const)('aceita %s com minutos restantes', (status) => {
    expect(podeSessaoTarefa(tarefa({ id: 't', status }))).toBe(true)
  })

  it.each([
    ['finalizada', { status: 'FINALIZADA' as const }],
    ['excluída', { deletada: true }],
    ['sem restante', { restanteMinutos: 0 }],
    ['com subtarefas', { temFilhos: true }],
    ['bloqueada', { bloqueada: true }],
  ])('recusa tarefa %s', (_nome, parcial) => {
    expect(podeSessaoTarefa(tarefa({ id: 't', ...parcial }))).toBe(false)
  })
})

describe('blocoAbertoNoAprovado', () => {
  beforeEach(() => {
    vi.mocked(execucaoApi.listarExecucoes).mockReset()
  })

  it('devolve o bloco aberto da tarefa consultando hoje', async () => {
    com(item('outra', 'NAO_INICIADO', 'b-0'), item('t-1', 'CONCLUIDO', 'b-1'), item('t-1', 'NAO_INICIADO', 'b-2'))

    await expect(blocoAbertoNoAprovado('t-1')).resolves.toBe('b-2')
    expect(execucaoApi.listarExecucoes).toHaveBeenCalledWith('2026-10-20')
  })

  it.each([
    ['dia sem itens', []],
    ['só bloco concluído', [item('t-1', 'CONCLUIDO')]],
    ['bloco de outra tarefa', [item('t-2', 'NAO_INICIADO')]],
  ])('devolve null: %s', async (_nome, itens) => {
    com(...itens)

    await expect(blocoAbertoNoAprovado('t-1')).resolves.toBeNull()
  })

  it('propaga o erro da API', async () => {
    vi.mocked(execucaoApi.listarExecucoes).mockRejectedValue(new ApiError(500, 'falhou'))

    await expect(blocoAbertoNoAprovado('t-1')).rejects.toBeInstanceOf(ApiError)
  })
})
