import { useEffect, useId, useRef, useState } from 'react'

import { ApiError } from '../auth/api/authApi'
import { useToast } from '../feedback/ToastProvider'
import {
  atualizarTarefa,
  buscarTarefa,
  listarTarefas,
  type TarefaResponse,
} from '../tarefa/api/tarefaApi'
import { buscarSessaoAtiva } from './api/execucaoApi'
import { formatarTempoRestante } from './data'
import type { SessaoAtiva } from './SessaoAtivaContext'
import { useTempoBloco } from './useTempoBloco'

type ModoFocoProps = {
  sessao: SessaoAtiva
  ocupado: boolean
  onSair: () => void
  onConcluir: () => void
  /** Devolvem a mensagem de erro, ou `null` em caso de sucesso. */
  onPausar: () => Promise<string | null>
  onRetomar: () => Promise<string | null>
  /** O servidor está em outra execução que a exibida. */
  onDesatualizada: () => void
}

function mensagemDe(error: unknown, padrao: string): string {
  return error instanceof ApiError ? error.message : padrao
}

export function ModoFoco({
  sessao,
  ocupado,
  onSair,
  onConcluir,
  onPausar,
  onRetomar,
  onDesatualizada,
}: ModoFocoProps) {
  const toast = useToast()
  const montadoRef = useRef(true)
  const caixaRef = useRef<HTMLInputElement | null>(null)
  const tituloId = useId()
  const dialogRef = useRef<HTMLDialogElement>(null)
  const alternarRef = useRef<HTMLButtonElement>(null)
  const [erro, setErro] = useState<string | null>(null)
  const [mae, setMae] = useState<string | null>(null)
  const [irmas, setIrmas] = useState<TarefaResponse[]>([])
  const [marcando, setMarcando] = useState<string | null>(null)
  const { restantes, excedidos } = useTempoBloco(sessao.iniciadoEm, sessao.duracaoMinutos, sessao)

  useEffect(() => {
    const dialog = dialogRef.current!
    const anterior = document.activeElement as HTMLElement | null
    dialog.showModal()
    // No `document` (e não no diálogo): botão desabilitado joga o foco no body.
    const barrarAtalhos = (event: KeyboardEvent) => event.stopPropagation()
    document.addEventListener('keydown', barrarAtalhos)
    return () => {
      document.removeEventListener('keydown', barrarAtalhos)
      dialog.close()
      anterior?.focus()
    }
  }, [])

  useEffect(() => {
    if (!ocupado && !dialogRef.current?.contains(document.activeElement)) {
      alternarRef.current?.focus()
    }
  }, [ocupado])

  useEffect(() => {
    montadoRef.current = true
    return () => {
      montadoRef.current = false
    }
  }, [])

  // A caixa marcada fica desabilitada: devolve o foco do teclado a algo dentro do diálogo.
  useEffect(() => {
    const caixa = caixaRef.current
    if (marcando || !caixa) {
      return
    }
    caixaRef.current = null
    const dialog = dialogRef.current!
    if (dialog.contains(document.activeElement) && document.activeElement !== caixa) {
      return
    }
    const destino = caixa.disabled
      ? (dialog.querySelector<HTMLElement>('input:not(:disabled)') ?? alternarRef.current)
      : caixa
    destino?.focus()
  }, [marcando])

  /** Depois de sair do diálogo, o erro vai para o toast. */
  function avisar(mensagem: string | null) {
    if (montadoRef.current) {
      setErro(mensagem)
    } else if (mensagem) {
      toast.error(mensagem)
    }
  }

  useEffect(() => {
    if (sessao.habitoId) {
      return
    }
    let cancelado = false
    async function carregar() {
      const ativo = await buscarSessaoAtiva()
      if (cancelado) {
        return
      }
      if (ativo?.execucao.id !== sessao.execucaoId) {
        onDesatualizada()
        return
      }
      const tarefaId = ativo?.tarefaResumo?.id
      if (!tarefaId) {
        return
      }
      const { parentId } = await buscarTarefa(tarefaId)
      if (!parentId) {
        return
      }
      const [tarefaMae, pagina] = await Promise.all([
        buscarTarefa(parentId),
        listarTarefas({ parentId, size: 100, sort: 'ordem' }),
      ])
      if (!cancelado) {
        setMae(tarefaMae.titulo)
        setIrmas(
          pagina.content.filter((t) => t.id !== tarefaId && t.status !== 'CANCELADA'),
        )
      }
    }
    carregar().catch((error: unknown) => {
      if (!cancelado) {
        setErro(mensagemDe(error, 'Não foi possível carregar as subtarefas.'))
      }
    })
    return () => {
      cancelado = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- `onDesatualizada` muda a cada render
  }, [sessao.habitoId, sessao.execucaoId])

  async function alternarPausa() {
    setErro(null)
    avisar(await (sessao.pausaAtiva ? onRetomar() : onPausar()))
  }

  async function marcar(id: string, caixa: HTMLInputElement) {
    caixaRef.current = caixa
    setErro(null)
    setMarcando(id)
    try {
      const feita = await atualizarTarefa(id, { status: 'FINALIZADA' })
      setIrmas((atuais) => atuais.map((t) => (t.id === id ? feita : t)))
      // HomePage e TarefasPage recarregam por trás do diálogo.
      window.dispatchEvent(new CustomEvent('sessao-ativa:atualizada', { detail: {} }))
    } catch (error) {
      avisar(mensagemDe(error, 'Não foi possível marcar a subtarefa.'))
    } finally {
      setMarcando(null)
    }
  }

  return (
    <dialog
      ref={dialogRef}
      className="modo-foco"
      aria-labelledby={tituloId}
      onCancel={(event) => {
        event.preventDefault()
        onSair()
      }}
      // O navegador pode fechar sem `cancel` (Esc repetido).
      onClose={() => {
        if (!dialogRef.current?.open) {
          onSair()
        }
      }}
    >
      <div className="modo-foco__conteudo">
        <button type="button" className="btn btn--ghost btn--touch modo-foco__sair" onClick={onSair}>
          Sair do modo foco
        </button>
        <h2 id={tituloId} className="modo-foco__titulo">
          {sessao.titulo}
        </h2>
        {excedidos > 0 ? (
          <p className="modo-foco__tempo modo-foco__tempo--excedido" aria-label="Tempo excedido">
            +{excedidos} min
          </p>
        ) : (
          <p className="modo-foco__tempo" aria-label="Tempo restante">
            {formatarTempoRestante(restantes)}
          </p>
        )}
        {sessao.pausaAtiva ? <p className="modo-foco__pausado">Pausado</p> : null}
        {erro ? (
          <p className="field-error" role="alert">
            {erro}
          </p>
        ) : null}
        <div className="modo-foco__acoes">
          <button
            type="button"
            className="btn btn--primary btn--touch"
            onClick={onConcluir}
            disabled={ocupado}
          >
            Concluir
          </button>
          <button
            ref={alternarRef}
            type="button"
            className="btn btn--ghost btn--touch"
            onClick={() => void alternarPausa()}
            disabled={ocupado}
          >
            {sessao.pausaAtiva ? 'Retomar' : 'Pausar'}
          </button>
        </div>
        {irmas.length > 0 ? (
          <section className="modo-foco__subtarefas" aria-label="Subtarefas">
            <h3 className="modo-foco__mae">{mae}</h3>
            <ul>
              {irmas.map((t) => (
                <li key={t.id}>
                  <label>
                    <input
                      type="checkbox"
                      checked={t.status === 'FINALIZADA'}
                      disabled={t.status === 'FINALIZADA' || t.bloqueada || marcando != null}
                      onChange={(event) => void marcar(t.id, event.currentTarget)}
                    />
                    <span>{t.titulo}</span>
                  </label>
                </li>
              ))}
            </ul>
          </section>
        ) : null}
      </div>
    </dialog>
  )
}
