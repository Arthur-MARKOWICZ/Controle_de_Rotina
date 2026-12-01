export type TipoResultadoConclusaoHabito = 'META' | 'PARCIAL'

export type ResultadoConclusaoHabito = {
  tipo: TipoResultadoConclusaoHabito
  rotulo: string
}

/**
 * Resultado exibido ao concluir direto um hábito por tempo. Mesma regra de `suficiente` do
 * servidor (`habito-historico`): só a meta inteira conta como batida; o XP vem da API.
 */
export function resultadoConclusaoHabito(
  minutos: number,
  duracao: number,
): ResultadoConclusaoHabito {
  if (!Number.isFinite(minutos) || minutos <= 0) {
    throw new RangeError(`Minutos inválidos: ${minutos}`)
  }
  if (!Number.isFinite(duracao) || duracao <= 0) {
    throw new RangeError(`Duração inválida: ${duracao}`)
  }
  if (minutos < duracao) {
    return { tipo: 'PARCIAL', rotulo: `Parcial ${minutos}/${duracao} min` }
  }
  return { tipo: 'META', rotulo: 'Meta batida' }
}

/** Igual a `resultadoConclusaoHabito`, mas sem selo (`null`) em vez de lançar com dados inválidos. */
export function seloConclusaoHabito(
  minutos: number,
  duracao: number,
): ResultadoConclusaoHabito | null {
  try {
    return resultadoConclusaoHabito(minutos, duracao)
  } catch (erro) {
    if (erro instanceof RangeError) {
      return null
    }
    throw erro
  }
}
