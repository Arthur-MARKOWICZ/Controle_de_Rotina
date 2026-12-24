import { listarExecucoes } from '../execucao/api/execucaoApi'
import { dataHojeIso } from '../planner/data'
import type { TarefaResponse } from './api/tarefaApi'
import type { StatusTarefa } from './validation/tarefaForm'

/** Status de tarefa em aberto: os que aceitam sessão. */
export const STATUS_SESSAO: StatusTarefa[] = ['PENDENTE', 'EM_PROGRESSO', 'ATRASADA']

export function podeSessaoTarefa(tarefa: TarefaResponse): boolean {
  return (
    !tarefa.deletada &&
    (tarefa.restanteMinutos ?? tarefa.duracaoMinutos) > 0 &&
    STATUS_SESSAO.includes(tarefa.status) &&
    !tarefa.temFilhos &&
    !tarefa.bloqueada
  )
}

/** Bloco ainda não concluído da tarefa no plano aprovado de hoje. */
export async function blocoAbertoNoAprovado(tarefaId: string): Promise<string | null> {
  const dia = await listarExecucoes(dataHojeIso())
  const aberto = dia.itens.find(
    (item) => item.tarefaResumo?.id === tarefaId && item.execucao.status !== 'CONCLUIDO',
  )
  return aberto?.bloco.id ?? null
}
