import { useEffect, useId, useLayoutEffect, useRef } from 'react'

type ConfirmDialogProps = {
  open: boolean
  title: string
  message: string
  confirmLabel?: string
  cancelLabel?: string
  onConfirm: () => void
  onCancel: () => void
  /** Terceira escolha opcional, entre cancelar e confirmar. */
  altLabel?: string
  onAlt?: () => void
}

export function ConfirmDialog({
  open,
  title,
  message,
  confirmLabel = 'Confirmar',
  cancelLabel = 'Cancelar',
  onConfirm,
  onCancel,
  altLabel,
  onAlt,
}: ConfirmDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const openerRef = useRef<HTMLElement | null>(null)
  const titleId = useId()
  const messageId = useId()

  useLayoutEffect(() => {
    if (!open) {
      return
    }
    const ativo = document.activeElement
    const opener =
      ativo instanceof HTMLElement && ativo !== document.body && !dialogRef.current?.contains(ativo)
        ? ativo
        : openerRef.current
    openerRef.current = opener
    const dialog = dialogRef.current
    if (dialog && !dialog.open) {
      dialog.showModal()
    }
    return () => {
      if (dialog?.open) {
        dialog.close()
      }
      const devolverFoco = () => {
        if (opener && document.contains(opener)) {
          opener.focus()
        }
      }
      devolverFoco()
      queueMicrotask(devolverFoco)
      requestAnimationFrame(devolverFoco)
    }
  }, [open])

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) {
      return
    }
    function handleCancel(event: Event) {
      event.preventDefault()
      onCancel()
    }
    dialog.addEventListener('cancel', handleCancel)
    return () => dialog.removeEventListener('cancel', handleCancel)
  }, [onCancel])

  if (!open) {
    return null
  }

  return (
    <dialog
      ref={dialogRef}
      className="confirm-dialog"
      aria-labelledby={titleId}
      aria-describedby={messageId}
    >
      <form
        method="dialog"
        className="confirm-dialog__form"
        onSubmit={(event) => {
          event.preventDefault()
          onConfirm()
        }}
      >
        <h2 id={titleId} className="confirm-dialog__title">
          {title}
        </h2>
        <p id={messageId} className="confirm-dialog__message">
          {message}
        </p>
        <div className="confirm-dialog__actions">
          <button type="button" className="btn btn--secondary" onClick={onCancel}>
            {cancelLabel}
          </button>
          {altLabel ? (
            <button type="button" className="btn btn--secondary" onClick={onAlt}>
              {altLabel}
            </button>
          ) : null}
          <button type="submit" className="btn btn--primary">
            {confirmLabel}
          </button>
        </div>
      </form>
    </dialog>
  )
}
