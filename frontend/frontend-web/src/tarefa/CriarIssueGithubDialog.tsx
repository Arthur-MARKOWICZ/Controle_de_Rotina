import { useEffect, useId, useRef, useState, type FormEvent } from 'react'

import { ApiError } from '../auth/api/authApi'
import {
  buscarPreviaIssueGithub,
  criarIssueGithub,
  type PreviaIssueGithub,
  type TarefaResponse,
} from './api/tarefaApi'

const TITULO_MAX = 256

type Props = {
  tarefaId: string
  aberto: boolean
  aoFechar: () => void
  aoCriar: (tarefa: TarefaResponse) => void
  /** 409 na criação: outra sessão já ligou uma issue; o pai recarrega a tarefa. */
  aoConflito?: () => void
}

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; previa: PreviaIssueGithub }

/** Mensagem para o usuário a partir do erro da prévia ou da criação. */
export function mensagemErroIssueGithub(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 409) {
      return 'Esta tarefa já tem uma issue.'
    }
    if (error.status === 422) {
      return 'O projeto desta tarefa não tem repositório do GitHub.'
    }
    if (error.status === 502 && error.title === 'Permissão do GitHub ausente') {
      return 'O App do GitHub ainda não tem a permissão Issues. Aceite a atualização do App no GitHub e tente de novo.'
    }
    if (error.status === 503) {
      return 'A integração com o GitHub não está disponível agora.'
    }
  }
  return 'Não foi possível falar com o GitHub. Tente novamente.'
}

/**
 * Diálogo com a prévia editável da issue: mostra o repo de destino, avisa quando ele é público e só
 * cria a issue depois da confirmação.
 */
export function CriarIssueGithubDialog({ tarefaId, aberto, aoFechar, aoCriar, aoConflito }: Props) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const enviandoRef = useRef(false)
  const titleId = useId()
  const avisoId = useId()
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [titulo, setTitulo] = useState('')
  const [corpo, setCorpo] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [erroEnvio, setErroEnvio] = useState<string | null>(null)

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) {
      return
    }
    if (aberto && !dialog.open) {
      dialog.showModal()
    } else if (!aberto && dialog.open) {
      dialog.close()
    }
  }, [aberto])

  useEffect(() => {
    if (!aberto) {
      return
    }
    let ativo = true
    setEstado({ tipo: 'carregando' })
    setErroEnvio(null)
    buscarPreviaIssueGithub(tarefaId)
      .then((previa) => {
        if (!ativo) return
        setTitulo(previa.titulo)
        setCorpo(previa.corpo)
        setEstado({ tipo: 'pronto', previa })
      })
      .catch((error: unknown) => {
        if (ativo) setEstado({ tipo: 'erro', mensagem: mensagemErroIssueGithub(error) })
      })
    return () => {
      ativo = false
    }
  }, [aberto, tarefaId])

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) {
      return
    }
    function handleCancel(event: Event) {
      event.preventDefault()
      if (!enviandoRef.current) aoFechar()
    }
    dialog.addEventListener('cancel', handleCancel)
    return () => dialog.removeEventListener('cancel', handleCancel)
  }, [aoFechar])

  const tituloVazio = titulo.trim() === ''
  const tituloLongo = titulo.length > TITULO_MAX

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (enviandoRef.current || tituloVazio || tituloLongo) {
      return
    }
    enviandoRef.current = true
    setEnviando(true)
    setErroEnvio(null)
    try {
      const tarefa = await criarIssueGithub(tarefaId, { titulo, corpo })
      aoCriar(tarefa)
    } catch (error) {
      if (error instanceof ApiError && error.status === 409 && aoConflito) {
        aoConflito()
        return
      }
      setErroEnvio(mensagemErroIssueGithub(error))
    } finally {
      enviandoRef.current = false
      setEnviando(false)
    }
  }

  if (!aberto) {
    return null
  }

  return (
    <dialog ref={dialogRef} className="confirm-dialog issue-github-dialog" aria-labelledby={titleId}>
      <form className="confirm-dialog__form" onSubmit={handleSubmit} noValidate>
        <h2 id={titleId} className="confirm-dialog__title">
          Criar issue no GitHub
        </h2>

        {estado.tipo === 'carregando' ? (
          <p className="confirm-dialog__message" role="status">
            Preparando a issue…
          </p>
        ) : null}

        {estado.tipo === 'erro' ? (
          <p className="inline-alert inline-alert--error" role="alert">
            {estado.mensagem}
          </p>
        ) : null}

        {estado.tipo === 'pronto' ? (
          <>
            <p className="confirm-dialog__message">
              Repositório: <strong>{estado.previa.repo}</strong>
            </p>
            {!estado.previa.privado ? (
              <p id={avisoId} className="inline-alert inline-alert--info" role="alert">
                {estado.previa.repo} é público: qualquer pessoa poderá ver este texto.
              </p>
            ) : null}
            <label className="field">
              <span>Título</span>
              <input
                value={titulo}
                onChange={(e) => setTitulo(e.target.value)}
                disabled={enviando}
                aria-invalid={tituloVazio || tituloLongo}
                aria-describedby={!estado.previa.privado ? avisoId : undefined}
              />
            </label>
            {tituloVazio ? <p className="field-error">O título é obrigatório.</p> : null}
            {tituloLongo ? <p className="field-error">Use no máximo {TITULO_MAX} caracteres.</p> : null}
            <label className="field">
              <span>Descrição (opcional)</span>
              <textarea rows={6} value={corpo} onChange={(e) => setCorpo(e.target.value)} disabled={enviando} />
            </label>
            {erroEnvio ? (
              <p className="inline-alert inline-alert--error" role="alert">
                {erroEnvio}
              </p>
            ) : null}
          </>
        ) : null}

        <div className="confirm-dialog__actions">
          <button type="button" className="btn btn--ghost" onClick={aoFechar} disabled={enviando}>
            Cancelar
          </button>
          {estado.tipo === 'pronto' ? (
            <button
              type="submit"
              className="btn btn--primary"
              disabled={enviando || tituloVazio || tituloLongo}
            >
              {enviando ? 'Criando…' : 'Criar issue'}
            </button>
          ) : null}
        </div>
      </form>
    </dialog>
  )
}
