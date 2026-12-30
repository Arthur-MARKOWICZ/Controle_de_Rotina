import { formatarDataCurtaPtBr } from '../historico/formatacao'
import type { MarcoResponse } from './api/marcoApi'
import { chaveMarco, textoMarco } from './textoMarco'

/** Marcos na ordem recebida; `limite` mostra só os primeiros. */
export function MarcosLista({ marcos, limite }: { marcos: MarcoResponse[]; limite?: number }) {
  return (
    <ol className="marcos-lista">
      {marcos.slice(0, limite).map((marco) => (
        <li key={chaveMarco(marco)}>
          <time dateTime={marco.alcancadoEm}>{formatarDataCurtaPtBr(marco.alcancadoEm)}</time>{' '}
          <strong>{textoMarco(marco)}</strong>
        </li>
      ))}
    </ol>
  )
}
