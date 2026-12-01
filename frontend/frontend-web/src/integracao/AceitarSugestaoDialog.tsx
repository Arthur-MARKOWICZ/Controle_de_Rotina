import { useEffect, useId, useRef, useState, type FormEvent } from 'react'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import type { Prioridade } from '../tarefa/validation/tarefaForm'
import {
  aceitarSugestaoGithub,
  type AceitarSugestaoRequest,
  type GithubSugestaoResponse,
} from './integracaoGithubApi'

type Props = {
  sugestao: GithubSugestaoResponse
  onAceita: () => void
  onCancelar: () => void
  /** 404/409: a página mostra mensagem e atualiza a lista. */
  onJaProcessada?: (error: ApiError) => void
}

const DURACAO_PADRAO = 30
const PRIORIDADE_PADRAO: Prioridade = 'MEDIA'

/** Dialog de aceite: duração e prioridade (defaults 30 / MEDIA). */
export function AceitarSugestaoDialog({ sugestao, onAceita, onCancelar, onJaProcessada }: Props) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const [duracao, setDuracao] = useState(String(DURACAO_PADRAO))
  const [prioridade, setPrioridade] = useState<Prioridade>(PRIORIDADE_PADRAO)
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const enviandoRef = useRef(false)

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) {
      dialog.showModal()
    }
  }, [])

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) {
      return
    }
    function handleCancel(event: Event) {
      event.preventDefault()
      if (!enviandoRef.current) {
        onCancelar()
      }
    }
    dialog.addEventListener('cancel', handleCancel)
    return () => dialog.removeEventListener('cancel', handleCancel)
  }, [onCancelar])

  async function confirmar(event: FormEvent) {
    event.preventDefault()
    if (enviandoRef.current) {
      return
    }
    const minutos = Number.parseInt(duracao, 10)
    if (!Number.isFinite(minutos) || minutos < 1) {
      setErro('Informe uma duração válida em minutos.')
      return
    }
    enviandoRef.current = true
    setEnviando(true)
    setErro(null)
    const body: AceitarSugestaoRequest = {
      duracaoMinutos: minutos,
      prioridade,
    }
    try {
      await aceitarSugestaoGithub(sugestao.id, body)
      onAceita()
    } catch (error) {
      if (
        error instanceof ApiError &&
        (error.status === 404 || error.status === 409) &&
        onJaProcessada
      ) {
        onJaProcessada(error)
        return
      }
      setErro(error instanceof ApiError ? error.message : 'Não foi possível aceitar a sugestão.')
      enviandoRef.current = false
      setEnviando(false)
    }
  }

  return (
    <dialog
      ref={dialogRef}
      className="confirm-dialog"
      aria-labelledby={titleId}
      onClick={(event) => {
        if (event.target === event.currentTarget && !enviando) {
          onCancelar()
        }
      }}
    >
      <form className="confirm-dialog__form" onSubmit={(e) => void confirmar(e)}>
        <h2 id={titleId} className="confirm-dialog__title">
          Aceitar “{sugestao.titulo}”
        </h2>
        <p className="confirm-dialog__message">
          Cria uma tarefa no projeto {sugestao.projetoNome}. Ajuste duração e prioridade se quiser.
        </p>
        {erro ? <InlineAlert>{erro}</InlineAlert> : null}
        <div className="field">
          <label htmlFor="aceitar-sugestao-duracao">Duração (minutos)</label>
          <input
            id="aceitar-sugestao-duracao"
            type="number"
            min={1}
            step={1}
            value={duracao}
            onChange={(e) => setDuracao(e.target.value)}
            disabled={enviando}
          />
        </div>
        <div className="field">
          <label htmlFor="aceitar-sugestao-prioridade">Prioridade</label>
          <select
            id="aceitar-sugestao-prioridade"
            value={prioridade}
            onChange={(e) => setPrioridade(e.target.value as Prioridade)}
            disabled={enviando}
          >
            <option value="ALTA">Alta</option>
            <option value="MEDIA">Média</option>
            <option value="BAIXA">Baixa</option>
          </select>
        </div>
        <div className="confirm-dialog__actions">
          <button type="button" className="btn btn--ghost" onClick={onCancelar} disabled={enviando}>
            Cancelar
          </button>
          <button type="submit" className="btn btn--primary" disabled={enviando} aria-busy={enviando}>
            {enviando ? 'Aceitando…' : 'Aceitar'}
          </button>
        </div>
      </form>
    </dialog>
  )
}
