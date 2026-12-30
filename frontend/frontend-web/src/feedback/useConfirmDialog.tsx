import { useCallback, useState, type ReactNode } from 'react'

import { ConfirmDialog } from './ConfirmDialog'

type ConfirmRequest = {
  title: string
  message: string
  confirmLabel?: string
  cancelLabel?: string
  altLabel?: string
  tomConfirmar?: 'primario' | 'perigo'
  focoInicial?: 'cancelar' | 'confirmar'
  conteudoExtra?: ReactNode
  confirmando?: boolean
  rotuloConfirmando?: string
}

type PendingConfirm = ConfirmRequest & {
  resolve: (confirmed: boolean | 'alt') => void
}

export function useConfirmDialog() {
  const [pending, setPending] = useState<PendingConfirm | null>(null)

  const confirm = useCallback((request: ConfirmRequest) => {
    return new Promise<boolean | 'alt'>((resolve) => {
      setPending({ ...request, resolve })
    })
  }, [])

  const dialog = pending ? (
    <ConfirmDialog
      open
      title={pending.title}
      message={pending.message}
      confirmLabel={pending.confirmLabel}
      cancelLabel={pending.cancelLabel}
      altLabel={pending.altLabel}
      tomConfirmar={pending.tomConfirmar}
      focoInicial={pending.focoInicial}
      conteudoExtra={pending.conteudoExtra}
      confirmando={pending.confirmando}
      rotuloConfirmando={pending.rotuloConfirmando}
      onAlt={() => {
        pending.resolve('alt')
        setPending(null)
      }}
      onConfirm={() => {
        pending.resolve(true)
        setPending(null)
      }}
      onCancel={() => {
        pending.resolve(false)
        setPending(null)
      }}
    />
  ) : null

  return { confirm, dialog }
}
