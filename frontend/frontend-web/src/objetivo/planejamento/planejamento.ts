import {
  validarHabitoForm,
  type HabitoFormErros,
  type HabitoFormValues,
} from '../../habito/validation/habitoForm'
import type { CriarObjetivosLoteRequest, ItemLote, ObjetivoResponse } from '../api/objetivoApi'
import { ALVO_VALOR_MAX, lerQuantidade, TITULO_MAX, UNIDADE_MAX } from '../validation/objetivoForm'

export const LIMITE_METAS = 20

export const MESES = [
  'janeiro',
  'fevereiro',
  'março',
  'abril',
  'maio',
  'junho',
  'julho',
  'agosto',
  'setembro',
  'outubro',
  'novembro',
  'dezembro',
]

export type Passo = 1 | 2 | 3

/** Meses de 1 a 12; `fim` nulo = só o início foi marcado. */
export type PeriodoPlano =
  | { tipo: 'ANO' }
  | { tipo: 'MESES'; inicio: number; fim: number | null }
  | { tipo: 'SEM' }

/** `unidade` nula = hábito de tempo. */
export type HabitoPlano =
  | { tipo: 'NENHUM' }
  | { tipo: 'EXISTENTE'; habitoId: string; unidade: string | null }
  | { tipo: 'NOVO'; form: HabitoFormValues }

export type MetaPlano = {
  /** Gerado no cliente e enviado no lote: repetir o envio não duplica. */
  id: string
  titulo: string
  alvoValor: string
  alvoUnidade: string
  periodo: PeriodoPlano
  habito: HabitoPlano
  /** `null` = segue a sugestão (unidades iguais). */
  somar: boolean | null
}

export type EstadoPlanejamento = { ano: number; metas: MetaPlano[] }

export type AcaoPlanejamento =
  | { tipo: 'ano'; ano: number }
  | { tipo: 'adicionar'; id: string; depoisDe?: string }
  | { tipo: 'remover'; id: string }
  | { tipo: 'alterar'; id: string; campos: Partial<Pick<MetaPlano, 'titulo' | 'alvoValor' | 'alvoUnidade'>> }
  | { tipo: 'marcarMes'; id: string; mes: number }
  | { tipo: 'semPeriodo'; id: string; sem: boolean }
  | { tipo: 'habito'; id: string; habito: HabitoPlano }
  | { tipo: 'somar'; id: string; somar: boolean }

const anoDe = (hojeIso: string) => Number(hojeIso.slice(0, 4))
const mesDe = (hojeIso: string) => Number(hojeIso.slice(5, 7))

/** Novembro e dezembro já planejam o ano seguinte. */
export function anoPadrao(hojeIso: string): number {
  return mesDe(hojeIso) >= 11 ? anoDe(hojeIso) + 1 : anoDe(hojeIso)
}

export function anosDisponiveis(hojeIso: string): number[] {
  return [0, 1, 2].map((n) => anoDe(hojeIso) + n)
}

function novaMeta(id: string): MetaPlano {
  return {
    id,
    titulo: '',
    alvoValor: '',
    alvoUnidade: '',
    periodo: { tipo: 'ANO' },
    habito: { tipo: 'NENHUM' },
    somar: null,
  }
}

export function estadoInicial(hojeIso: string, id: string): EstadoPlanejamento {
  return { ano: anoPadrao(hojeIso), metas: [novaMeta(id)] }
}

function marcar(periodo: PeriodoPlano, mes: number): PeriodoPlano {
  if (periodo.tipo !== 'MESES' || periodo.fim != null) {
    return { tipo: 'MESES', inicio: mes, fim: null }
  }
  return { tipo: 'MESES', inicio: Math.min(periodo.inicio, mes), fim: Math.max(periodo.inicio, mes) }
}

export function planejamentoReducer(
  estado: EstadoPlanejamento,
  acao: AcaoPlanejamento,
): EstadoPlanejamento {
  const alterar = (id: string, mudar: (meta: MetaPlano) => Partial<MetaPlano>) => ({
    ...estado,
    metas: estado.metas.map((meta) => (meta.id === id ? { ...meta, ...mudar(meta) } : meta)),
  })

  switch (acao.tipo) {
    case 'ano':
      return { ...estado, ano: acao.ano }
    case 'adicionar': {
      if (estado.metas.length >= LIMITE_METAS) {
        return estado
      }
      const posicao = estado.metas.findIndex((meta) => meta.id === acao.depoisDe)
      const metas = [...estado.metas]
      metas.splice(posicao < 0 ? metas.length : posicao + 1, 0, novaMeta(acao.id))
      return { ...estado, metas }
    }
    case 'remover': {
      // Sempre sobra uma linha para escrever.
      if (estado.metas.length === 1) {
        return { ...estado, metas: [novaMeta(acao.id)] }
      }
      return { ...estado, metas: estado.metas.filter((meta) => meta.id !== acao.id) }
    }
    case 'alterar':
      return alterar(acao.id, () => acao.campos)
    case 'marcarMes':
      return alterar(acao.id, (meta) => ({ periodo: marcar(meta.periodo, acao.mes) }))
    case 'semPeriodo':
      return alterar(acao.id, () => ({ periodo: { tipo: acao.sem ? 'SEM' : 'ANO' } }))
    case 'habito':
      return alterar(acao.id, (meta) => ({
        habito: acao.habito,
        // Outro hábito (ou outra unidade) pede nova sugestão.
        somar: mesmaFonte(meta.habito, acao.habito) ? meta.somar : null,
      }))
    case 'somar':
      return alterar(acao.id, () => ({ somar: acao.somar }))
  }
}

export function unidadeDoHabito(habito: HabitoPlano): string | null {
  if (habito.tipo === 'EXISTENTE') {
    return habito.unidade
  }
  return habito.tipo === 'NOVO' && habito.form.tipo === 'METRICA' ? habito.form.unidade.trim() : null
}

function mesmaFonte(antes: HabitoPlano, depois: HabitoPlano): boolean {
  if (antes.tipo === 'EXISTENTE' && depois.tipo === 'EXISTENTE') {
    return antes.habitoId === depois.habitoId
  }
  return antes.tipo === depois.tipo && unidadeDoHabito(antes) === unidadeDoHabito(depois)
}

function alvoDe(meta: MetaPlano): { valor: number; unidade: string } | null {
  const valor = lerQuantidade(meta.alvoValor)
  const unidade = meta.alvoUnidade.trim()
  return valor != null && unidade ? { valor, unidade } : null
}

/** "Somar do hábito" só existe quando há alvo e o hábito é de quantidade. */
export function podeSomar(meta: MetaPlano): boolean {
  return alvoDe(meta) != null && unidadeDoHabito(meta.habito) != null
}

export function somarMarcado(meta: MetaPlano): boolean {
  if (!podeSomar(meta)) {
    return false
  }
  const igual = unidadeDoHabito(meta.habito)?.trim().toLowerCase() === meta.alvoUnidade.trim().toLowerCase()
  return meta.somar ?? igual
}

/** Mês já encerrado não pode ser o final; como início ele continua valendo. */
export function mesBloqueado(periodo: PeriodoPlano, mes: number, ano: number, hojeIso: string): boolean {
  if (periodo.tipo !== 'MESES' || periodo.fim != null) {
    return false
  }
  return encerrado(Math.max(periodo.inicio, mes), ano, hojeIso)
}

function encerrado(mes: number, ano: number, hojeIso: string): boolean {
  return ano < anoDe(hojeIso) || (ano === anoDe(hojeIso) && mes < mesDe(hojeIso))
}

export function textoPeriodo(periodo: PeriodoPlano, ano: number): string {
  if (periodo.tipo === 'SEM') {
    return 'Sem período'
  }
  if (periodo.tipo === 'ANO') {
    return `Ano inteiro de ${ano}`
  }
  const inicio = MESES[periodo.inicio - 1]
  if (periodo.fim == null || periodo.fim === periodo.inicio) {
    return `${inicio[0].toUpperCase()}${inicio.slice(1)} de ${ano}`
  }
  return `De ${inicio} a ${MESES[periodo.fim - 1]} de ${ano}`
}

export function periodoDatas(
  periodo: PeriodoPlano,
  ano: number,
): { inicio: string | null; prazo: string | null } {
  if (periodo.tipo === 'SEM') {
    return { inicio: null, prazo: null }
  }
  const [de, ate] = periodo.tipo === 'ANO' ? [1, 12] : [periodo.inicio, periodo.fim ?? periodo.inicio]
  const doisDigitos = (n: number) => String(n).padStart(2, '0')
  const ultimoDia = new Date(Date.UTC(ano, ate, 0)).getUTCDate()
  return { inicio: `${ano}-${doisDigitos(de)}-01`, prazo: `${ano}-${doisDigitos(ate)}-${doisDigitos(ultimoDia)}` }
}

const preenchida = (meta: MetaPlano) =>
  meta.titulo.trim() !== '' || meta.alvoValor.trim() !== '' || meta.alvoUnidade.trim() !== ''

/** Linhas totalmente vazias são ignoradas. */
export function metasPreenchidas(estado: EstadoPlanejamento): MetaPlano[] {
  return estado.metas.filter(preenchida)
}

export type ErrosMeta = {
  titulo?: string
  alvoValor?: string
  alvoUnidade?: string
  periodo?: string
  habitoEscolha?: string
  habito?: HabitoFormErros
}

export type ErrosPlanejamento = {
  geral?: string
  metas: Record<string, ErrosMeta>
  /** Primeiro passo com erro; `null` se está tudo certo. */
  passo: Passo | null
}

export function validarPlanejamento(
  estado: EstadoPlanejamento,
  hojeIso: string,
  atePasso: Passo = 3,
): ErrosPlanejamento {
  const metas = metasPreenchidas(estado)
  if (metas.length === 0) {
    return { geral: 'Escreva ao menos uma meta.', metas: {}, passo: 1 }
  }
  const erros: Record<string, ErrosMeta> = {}
  let passo: Passo | null = null
  const anotar = (id: string, noPasso: Passo, erro: ErrosMeta) => {
    erros[id] = { ...erros[id], ...erro }
    passo = passo == null || noPasso < passo ? noPasso : passo
  }

  for (const meta of metas) {
    const titulo = meta.titulo.trim()
    if (!titulo) {
      anotar(meta.id, 1, { titulo: 'Informe o nome da meta.' })
    } else if (titulo.length > TITULO_MAX) {
      anotar(meta.id, 1, { titulo: `O nome deve ter no máximo ${TITULO_MAX} caracteres.` })
    }

    const valor = meta.alvoValor.trim()
    const unidade = meta.alvoUnidade.trim()
    if ((valor || unidade) && lerQuantidade(valor) == null) {
      anotar(meta.id, 1, {
        alvoValor: `Informe um número inteiro de 1 a ${ALVO_VALOR_MAX.toLocaleString('pt-BR')}.`,
      })
    }
    if (valor && !unidade) {
      anotar(meta.id, 1, { alvoUnidade: 'Informe a unidade do alvo.' })
    } else if (unidade.length > UNIDADE_MAX) {
      anotar(meta.id, 1, { alvoUnidade: `A unidade deve ter no máximo ${UNIDADE_MAX} caracteres.` })
    }

    const { periodo, habito } = meta
    if (atePasso >= 2 && periodo.tipo === 'MESES' && encerrado(periodo.fim ?? periodo.inicio, estado.ano, hojeIso)) {
      anotar(meta.id, 2, {
        periodo: periodo.fim == null ? 'Escolha o mês final.' : 'O mês final já passou. Escolha outro.',
      })
    }

    if (atePasso >= 3 && habito.tipo === 'EXISTENTE' && !habito.habitoId) {
      anotar(meta.id, 3, { habitoEscolha: 'Escolha um hábito.' })
    }
    if (atePasso >= 3 && habito.tipo === 'NOVO') {
      const doHabito = validarHabitoForm(habito.form)
      if (Object.keys(doHabito).length > 0) {
        anotar(meta.id, 3, { habito: doHabito })
      }
    }
  }
  return { metas: erros, passo }
}

function habitoNovo(form: HabitoFormValues): NonNullable<ItemLote['habitoNovo']> {
  return {
    titulo: form.titulo.trim(),
    tipo: form.tipo,
    ...(form.tipo === 'METRICA'
      ? { unidade: form.unidade.trim(), metaDiaria: Number(form.metaDiaria) }
      : { duracaoMinutos: Number(form.duracaoMinutos) }),
    diasSemana: form.diasSemana,
  }
}

/** Corpo de `POST /objetivos/lote`, na ordem das linhas. Use depois de validar. */
export function montarLote(estado: EstadoPlanejamento): CriarObjetivosLoteRequest & { metas: ItemLote[] } {
  return {
    metas: metasPreenchidas(estado).map((meta) => {
      const alvo = alvoDe(meta)
      const item: ItemLote = {
        id: meta.id,
        titulo: meta.titulo.trim(),
        ...periodoDatas(meta.periodo, estado.ano),
      }
      if (alvo) {
        item.alvo = somarMarcado(meta)
          ? { valor: alvo.valor, somarDoHabito: true }
          : { ...alvo, somarDoHabito: false }
      }
      if (meta.habito.tipo === 'EXISTENTE') {
        item.habitoId = meta.habito.habitoId
      } else if (meta.habito.tipo === 'NOVO') {
        item.habitoNovo = habitoNovo(meta.habito.form)
      }
      return item
    }),
  }
}

function alvoDiverge(item: ItemLote, gravado: ObjetivoResponse['alvo']): boolean {
  if (!item.alvo || !gravado) {
    return Boolean(item.alvo) !== Boolean(gravado)
  }
  if (item.alvo.valor !== gravado.valor) {
    return true
  }
  // Somado do hábito vale a unidade dele, e o id de um hábito novo só o servidor conhece.
  if (item.alvo.somarDoHabito) {
    return gravado.fonte !== 'HABITO' || (item.habitoId != null && item.habitoId !== gravado.habitoId)
  }
  return gravado.fonte !== 'MANUAL' || item.alvo.unidade !== gravado.unidade
}

/** A repetição de um lote devolve o que já estava gravado: algum dado difere do que foi enviado agora? */
export function divergeDoGravado(itens: ItemLote[], gravadas: ObjetivoResponse[]): boolean {
  return gravadas.some((meta) => {
    const item = itens.find((i) => i.id === meta.id)
    return (
      item != null &&
      (item.titulo !== meta.titulo ||
        (item.inicio ?? null) !== (meta.inicio ?? null) ||
        (item.prazo ?? null) !== (meta.prazo ?? null) ||
        alvoDiverge(item, meta.alvo))
    )
  })
}
