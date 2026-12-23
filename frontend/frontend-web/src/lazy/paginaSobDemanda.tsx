import {
  Component,
  lazy,
  Suspense,
  useContext,
  useEffect,
  type ComponentType,
  type ReactNode,
} from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import { AvisoMontagemContext } from './avisoMontagem'

function AvisarMontagem() {
  const avisar = useContext(AvisoMontagemContext)
  useEffect(() => avisar(), [avisar])
  return null
}

class FalhaAoCarregar extends Component<{ children: ReactNode }, { falhou: boolean }> {
  state = { falhou: false }

  static getDerivedStateFromError() {
    return { falhou: true }
  }

  render() {
    if (!this.state.falhou) {
      return this.props.children
    }
    // Só recarregar resolve: o `lazy` guarda o erro, e após um deploy só o index.html novo conhece os arquivos.
    return (
      <div>
        <InlineAlert>Não foi possível carregar esta tela.</InlineAlert>
        <button type="button" className="btn btn--primary" onClick={() => window.location.reload()}>
          Recarregar
        </button>
      </div>
    )
  }
}

/** `fallback` nulo marca um drawer: a tela de baixo continua visível e o foco é gerido por ele. */
export function paginaSobDemanda<P extends object>(
  importar: () => Promise<{ default: ComponentType<P> }>,
  fallback: ReactNode,
): ComponentType<P> {
  const Tela: ComponentType<object> = lazy(importar as () => Promise<{ default: ComponentType<object> }>)

  return function PaginaSobDemanda(props: P) {
    return (
      <FalhaAoCarregar>
        <Suspense fallback={fallback}>
          <Tela {...props} />
          {fallback !== null && <AvisarMontagem />}
        </Suspense>
      </FalhaAoCarregar>
    )
  }
}
