import { MinusIcon, PlusIcon } from '@phosphor-icons/react'
import type { KeyboardEvent, ReactNode } from 'react'

import type { CapacidadeOverrideResponse } from './api/capacidadeOverrideApi'
import type { CapacidadeResolvidaResponse } from './api/capacidadeResolvidaApi'
import type { DiaSemana } from './api/capacidadeSemanalApi'
import { formatarDataBr, HORAS_MAX, HORAS_STEP } from './rascunhoSemana'

type Props = {
  valor: DiaSemana
  label: string
  curto: string
  horas: number
  dataDia: string
  override: CapacidadeOverrideResponse | undefined
  resolvida: CapacidadeResolvidaResponse | undefined
  escalaBarra: number
  acaoOverrideId: string | null
  salvando: boolean
  onAjustar: (dia: DiaSemana, delta: number) => void
  onDefinir: (dia: DiaSemana, horas: number) => void
  onVoltarAoPadrao: (override: CapacidadeOverrideResponse, label: string) => Promise<void>
  children: ReactNode
}

export function DiaCapacidadeCard({
  valor,
  label,
  curto,
  horas,
  dataDia,
  override,
  resolvida,
  escalaBarra,
  acaoOverrideId,
  salvando,
  onAjustar,
  onDefinir,
  onVoltarAoPadrao,
  children,
}: Props) {
  const comOverride = override != null
  const horasBarra =
    override?.horas ??
    (resolvida?.origem === 'OVERRIDE' && resolvida.horas != null
      ? resolvida.horas
      : horas)
  const alturaPct = Math.round((horasBarra / escalaBarra) * 100)
  const labelLower = label.toLowerCase()
  const ocupadoOverride = override != null && acaoOverrideId === override.id
  const badgeOrigem = comOverride ? 'Exceção' : 'Padrão'

  function onHorasKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowUp') {
      event.preventDefault()
      onAjustar(valor, HORAS_STEP)
    } else if (event.key === 'ArrowDown') {
      event.preventDefault()
      onAjustar(valor, -HORAS_STEP)
    }
  }

  return (
    <article
      className={[
        'capacidade-celula',
        comOverride ? 'capacidade-celula-override' : '',
      ]
        .filter(Boolean)
        .join(' ')}
      role="listitem"
    >
      <div className="capacidade-celula-topo">
        <h2>
          <span className="capacidade-dia-curto">{curto}</span>
          <span className="capacidade-dia-longo">{label}</span>
        </h2>
        <span
          className={
            comOverride ? 'badge badge-excecao' : 'badge badge-padrao'
          }
        >
          {badgeOrigem}
        </span>
      </div>

      <p className="capacidade-data-celula">{formatarDataBr(dataDia)}</p>

      <div className="capacidade-barra-wrap" aria-hidden="true">
        <div
          className="capacidade-barra"
          style={{ height: `${Math.max(alturaPct, horasBarra > 0 ? 8 : 0)}%` }}
        />
      </div>

      <p className="capacidade-horas" aria-hidden="true">
        {horas}h
      </p>

      {comOverride && override ? (
        <p className="capacidade-efetivas">Efetivas: {override.horas}h</p>
      ) : null}

      <div className="capacidade-stepper">
        <button
          type="button"
          className="btn btn--ghost btn--touch"
          aria-label={`Diminuir horas de ${labelLower}`}
          disabled={horas <= 0 || salvando}
          onClick={() => onAjustar(valor, -HORAS_STEP)}
        >
          <MinusIcon aria-hidden />
        </button>
        <div className="capacidade-horas-input">
          <input
            type="number"
            min={0}
            max={HORAS_MAX}
            step={HORAS_STEP}
            value={horas}
            disabled={salvando}
            aria-label={`Horas de ${labelLower}`}
            onChange={(e) => {
              const n = Number(e.target.value)
              onDefinir(valor, Number.isFinite(n) ? n : 0)
            }}
            onKeyDown={onHorasKeyDown}
          />
        </div>
        <button
          type="button"
          className="btn btn--ghost btn--touch"
          aria-label={`Aumentar horas de ${labelLower}`}
          disabled={horas >= HORAS_MAX || salvando}
          onClick={() => onAjustar(valor, HORAS_STEP)}
        >
          <PlusIcon aria-hidden />
        </button>
      </div>

      {override ? (
        <button
          type="button"
          className="btn btn--ghost btn--sm"
          disabled={ocupadoOverride || salvando}
          aria-busy={ocupadoOverride}
          onClick={() => void onVoltarAoPadrao(override, labelLower)}
        >
          {ocupadoOverride ? 'Removendo…' : `Voltar ao padrão (${labelLower})`}
        </button>
      ) : null}

      {children}
    </article>
  )
}
