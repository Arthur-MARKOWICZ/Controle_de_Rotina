import '@testing-library/jest-dom/vitest'

import { definirDuracaoConclusaoPadrao } from '../conclusao/useConclusaoAnimada'

// Testes não esperam a animação de conclusão; os que verificam a animação definem a própria duração.
definirDuracaoConclusaoPadrao(0)

if (typeof HTMLDialogElement !== 'undefined') {
  if (!HTMLDialogElement.prototype.showModal) {
    HTMLDialogElement.prototype.showModal = function showModal(this: HTMLDialogElement) {
      this.setAttribute('open', '')
    }
  }
  if (!HTMLDialogElement.prototype.close) {
    HTMLDialogElement.prototype.close = function close(this: HTMLDialogElement) {
      this.removeAttribute('open')
      this.dispatchEvent(new Event('close'))
    }
  }
}
