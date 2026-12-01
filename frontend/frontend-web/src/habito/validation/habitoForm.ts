import type { TipoHabito } from '../api/habitoApi'
import { mensagemMetaInvalida } from '../metrica'
import type { DiaSemana } from '../../capacidade/api/capacidadeSemanalApi'

export const DIAS_SEMANA_ORDEM: { id: DiaSemana; label: string; curto: string }[] = [
  { id: 'SEGUNDA', label: 'Segunda', curto: 'Seg' },
  { id: 'TERCA', label: 'Terça', curto: 'Ter' },
  { id: 'QUARTA', label: 'Quarta', curto: 'Qua' },
  { id: 'QUINTA', label: 'Quinta', curto: 'Qui' },
  { id: 'SEXTA', label: 'Sexta', curto: 'Sex' },
  { id: 'SABADO', label: 'Sábado', curto: 'Sáb' },
  { id: 'DOMINGO', label: 'Domingo', curto: 'Dom' },
]

export type HabitoFormValues = {
  tipo: TipoHabito
  unidade: string
  metaDiaria: number | ''
  titulo: string
  descricao: string
  duracaoMinutos: number | ''
  diasSemana: DiaSemana[]
  horarioPreferencial: string
}

export type HabitoFormErros = {
  unidade?: string
  metaDiaria?: string
  titulo?: string
  descricao?: string
  duracaoMinutos?: string
  diasSemana?: string
  horarioPreferencial?: string
}

export const UNIDADE_MAXIMO = 30

export const HABITO_FORM_VAZIO: HabitoFormValues = {
  tipo: 'TEMPO',
  unidade: '',
  metaDiaria: '',
  titulo: '',
  descricao: '',
  duracaoMinutos: 30,
  diasSemana: [],
  horarioPreferencial: '',
}

export function rotuloDiasSemana(dias: DiaSemana[]): string {
  if (dias.length === 0) {
    return ''
  }
  const set = new Set(dias)
  return DIAS_SEMANA_ORDEM.filter((d) => set.has(d.id))
    .map((d) => d.curto)
    .join(', ')
}

export function validarHabitoForm(values: HabitoFormValues): HabitoFormErros {
  const erros: HabitoFormErros = {}

  const titulo = values.titulo.trim()
  if (!titulo) {
    erros.titulo = 'Informe o título.'
  } else if (titulo.length > 120) {
    erros.titulo = 'O título deve ter no máximo 120 caracteres.'
  }

  const descricao = values.descricao.trim()
  if (descricao.length > 2000) {
    erros.descricao = 'A descrição deve ter no máximo 2000 caracteres.'
  }

  if (values.tipo === 'METRICA') {
    const unidade = values.unidade.trim()
    if (!unidade) {
      erros.unidade = 'Informe a unidade (ex.: páginas).'
    } else if (unidade.length > UNIDADE_MAXIMO) {
      erros.unidade = `A unidade deve ter no máximo ${UNIDADE_MAXIMO} caracteres.`
    }
    const metaInvalida = mensagemMetaInvalida(values.metaDiaria)
    if (metaInvalida) {
      erros.metaDiaria = metaInvalida
    }
  } else if (values.duracaoMinutos === '' || values.duracaoMinutos == null) {
    erros.duracaoMinutos = 'Informe a duração em minutos.'
  } else if (
    !Number.isInteger(values.duracaoMinutos) ||
    values.duracaoMinutos < 15 ||
    values.duracaoMinutos % 15 !== 0
  ) {
    erros.duracaoMinutos = 'A duração deve ser no mínimo 15 minutos e múltiplo de 15.'
  }

  if (values.diasSemana.length < 1) {
    erros.diasSemana = 'Selecione pelo menos um dia da semana.'
  }

  if (values.horarioPreferencial) {
    if (!/^\d{2}:\d{2}$/.test(values.horarioPreferencial)) {
      erros.horarioPreferencial = 'Informe um horário válido.'
    }
  }

  return erros
}

export function primeiroErroHabito(erros: HabitoFormErros): string | null {
  return (
    erros.titulo ??
    erros.descricao ??
    erros.unidade ??
    erros.metaDiaria ??
    erros.duracaoMinutos ??
    erros.diasSemana ??
    erros.horarioPreferencial ??
    null
  )
}
