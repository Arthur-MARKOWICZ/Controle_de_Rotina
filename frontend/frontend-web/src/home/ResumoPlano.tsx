import { WarningCircleIcon, XIcon } from '@phosphor-icons/react'
import { useId, useState, type ReactNode } from 'react'

type ResumoPlanoProps = {
  /** Barra de capacidade (já com texto de blocos e tempo). */
  barra: ReactNode
  /** Explicação das reservas aplicadas; `null`/`undefined` esconde o chip. */
  reservas: string | null | undefined
  /** Itens que não couberam na capacidade. */
  naoCouberam: number
  /** Há aviso de conflito a mostrar (`aberto` controla se as opções aparecem). */
  conflito: { aberto: boolean; onAlternar: () => void } | null
  /** Títulos removidos na nova versão; cada chip pode ser dispensado. */
  removidos: string[]
  onDispensarRemovido: (titulo: string) => void
}

/** Linha de resumo do plano: capacidade e avisos como chips (reservas, não couberam, conflito, removidos). */
export function ResumoPlano({
  barra,
  reservas,
  naoCouberam,
  conflito,
  removidos,
  onDispensarRemovido,
}: ResumoPlanoProps) {
  const [reservasAbertas, setReservasAbertas] = useState(false)
  const reservasId = useId()
  const temReservas = typeof reservas === 'string' && reservas !== ''
  const temChips = temReservas || naoCouberam > 0 || conflito != null || removidos.length > 0

  return (
    <div className="plano-resumo">
      {barra}
      {temChips ? (
        <ul className="plano-chips" aria-label="Avisos do plano">
          {temReservas ? (
            <li>
              <button
                type="button"
                className="plano-chip"
                aria-expanded={reservasAbertas}
                aria-controls={reservasId}
                onClick={() => setReservasAbertas((atual) => !atual)}
              >
                Reservas aplicadas
              </button>
            </li>
          ) : null}
          {naoCouberam > 0 ? (
            <li>
              <span className="plano-chip plano-chip--aviso">
                {naoCouberam === 1 ? '1 item não coube' : `${naoCouberam} itens não couberam`}
              </span>
            </li>
          ) : null}
          {conflito ? (
            <li>
              <button
                type="button"
                className="plano-chip plano-chip--aviso"
                aria-expanded={conflito.aberto}
                onClick={conflito.onAlternar}
              >
                <WarningCircleIcon aria-hidden /> Conflito no plano
              </button>
            </li>
          ) : null}
          {removidos.map((titulo) => (
            <li key={titulo}>
              <span className="plano-chip">
                Removido: {titulo}
                <button
                  type="button"
                  className="plano-chip__fechar"
                  aria-label={`Dispensar aviso de ${titulo}`}
                  onClick={() => onDispensarRemovido(titulo)}
                >
                  <XIcon aria-hidden />
                </button>
              </span>
            </li>
          ))}
        </ul>
      ) : null}
      {reservasAbertas && temReservas ? (
        <p id={reservasId} className="plano-dia-reservas-hint" role="note">
          {reservas}
        </p>
      ) : null}
    </div>
  )
}
