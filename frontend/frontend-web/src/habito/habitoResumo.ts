import type { DiaSemana } from '../capacidade/api/capacidadeSemanalApi'
import type { HabitoResponse } from './api/habitoApi'
import { ANTECEDENCIAS_LEMBRETE, DIAS_SEMANA_ORDEM } from './validation/habitoForm'

/** "seg a sex", "todos os dias" ou a lista ("seg, qua, sex"), em minúsculas. */
export function resumoDias(dias: DiaSemana[]): string {
  const indices = DIAS_SEMANA_ORDEM.map((d, i) => (dias.includes(d.id) ? i : -1)).filter((i) => i >= 0)
  if (indices.length === 0) {
    return 'sem dias'
  }
  if (indices.length === 7) {
    return 'todos os dias'
  }
  const nome = (i: number) => DIAS_SEMANA_ORDEM[i].curto.toLowerCase()
  const seguidos = indices.length > 2 && indices[indices.length - 1] - indices[0] === indices.length - 1
  return seguidos ? `${nome(indices[0])} a ${nome(indices[indices.length - 1])}` : indices.map(nome).join(', ')
}

export function resumoComoMedir(habito: HabitoResponse): string {
  return habito.tipo === 'METRICA'
    ? `Por quantidade · ${habito.metaDiaria} ${habito.unidade}`
    : `Por tempo · ${habito.duracaoMinutos} min`
}

export function resumoAgenda(habito: HabitoResponse): string {
  const horario = habito.horarioPreferencial ? habito.horarioPreferencial.slice(0, 5) : 'sem horário'
  return `${resumoDias(habito.diasSemana)} · ${horario}`
}

export function resumoLembretes(habito: HabitoResponse): string {
  const lembretes = habito.lembretesMinutosAntes ?? []
  if (lembretes.length === 0) {
    return habito.horarioPreferencial ? 'Sem lembretes' : 'Sem lembretes · defina um horário na Agenda'
  }
  return ANTECEDENCIAS_LEMBRETE.filter((a) => lembretes.includes(a.minutos))
    .map((a) => a.rotulo.toLowerCase())
    .join(', ')
}
