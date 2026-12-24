import { QuestionIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useId, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { Popover } from '../feedback/Popover'
import { EVENTO_FECHAR_AJUDA_CONTEXTUAL } from './ajudaContextualEvento'
import { secaoAjudaPorId, type AjudaSecaoId } from './conteudoAjuda'
import { useViewportEstreita } from './useViewportEstreita'

type Props = {
  secao: AjudaSecaoId
  /** Título visível da tela, usado no nome acessível do gatilho. */
  tituloTela: string
}

function PainelAjuda({
  secaoId,
  onNavegar,
}: {
  secaoId: AjudaSecaoId
  onNavegar: () => void
}) {
  const secao = secaoAjudaPorId(secaoId)
  if (!secao) {
    return <p>Não há ajuda para esta tela.</p>
  }
  return (
    <div className="ajuda-contextual__painel">
      <p>{secao.contextual.resumo}</p>
      <p className="ajuda-contextual__rotulo">Como usar melhor</p>
      <ul>
        {secao.contextual.dicas.map((dica) => (
          <li key={dica}>{dica}</li>
        ))}
      </ul>
      <Link to={`/ajuda#${secao.id}`} onClick={onNavegar}>
        Ver guia completo
      </Link>
    </div>
  )
}

function AjudaContextualSheet({ secao, tituloTela }: Props) {
  const [aberto, setAberto] = useState(false)
  const gatilhoRef = useRef<HTMLButtonElement>(null)
  const dialogRef = useRef<HTMLDialogElement>(null)
  const tituloId = useId()
  const secaoDados = secaoAjudaPorId(secao)

  const fechar = useCallback(() => {
    dialogRef.current?.close()
    setAberto(false)
    gatilhoRef.current?.focus()
  }, [])

  useEffect(() => {
    const dialog = dialogRef.current
    if (aberto && dialog && !dialog.open) {
      dialog.showModal()
    }
  }, [aberto])

  return (
    <>
      <button
        ref={gatilhoRef}
        type="button"
        className="btn btn--ghost ajuda-contextual__gatilho"
        aria-label={`Ajuda sobre ${tituloTela}`}
        aria-haspopup="dialog"
        aria-expanded={aberto}
        onClick={() => setAberto(true)}
      >
        <QuestionIcon aria-hidden />
      </button>
      {aberto ? (
        <dialog
          ref={dialogRef}
          className="sheet"
          aria-labelledby={tituloId}
          onCancel={(event) => {
            event.preventDefault()
            fechar()
          }}
          onKeyDown={(event) => {
            if (event.key === 'Escape') {
              event.preventDefault()
              fechar()
            }
          }}
          onClick={(event) => {
            if (event.target === event.currentTarget) {
              fechar()
            }
          }}
        >
          <div className="sheet__corpo">
            <h2 id={tituloId} className="ajuda-contextual__titulo">
              Como funciona: {secaoDados?.contextual.tituloTela ?? tituloTela}
            </h2>
            <PainelAjuda secaoId={secao} onNavegar={() => setAberto(false)} />
            <button type="button" className="btn btn--secondary" onClick={fechar}>
              Fechar
            </button>
          </div>
        </dialog>
      ) : null}
    </>
  )
}

/** Ajuda contextual da tela: popover no desktop e sheet abaixo de 640px. */
export function AjudaContextual({ secao, tituloTela }: Props) {
  const mobile = useViewportEstreita(640)
  const [chave, setChave] = useState(0)
  const [geracao, setGeracao] = useState(0)

  useEffect(() => {
    function fechar() {
      setGeracao((atual) => atual + 1)
    }
    window.addEventListener(EVENTO_FECHAR_AJUDA_CONTEXTUAL, fechar)
    return () => window.removeEventListener(EVENTO_FECHAR_AJUDA_CONTEXTUAL, fechar)
  }, [])

  if (!secaoAjudaPorId(secao)) {
    return null
  }

  if (mobile) {
    return <AjudaContextualSheet key={geracao} secao={secao} tituloTela={tituloTela} />
  }

  return (
    <Popover
      key={`${chave}-${geracao}`}
      label={<QuestionIcon aria-hidden />}
      ariaLabel={`Ajuda sobre ${tituloTela}`}
      triggerClassName="btn btn--ghost ajuda-contextual__gatilho"
      align="start"
      className="ajuda-contextual"
      painelRole="dialog"
      painelAriaLabel={`Como funciona: ${secaoAjudaPorId(secao)?.contextual.tituloTela ?? tituloTela}`}
      fecharAoEscolher
    >
      <h2 className="ajuda-contextual__titulo">
        Como funciona: {secaoAjudaPorId(secao)?.contextual.tituloTela ?? tituloTela}
      </h2>
      <PainelAjuda secaoId={secao} onNavegar={() => setChave((atual) => atual + 1)} />
    </Popover>
  )
}
