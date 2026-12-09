/** Foca o controle e o traz para o meio da área rolável. */
export function focarControle(idControle: string) {
  const el = document.getElementById(idControle)
  // Campo dentro de <details> recolhido não é focável: abre antes.
  const secao = el?.closest('details')
  if (secao) {
    secao.open = true
  }
  el?.focus()
  el?.scrollIntoView?.({ block: 'center' })
}
