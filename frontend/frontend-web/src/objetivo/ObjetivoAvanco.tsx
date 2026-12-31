import type { ObjetivoResponse } from './api/objetivoApi'

export type AlvoObjetivo = NonNullable<ObjetivoResponse['alvo']>

type Props = {
  titulo: string
  alvo: AlvoObjetivo
  /** `compacto` no card da lista, `destaque` no detalhe. */
  tamanho: 'compacto' | 'destaque'
  /** Só meta ativa mostra o ritmo. */
  comRitmo?: boolean
}

const numero = new Intl.NumberFormat('pt-BR')

/** Ex.: "5 de 12 livros". O avanço aparece sem corte, mesmo acima do alvo. */
export function textoAvanco(alvo: AlvoObjetivo): string {
  return `${numero.format(alvo.avanco)} de ${numero.format(alvo.valor)} ${alvo.unidade}`
}

/** Barra do alvo, com o mesmo visual da barra em minutos. */
export function ObjetivoAvanco({ titulo, alvo, tamanho, comRitmo = false }: Props) {
  const pct = Math.min(100, Math.max(0, Math.round(alvo.percentual) || 0))
  const texto = textoAvanco(alvo)
  return (
    <div className={`objetivo-progresso objetivo-progresso--${tamanho}`}>
      <div
        className="objetivo-progresso__track"
        role="progressbar"
        aria-label={`Progresso de ${titulo}`}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={pct}
        aria-valuetext={texto}
      >
        <div className="objetivo-progresso__fill" style={{ width: `${pct}%` }} />
      </div>
      <p className="objetivo-progresso__legenda" aria-hidden="true">
        <strong>{texto}</strong>
      </p>
      {comRitmo && alvo.ritmo ? (
        <p className="objetivo-progresso__legenda">
          <strong>{alvo.ritmo.situacao === 'ATRASADA' ? 'Atrasada' : 'No ritmo'}</strong> · esperado até
          hoje: {numero.format(alvo.ritmo.esperado)} {alvo.unidade}
        </p>
      ) : null}
    </div>
  )
}
