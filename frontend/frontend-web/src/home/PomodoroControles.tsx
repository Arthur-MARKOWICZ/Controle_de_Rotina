import { useEffect, useId, useRef, useState } from 'react'

import {
  LIMITES_POMODORO,
  duracaoPausaMinutos,
  preferenciaPomodoroValida,
  type PreferenciaPomodoro,
} from '../execucao/pomodoroPreference'

export type FasePomodoro = 'foco' | 'oferecer-pausa' | 'pausa'

type RascunhoPomodoro = {
  focoMin: string
  pausaCurtaMin: string
  pausaLongaMin: string
  ciclos: string
}

type PomodoroControlesProps = {
  preferencia: PreferenciaPomodoro
  fase: FasePomodoro
  ciclosFocoFeitos: number
  segundosFocoNoCiclo: number
  segundosPausaDecorridos: number
  ocupado: boolean
  onAlternar: (ligado: boolean) => void
  onSalvarPreferencia: (proxima: PreferenciaPomodoro) => boolean
  onIniciarPausa: () => void
  onPularPausa: () => void
  onRetomarFoco: () => void
}

function rascunhoDe(preferencia: PreferenciaPomodoro): RascunhoPomodoro {
  return {
    focoMin: String(preferencia.focoMin),
    pausaCurtaMin: String(preferencia.pausaCurtaMin),
    pausaLongaMin: String(preferencia.pausaLongaMin),
    ciclos: String(preferencia.ciclos),
  }
}

function inteiroDoRascunho(valor: string): number | null {
  if (!/^-?\d+$/.test(valor.trim())) {
    return null
  }
  return Number(valor)
}

function CampoNumero({
  id,
  rotulo,
  valor,
  min,
  max,
  invalido,
  descritoPor,
  onChange,
}: {
  id: string
  rotulo: string
  valor: string
  min: number
  max: number
  invalido: boolean
  descritoPor?: string
  onChange: (n: string) => void
}) {
  return (
    <label className="field" htmlFor={id}>
      {rotulo}
      <input
        id={id}
        type="number"
        min={min}
        max={max}
        value={valor}
        aria-invalid={invalido || undefined}
        aria-describedby={descritoPor}
        onChange={(e) => onChange(e.target.value)}
      />
    </label>
  )
}

export function PomodoroControles({
  preferencia,
  fase,
  ciclosFocoFeitos,
  segundosFocoNoCiclo,
  segundosPausaDecorridos,
  ocupado,
  onAlternar,
  onSalvarPreferencia,
  onIniciarPausa,
  onPularPausa,
  onRetomarFoco,
}: PomodoroControlesProps) {
  const formId = useId()
  const erroId = useId()
  const [aberto, setAberto] = useState(false)
  const [rascunho, setRascunho] = useState<RascunhoPomodoro>(() => rascunhoDe(preferencia))
  const [erro, setErro] = useState<string | null>(null)
  const configurarRef = useRef<HTMLButtonElement>(null)
  const alternarRef = useRef<HTMLInputElement>(null)
  const iniciarPausaRef = useRef<HTMLButtonElement>(null)
  const retomarRef = useRef<HTMLButtonElement>(null)
  const focoPendente = useRef<'configurar' | 'iniciar' | 'retomar' | null>(null)

  const ciclosAoFecharFoco = ciclosFocoFeitos + 1
  const proximaPausaLonga = ciclosAoFecharFoco % preferencia.ciclos === 0
  const minutosPausa = duracaoPausaMinutos(ciclosAoFecharFoco, preferencia)
  const restanteFoco = Math.max(0, preferencia.focoMin * 60 - segundosFocoNoCiclo)
  const restantePausa = Math.max(0, minutosPausa * 60 - segundosPausaDecorridos)
  const descritoPor = erro ? erroId : undefined

  useEffect(() => {
    const alvo = focoPendente.current
    if (!alvo) {
      return
    }
    if (alvo === 'retomar' && fase === 'pausa') {
      retomarRef.current?.focus()
      focoPendente.current = null
      return
    }
    if (alvo === 'configurar' && fase === 'foco' && !aberto) {
      // Com o Pomodoro desligado não há "Configurar".
      ;(configurarRef.current ?? alternarRef.current)?.focus()
      focoPendente.current = null
      return
    }
    if (alvo === 'iniciar' && fase === 'oferecer-pausa') {
      iniciarPausaRef.current?.focus()
      focoPendente.current = null
    }
  }, [aberto, fase])

  useEffect(() => {
    if (!aberto) {
      return
    }
    function fecharComEscape(evento: KeyboardEvent) {
      if (evento.key !== 'Escape') {
        return
      }
      evento.preventDefault()
      setAberto(false)
      setErro(null)
      configurarRef.current?.focus()
    }
    window.addEventListener('keydown', fecharComEscape)
    return () => window.removeEventListener('keydown', fecharComEscape)
  }, [aberto])

  function salvar() {
    const focoMin = inteiroDoRascunho(rascunho.focoMin)
    const pausaCurtaMin = inteiroDoRascunho(rascunho.pausaCurtaMin)
    const pausaLongaMin = inteiroDoRascunho(rascunho.pausaLongaMin)
    const ciclos = inteiroDoRascunho(rascunho.ciclos)
    if (focoMin == null || pausaCurtaMin == null || pausaLongaMin == null || ciclos == null) {
      setErro('Use foco 5–90, pausa curta 1–30, pausa longa 5–60 e ciclos 2–8.')
      return
    }
    const proxima: PreferenciaPomodoro = {
      ligado: preferencia.ligado,
      focoMin,
      pausaCurtaMin,
      pausaLongaMin,
      ciclos,
    }
    if (!preferenciaPomodoroValida(proxima)) {
      setErro('Use foco 5–90, pausa curta 1–30, pausa longa 5–60 e ciclos 2–8.')
      return
    }
    if (!onSalvarPreferencia(proxima)) {
      setErro('Não foi possível salvar a configuração do Pomodoro.')
      return
    }
    setErro(null)
    focoPendente.current = 'configurar'
    setAberto(false)
  }

  return (
    <div className="pomodoro">
      <div className="pomodoro__linha">
        <label className="pomodoro__toggle">
          <input
            ref={alternarRef}
            type="checkbox"
            checked={preferencia.ligado}
            onChange={(e) => onAlternar(e.target.checked)}
            disabled={ocupado}
          />
          Pomodoro
        </label>
        {preferencia.ligado ? (
          <button
            ref={configurarRef}
            type="button"
            className="btn btn--ghost btn--touch"
            aria-expanded={aberto}
            aria-controls={formId}
            onClick={() => {
              setAberto((v) => {
                if (!v) {
                  setRascunho(rascunhoDe(preferencia))
                  setErro(null)
                }
                return !v
              })
            }}
            disabled={ocupado}
          >
            Configurar Pomodoro
          </button>
        ) : null}
      </div>
      {preferencia.ligado ? (
        <form
          id={formId}
          className="pomodoro__config"
          hidden={!aberto}
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            salvar()
          }}
        >
          <CampoNumero
            id="pomodoro-foco"
            rotulo="Foco (min)"
            valor={rascunho.focoMin}
            min={LIMITES_POMODORO.focoMin.min}
            max={LIMITES_POMODORO.focoMin.max}
            invalido={Boolean(erro)}
            descritoPor={descritoPor}
            onChange={(focoMin) => setRascunho((p) => ({ ...p, focoMin }))}
          />
          <CampoNumero
            id="pomodoro-curta"
            rotulo="Pausa curta (min)"
            valor={rascunho.pausaCurtaMin}
            min={LIMITES_POMODORO.pausaCurtaMin.min}
            max={LIMITES_POMODORO.pausaCurtaMin.max}
            invalido={Boolean(erro)}
            descritoPor={descritoPor}
            onChange={(pausaCurtaMin) => setRascunho((p) => ({ ...p, pausaCurtaMin }))}
          />
          <CampoNumero
            id="pomodoro-longa"
            rotulo="Pausa longa (min)"
            valor={rascunho.pausaLongaMin}
            min={LIMITES_POMODORO.pausaLongaMin.min}
            max={LIMITES_POMODORO.pausaLongaMin.max}
            invalido={Boolean(erro)}
            descritoPor={descritoPor}
            onChange={(pausaLongaMin) => setRascunho((p) => ({ ...p, pausaLongaMin }))}
          />
          <CampoNumero
            id="pomodoro-ciclos"
            rotulo="Ciclos até pausa longa"
            valor={rascunho.ciclos}
            min={LIMITES_POMODORO.ciclos.min}
            max={LIMITES_POMODORO.ciclos.max}
            invalido={Boolean(erro)}
            descritoPor={descritoPor}
            onChange={(ciclos) => setRascunho((p) => ({ ...p, ciclos }))}
          />
          {erro ? (
            <p id={erroId} className="field-error pomodoro__erro" role="alert">
              {erro}
            </p>
          ) : null}
          <button type="submit" className="btn btn--primary btn--touch">
            Salvar Pomodoro
          </button>
        </form>
      ) : null}
      {preferencia.ligado && fase === 'foco' ? (
        <p className="pomodoro__status">
          Pomodoro: foco · {Math.ceil(restanteFoco / 60)} min restantes neste ciclo
          {proximaPausaLonga ? ' · próxima pausa longa' : ''}
        </p>
      ) : null}
      {preferencia.ligado && fase === 'oferecer-pausa' ? (
        <div className="pomodoro__oferta" role="status">
          <p className="pomodoro__status pomodoro__status--alerta">
            Pomodoro: ciclo de foco concluído. Pausa de {minutosPausa} min.
          </p>
          <div className="bloco-ativo__acoes">
            <button
              ref={iniciarPausaRef}
              type="button"
              className="btn btn--primary btn--touch"
              onClick={() => {
                focoPendente.current = 'retomar'
                onIniciarPausa()
              }}
              disabled={ocupado}
            >
              Iniciar pausa Pomodoro
            </button>
            <button
              type="button"
              className="btn btn--ghost btn--touch"
              onClick={() => {
                focoPendente.current = 'configurar'
                onPularPausa()
              }}
              disabled={ocupado}
            >
              Pular pausa Pomodoro
            </button>
          </div>
        </div>
      ) : null}
      {fase === 'pausa' ? (
        <div className="pomodoro__oferta" role="status">
          <p className="pomodoro__status">
            {preferencia.ligado
              ? `Pomodoro: pausa · ${Math.ceil(restantePausa / 60)} min restantes`
              : 'Pausado'}
          </p>
          <div className="bloco-ativo__acoes">
            <button
              ref={retomarRef}
              type="button"
              className="btn btn--primary btn--touch"
              onClick={() => {
                focoPendente.current = 'configurar'
                onRetomarFoco()
              }}
              disabled={ocupado}
            >
              {preferencia.ligado ? 'Retomar foco Pomodoro' : 'Retomar'}
            </button>
            {preferencia.ligado ? (
              <button
                type="button"
                className="btn btn--ghost btn--touch"
                onClick={() => {
                  focoPendente.current = 'configurar'
                  onRetomarFoco()
                }}
                disabled={ocupado}
              >
                Encerrar pausa Pomodoro
              </button>
            ) : null}
          </div>
        </div>
      ) : null}
    </div>
  )
}
