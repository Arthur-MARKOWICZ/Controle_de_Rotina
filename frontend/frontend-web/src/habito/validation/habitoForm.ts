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

export const ATALHOS_DIAS: { id: string; label: string; intervalo: string; dias: DiaSemana[] }[] = [
  { id: 'todos', label: 'Todos os dias', intervalo: 'Seg–Dom', dias: DIAS_SEMANA_ORDEM.map((d) => d.id) },
  { id: 'uteis', label: 'Dias úteis', intervalo: 'Seg–Sex', dias: DIAS_SEMANA_ORDEM.slice(0, 5).map((d) => d.id) },
  { id: 'fim', label: 'Fins de semana', intervalo: 'Sáb, Dom', dias: ['SABADO', 'DOMINGO'] },
]

/** Mesmo conjunto de dias, ignorando a ordem. */
export function mesmoConjuntoDias(a: DiaSemana[], b: DiaSemana[]): boolean {
  return a.length === b.length && a.every((d) => b.includes(d))
}

export type HabitoFormValues = {
  tipo: TipoHabito
  unidade: string
  metaDiaria: number | ''
  titulo: string
  descricao: string
  duracaoMinutos: number | ''
  diasSemana: DiaSemana[]
  horarioPreferencial: string
  /** Minutos antes do horário preferencial (subconjunto de {@link ANTECEDENCIAS_LEMBRETE}). */
  lembretesMinutosAntes: number[]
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
  lembretesMinutosAntes: [],
}

export const ANTECEDENCIAS_LEMBRETE: { minutos: number; rotulo: string }[] = [
  { minutos: 0, rotulo: 'Na hora' },
  { minutos: 5, rotulo: '5 min antes' },
  { minutos: 10, rotulo: '10 min antes' },
]

/** Hora do aviso (HH:MM); `diaAnterior` quando cruza a meia-noite. */
export function horaDoLembrete(
  horario: string,
  minutosAntes: number,
): { hora: string; diaAnterior: boolean } {
  const [h, m] = horario.split(':').map(Number)
  const bruto = h * 60 + m - minutosAntes
  const total = ((bruto % 1440) + 1440) % 1440
  const hora = `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`
  return { hora, diaAnterior: bruto < 0 }
}

/** Lista enviada à API: sem horário não há lembretes. */
export function lembretesParaEnvio(values: HabitoFormValues): number[] {
  return values.horarioPreferencial.trim() ? [...values.lembretesMinutosAntes].sort((a, b) => a - b) : []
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
    erros.diasSemana = 'Selecione pelo menos um dia da semana. Use os atalhos ou os dias.'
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

const CAMPOS_EM_ORDEM: { campo: keyof HabitoFormErros; idControle: string; rotulo: string }[] = [
  { campo: 'titulo', idControle: 'habito-titulo', rotulo: 'Título' },
  { campo: 'descricao', idControle: 'habito-descricao', rotulo: 'Descrição' },
  { campo: 'unidade', idControle: 'habito-unidade', rotulo: 'Unidade' },
  { campo: 'metaDiaria', idControle: 'habito-meta', rotulo: 'Meta diária' },
  { campo: 'duracaoMinutos', idControle: 'habito-duracao', rotulo: 'Duração' },
  { campo: 'diasSemana', idControle: 'habito-dias-atalho', rotulo: 'Dias da semana' },
  { campo: 'horarioPreferencial', idControle: 'habito-horario', rotulo: 'Horário preferencial' },
]

export type ErroDeCampo = {
  campo: keyof HabitoFormErros
  /** `id` do controle que recebe o foco (para dias, o primeiro atalho). */
  idControle: string
  rotulo: string
  mensagem: string
}

/** Erros presentes, na ordem em que os campos aparecem no formulário. */
export function errosEmOrdem(erros: HabitoFormErros): ErroDeCampo[] {
  return CAMPOS_EM_ORDEM.flatMap(({ campo, idControle, rotulo }) => {
    const mensagem = erros[campo]
    return mensagem ? [{ campo, idControle, rotulo, mensagem }] : []
  })
}

export type HabitoFormEstado = { values: HabitoFormValues; tagIds: string[]; objetivoIds: string[] }

function mesmoConjunto<T extends string | number>(a: T[], b: T[]): boolean {
  const sa = new Set(a)
  const sb = new Set(b)
  return sa.size === sb.size && [...sa].every((x) => sb.has(x))
}

/** Dirty-check estável: dias, tags, objetivos e lembretes comparados como conjunto. */
export function formularioAlterado(inicial: HabitoFormEstado, atual: HabitoFormEstado): boolean {
  const { diasSemana: d1, lembretesMinutosAntes: l1, ...r1 } = inicial.values
  const { diasSemana: d2, lembretesMinutosAntes: l2, ...r2 } = atual.values
  return (
    (Object.keys(r1) as (keyof typeof r1)[]).some((k) => r1[k] !== r2[k]) ||
    !mesmoConjunto(d1, d2) ||
    !mesmoConjunto(l1, l2) ||
    !mesmoConjunto(inicial.tagIds, atual.tagIds) ||
    !mesmoConjunto(inicial.objetivoIds, atual.objetivoIds)
  )
}
