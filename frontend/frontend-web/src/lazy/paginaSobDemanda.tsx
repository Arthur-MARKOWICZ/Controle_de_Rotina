import { lazy, Suspense, useContext, useEffect, type ComponentType, type ReactNode } from 'react'
import { useLocation } from 'react-router-dom'

import { LimiteDeErro } from '../feedback/LimiteDeErro'
import { AvisoMontagemContext } from './avisoMontagem'

function AvisarMontagem() {
  const avisar = useContext(AvisoMontagemContext)
  useEffect(() => avisar(), [avisar])
  return null
}

/** `fallback` nulo marca um drawer: a tela de baixo continua visível e o foco é gerido por ele. */
export function paginaSobDemanda<P extends object>(
  importar: () => Promise<{ default: ComponentType<P> }>,
  fallback: ReactNode,
): ComponentType<P> {
  const Tela: ComponentType<object> = lazy(importar as () => Promise<{ default: ComponentType<object> }>)

  return function PaginaSobDemanda(props: P) {
    const { pathname } = useLocation()
    return (
      <LimiteDeErro caminho={pathname}>
        <Suspense fallback={fallback}>
          <Tela {...props} />
          {fallback !== null && <AvisarMontagem />}
        </Suspense>
      </LimiteDeErro>
    )
  }
}
