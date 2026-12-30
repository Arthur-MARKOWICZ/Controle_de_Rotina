import type { RefObject } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'

type Props = {
  mensagem: string
  /** Título da seção: recebe o foco na nova tentativa, porque o botão sai da tela. */
  titulo: RefObject<HTMLHeadingElement | null>
  onTentarDeNovo: () => void
}

export function ErroMarcos({ mensagem, titulo, onTentarDeNovo }: Props) {
  function tentarDeNovo() {
    titulo.current?.focus()
    onTentarDeNovo()
  }

  return (
    <div className="historico-erro marcos-erro">
      <InlineAlert>{mensagem}</InlineAlert>
      <button type="button" className="btn btn--secondary btn--sm" onClick={tentarDeNovo}>
        Tentar de novo
      </button>
    </div>
  )
}
