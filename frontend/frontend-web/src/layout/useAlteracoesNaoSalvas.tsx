import { useEffect, useRef } from 'react'
import { useBlocker } from 'react-router-dom'

import { useConfirmDialog } from '../feedback/useConfirmDialog'

/**
 * Pede confirmação antes de sair da rota (useBlocker) ou fechar a aba (beforeunload) enquanto `sujo`.
 * Requer data router.
 */
export function useAlteracoesNaoSalvas(sujo: boolean) {
  const sujoRef = useRef(sujo)
  sujoRef.current = sujo
  const { confirm, dialog } = useConfirmDialog()
  // `confirm` é estável (useCallback), mas `blocker` pode mudar de identidade com o diálogo aberto:
  // sem a guarda, o efeito pediria outro diálogo e a promise do primeiro se perderia.
  const perguntandoRef = useRef(false)

  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      sujoRef.current && currentLocation.pathname !== nextLocation.pathname,
  )

  useEffect(() => {
    if (blocker.state !== 'blocked' || perguntandoRef.current) {
      return
    }
    perguntandoRef.current = true
    void confirm({
      title: 'Sair sem salvar?',
      message: 'Você tem alterações não salvas. Se sair agora, elas serão perdidas.',
      confirmLabel: 'Sair sem salvar',
      cancelLabel: 'Continuar editando',
    }).then((sair) => {
      perguntandoRef.current = false
      if (sair) {
        blocker.proceed()
      } else {
        blocker.reset()
      }
    })
  }, [blocker, confirm])

  useEffect(() => {
    if (!sujo) {
      return
    }
    function aoFechar(event: BeforeUnloadEvent) {
      event.preventDefault()
    }
    window.addEventListener('beforeunload', aoFechar)
    return () => window.removeEventListener('beforeunload', aoFechar)
  }, [sujo])

  return { dialog }
}
