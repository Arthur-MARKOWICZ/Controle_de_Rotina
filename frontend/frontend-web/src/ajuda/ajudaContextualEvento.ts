export const EVENTO_FECHAR_AJUDA_CONTEXTUAL = 'rotina:fechar-ajuda-contextual'

export function fecharAjudaContextualAberta() {
  window.dispatchEvent(new Event(EVENTO_FECHAR_AJUDA_CONTEXTUAL))
}
