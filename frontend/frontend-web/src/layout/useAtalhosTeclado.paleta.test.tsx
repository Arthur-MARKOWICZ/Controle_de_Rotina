import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import type { ReactNode } from 'react'

import { useAtalhosTeclado } from './useAtalhosTeclado'

const onPaleta = vi.fn()

function Harness({ enabled = true }: { enabled?: boolean }) {
  useAtalhosTeclado({ onNovaTarefa: vi.fn(), onAjuda: vi.fn(), onPaleta, enabled })
  return <input aria-label="campo" />
}

function montar(enabled?: boolean, extra?: ReactNode) {
  onPaleta.mockReset()
  return render(
    <MemoryRouter>
      <Harness enabled={enabled} />
      {extra}
    </MemoryRouter>,
  )
}

/** Devolve `false` quando houve preventDefault. */
const teclar = (init: KeyboardEventInit, alvo: Element | Window = window) => fireEvent.keyDown(alvo, init)

describe('useAtalhosTeclado — paleta', () => {
  it.each([
    ['Ctrl+K', { key: 'k', ctrlKey: true }],
    ['Cmd+K', { key: 'k', metaKey: true }],
    ['Ctrl+K com Caps Lock', { key: 'K', ctrlKey: true }],
  ])('abre com %s e bloqueia o atalho do navegador', (_nome, init) => {
    montar()

    const naoPrevenido = teclar(init)

    expect(onPaleta).toHaveBeenCalledOnce()
    expect(naoPrevenido).toBe(false)
  })

  it('deveAbrirComFocoEmCampoEditavelSemAlterarOTexto', () => {
    montar()
    const campo = screen.getByLabelText<HTMLInputElement>('campo')
    campo.value = 'texto'
    campo.focus()

    teclar({ key: 'k', ctrlKey: true }, campo)

    expect(onPaleta).toHaveBeenCalledOnce()
    expect(campo.value).toBe('texto')
  })

  it('naoDeveAbrirComOutroModalAbertoMasAindaPrevineOPadrao', () => {
    montar(true, <dialog open>outro</dialog>)

    const naoPrevenido = teclar({ key: 'k', ctrlKey: true })

    expect(onPaleta).not.toHaveBeenCalled()
    expect(naoPrevenido).toBe(false)
  })

  it.each([
    ['K sem modificador', { key: 'k' }],
    ['Ctrl+Alt+K (AltGr)', { key: 'k', ctrlKey: true, altKey: true }],
    ['Ctrl+J', { key: 'j', ctrlKey: true }],
  ])('não abre com %s', (_nome, init) => {
    montar()

    teclar(init)

    expect(onPaleta).not.toHaveBeenCalled()
  })

  it('pausado ignora os outros atalhos mas mantém o Ctrl+K', () => {
    const onNovaTarefa = vi.fn()
    function Pausado() {
      useAtalhosTeclado({ onNovaTarefa, onAjuda: vi.fn(), onPaleta, pausado: true })
      return null
    }
    onPaleta.mockReset()
    render(
      <MemoryRouter>
        <Pausado />
      </MemoryRouter>,
    )

    teclar({ key: 'n' })
    teclar({ key: 'k', ctrlKey: true })

    expect(onNovaTarefa).not.toHaveBeenCalled()
    expect(onPaleta).toHaveBeenCalledOnce()
  })

  it('não abre quando desabilitado', () => {
    montar(false)

    teclar({ key: 'k', ctrlKey: true })

    expect(onPaleta).not.toHaveBeenCalled()
  })
})
