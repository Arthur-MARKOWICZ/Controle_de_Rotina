type InlineAlertProps = {
  children: string
  tone?: 'error' | 'success' | 'info'
  /** Quando informado, mostra o botão "Fechar" (avisos dispensáveis). */
  onFechar?: () => void
}

export function InlineAlert({ children, tone = 'error', onFechar }: InlineAlertProps) {
  const role = tone === 'error' ? 'alert' : 'status'
  return (
    <p className={`inline-alert inline-alert--${tone}`} role={role}>
      {children}
      {onFechar ? (
        <button type="button" className="inline-alert__fechar" aria-label="Fechar aviso" onClick={onFechar}>
          ×
        </button>
      ) : null}
    </p>
  )
}
