import type { ItemExecucaoResponse } from '../execucao/api/execucaoApi'

const TOLERANCIA_SEGUNDOS = 5 * 60

/** Segundos desde a meia-noite em America/Sao_Paulo. */
function segundosDoDia(agora: Date): number {
  const hora = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'America/Sao_Paulo',
    hourCycle: 'h23',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).format(agora)
  const [h, m, s] = hora.split(':').map(Number)
  return h * 3600 + m * 60 + s
}

/** Itens do dia de hoje cujo início caiu em [início, início + 5 min) e ainda não foram avisados. */
export function blocosParaAvisar(
  itens: ItemExecucaoResponse[],
  agora: Date,
  jaAvisados: Set<string>,
): ItemExecucaoResponse[] {
  const segundos = segundosDoDia(agora)
  return itens.filter(({ bloco, execucao, tarefaResumo }) => {
    // GET /execucoes não filtra tarefa encerrada fora do plano.
    if (tarefaResumo?.status === 'FINALIZADA' || tarefaResumo?.status === 'CANCELADA') return false
    if (execucao.status !== 'NAO_INICIADO' || !bloco.horaInicio || jaAvisados.has(bloco.id)) return false
    const [h, m] = bloco.horaInicio.split(':').map(Number)
    const atraso = segundos - (h * 3600 + m * 60)
    return atraso >= 0 && atraso < TOLERANCIA_SEGUNDOS
  })
}
