import type { MotivoBlocoResponse } from '../planner/api/planoApi'
import { dataHojeIso, formatarCapacidadeMinutos } from '../planner/data'
import type { Prioridade } from '../tarefa/validation/tarefaForm'
import { labelPrioridade } from './labels'

/** Data civil YYYY-MM-DD de um instante em America/Sao_Paulo (não depende do mock de “hoje”). */
function dataCivilIso(instant: Date): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Sao_Paulo',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(instant)
}

/** Diferença em dias civis (YYYY-MM-DD) entre duas datas ISO locais. */
export function diffDiasCivis(deIso: string, ateIso: string): number {
  const [y1, m1, d1] = deIso.split('-').map(Number)
  const [y2, m2, d2] = ateIso.split('-').map(Number)
  const a = Date.UTC(y1, m1 - 1, d1)
  const b = Date.UTC(y2, m2 - 1, d2)
  return Math.round((b - a) / 86_400_000)
}

/**
 * Texto relativo do prazo a partir de hoje (America/Sao_Paulo).
 * Aceita `null`: a API serializa ausência como JSON `null` (`string | null`),
 * não como `undefined` — tipar só `string` ou `string | undefined` quebra o `tsc`.
 */
export function formatarPrazoRelativo(
  prazoIso: string | null,
  ref: Date = new Date(),
): string {
  if (prazoIso == null) {
    return 'Sem prazo'
  }
  const hoje = dataHojeIso(ref)
  const prazoDia = dataCivilIso(new Date(prazoIso))
  const dias = diffDiasCivis(hoje, prazoDia)

  if (dias === 0) {
    return 'Prazo hoje'
  }
  if (dias === 1) {
    return 'Prazo amanhã'
  }
  if (dias > 1) {
    return `Prazo em ${dias} dias`
  }
  if (dias === -1) {
    return 'Atrasada há 1 dia'
  }
  return `Atrasada há ${Math.abs(dias)} dias`
}

/** Texto do motivo gravado no bloco; o prazo é relativo à data do plano, não a hoje. */
export function formatarMotivoBloco(
  motivo: MotivoBlocoResponse | null | undefined,
  dataPlano: string,
  projetoNome?: string | null,
): string {
  if (!motivo) {
    return 'Motivo não registrado'
  }
  switch (motivo.origem) {
    case 'HABITO': {
      const dia = new Intl.DateTimeFormat('pt-BR', { weekday: 'long', timeZone: 'UTC' })
      return `Hábito de ${dia.format(new Date(dataPlano))}`
    }
    case 'MANUAL':
      return 'Adicionado por você'
    case 'AVULSO':
      return 'Iniciado fora do plano'
  }
  const { origem, prazo, atrasada, prioridade, saldoMinutos } = motivo
  return [
    origem === 'RESERVA_PROJETO' ? ['Reserva do projeto', projetoNome].filter(Boolean).join(' ') : null,
    prazo ? prazoNoDiaDoPlano(diffDiasCivis(dataPlano, prazo)) : 'Sem prazo',
    atrasada ? 'estava atrasada' : null,
    prioridade ? `prioridade ${labelPrioridade(prioridade).toLowerCase()}` : null,
    saldoMinutos != null ? `restavam ${formatarCapacidadeMinutos(saldoMinutos)} a planejar` : null,
  ]
    .filter(Boolean)
    .join(' · ')
}

function prazoNoDiaDoPlano(dias: number): string {
  if (dias === 0) {
    return 'Prazo neste dia'
  }
  const n = Math.abs(dias)
  return `Prazo ${n} ${n === 1 ? 'dia' : 'dias'} ${dias > 0 ? 'depois' : 'antes'} deste dia`
}

const PRIORIDADE_PESO: Record<Prioridade, number> = {
  BAIXA: 1,
  MEDIA: 2,
  ALTA: 3,
}

/** Menor prioridade; em empate, maior `ordem` (menos prioritária na lista). Ignora blocos sem tarefa. */
export function escolherBlocoMenorPrioridade<
  T extends { id: string; ordem: number; tarefa?: { prioridade: Prioridade } | null },
>(blocos: T[]): T | null {
  const comTarefa = blocos.filter(
    (bloco): bloco is T & { tarefa: { prioridade: Prioridade } } => bloco.tarefa != null,
  )
  if (comTarefa.length === 0) {
    return null
  }
  return comTarefa.reduce((menor, atual) => {
    const pesoMenor = PRIORIDADE_PESO[menor.tarefa.prioridade]
    const pesoAtual = PRIORIDADE_PESO[atual.tarefa.prioridade]
    if (pesoAtual < pesoMenor) {
      return atual
    }
    if (pesoAtual === pesoMenor && atual.ordem > menor.ordem) {
      return atual
    }
    return menor
  })
}
