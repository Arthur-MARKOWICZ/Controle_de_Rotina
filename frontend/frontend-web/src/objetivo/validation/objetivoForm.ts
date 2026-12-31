export const TITULO_MAX = 80
export const DESCRICAO_MAX = 500
export const UNIDADE_MAX = 30
export const ALVO_VALOR_MAX = 10_000_000

export type ObjetivoFormValues = {
  titulo: string
  descricao: string
  /** `yyyy-MM-dd` ou vazio (sem início). */
  inicio: string
  /** `yyyy-MM-dd` ou vazio (sem prazo). */
  prazo: string
  /** Texto do campo; vazio junto com a unidade (ou o hábito) = sem alvo. */
  alvoValor: string
  alvoFonte: 'MANUAL' | 'HABITO'
  /** Só vale na fonte `MANUAL`. */
  alvoUnidade: string
  /** Só vale na fonte `HABITO`; vazio = não escolhido. */
  alvoHabitoId: string
}

export type ObjetivoFormErros = {
  titulo?: string
  descricao?: string
  inicio?: string
  prazo?: string
  alvoValor?: string
  alvoUnidade?: string
  alvoHabito?: string
}

export const OBJETIVO_FORM_VAZIO: ObjetivoFormValues = {
  titulo: '',
  descricao: '',
  inicio: '',
  prazo: '',
  alvoValor: '',
  alvoFonte: 'MANUAL',
  alvoUnidade: '',
  alvoHabitoId: '',
}

/** Inteiro de 1 a `ALVO_VALOR_MAX`, ou `null` se o texto não for isso. */
export function lerQuantidade(texto: string): number | null {
  const limpo = texto.trim()
  const numero = Number(limpo)
  return /^\d+$/.test(limpo) && numero >= 1 && numero <= ALVO_VALOR_MAX ? numero : null
}

export function temAlvo(values: ObjetivoFormValues): boolean {
  const fonte = values.alvoFonte === 'HABITO' ? values.alvoHabitoId : values.alvoUnidade.trim()
  return values.alvoValor.trim() !== '' || fonte !== ''
}

export type AlvoDoFormulario = { valor: number } & ({ unidade: string } | { habitoId: string })

/** Alvo da requisição; `null` quando o formulário está sem alvo. Use depois de validar. */
export function montarAlvo(values: ObjetivoFormValues): AlvoDoFormulario | null {
  const valor = lerQuantidade(values.alvoValor)
  if (!temAlvo(values) || valor == null) {
    return null
  }
  return values.alvoFonte === 'HABITO'
    ? { valor, habitoId: values.alvoHabitoId }
    : { valor, unidade: values.alvoUnidade.trim() }
}

type Contexto = {
  /** Hoje em BRT (`yyyy-MM-dd`). */
  hojeIso: string
  /** Prazo salvo no objetivo em edição; reenviá-lo mesmo vencido é aceito pela API. */
  prazoOriginal?: string | null
}

export function validarObjetivoForm(
  values: ObjetivoFormValues,
  { hojeIso, prazoOriginal = null }: Contexto,
): ObjetivoFormErros {
  const erros: ObjetivoFormErros = {}

  const titulo = values.titulo.trim()
  if (!titulo) {
    erros.titulo = 'Informe o título da meta.'
  } else if (titulo.length > TITULO_MAX) {
    erros.titulo = `O título deve ter no máximo ${TITULO_MAX} caracteres.`
  }

  if (values.descricao.trim().length > DESCRICAO_MAX) {
    erros.descricao = `A descrição deve ter no máximo ${DESCRICAO_MAX} caracteres.`
  }

  const prazo = values.prazo
  if (prazo && !/^\d{4}-\d{2}-\d{2}$/.test(prazo)) {
    erros.prazo = 'Informe uma data válida.'
  } else if (prazo && prazo !== prazoOriginal && prazo < hojeIso) {
    erros.prazo = 'O prazo não pode estar no passado.'
  }

  if (values.inicio && prazo && values.inicio > prazo) {
    erros.inicio = 'O início não pode ser depois do prazo.'
  }

  if (temAlvo(values)) {
    if (lerQuantidade(values.alvoValor) == null) {
      erros.alvoValor = `Informe um número inteiro de 1 a ${ALVO_VALOR_MAX.toLocaleString('pt-BR')}.`
    }
    const unidade = values.alvoUnidade.trim()
    if (values.alvoFonte === 'HABITO') {
      if (!values.alvoHabitoId) {
        erros.alvoHabito = 'Escolha o hábito.'
      }
    } else if (!unidade) {
      erros.alvoUnidade = 'Informe a unidade do alvo.'
    } else if (unidade.length > UNIDADE_MAX) {
      erros.alvoUnidade = `A unidade deve ter no máximo ${UNIDADE_MAX} caracteres.`
    }
  }

  return erros
}

export function primeiroErroObjetivo(erros: ObjetivoFormErros): string | null {
  return (
    erros.titulo ??
    erros.descricao ??
    erros.inicio ??
    erros.prazo ??
    erros.alvoValor ??
    erros.alvoUnidade ??
    erros.alvoHabito ??
    null
  )
}
