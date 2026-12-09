import { afterEach, describe, expect, it, vi } from 'vitest'

import { focarControle } from './focarControle'

afterEach(() => {
  document.body.innerHTML = ''
})

describe('focarControle', () => {
  it('foca o controle e o traz para o centro da área rolável', () => {
    document.body.innerHTML = '<input id="campo" />'
    const campo = document.getElementById('campo') as HTMLInputElement
    const rolar = vi.fn()
    campo.scrollIntoView = rolar

    focarControle('campo')

    expect(campo).toHaveFocus()
    expect(rolar).toHaveBeenCalledWith({ block: 'center' })
  })

  it('abre o <details> recolhido antes de focar o controle dentro dele', () => {
    document.body.innerHTML = '<details><summary>Org</summary><textarea id="desc"></textarea></details>'
    const detalhes = document.querySelector('details') as HTMLDetailsElement
    expect(detalhes.open).toBe(false)

    focarControle('desc')

    expect(detalhes.open).toBe(true)
    expect(document.getElementById('desc')).toHaveFocus()
  })

  it('mantém aberto um <details> que já estava aberto', () => {
    document.body.innerHTML = '<details open><input id="x" /></details>'

    focarControle('x')

    expect((document.querySelector('details') as HTMLDetailsElement).open).toBe(true)
    expect(document.getElementById('x')).toHaveFocus()
  })

  it('id inexistente não quebra nem move o foco', () => {
    document.body.innerHTML = '<input id="outro" />'
    const outro = document.getElementById('outro') as HTMLInputElement
    outro.focus()

    expect(() => focarControle('nao-existe')).not.toThrow()
    expect(outro).toHaveFocus()
  })

  it('sem scrollIntoView (jsdom) ainda foca e não quebra', () => {
    document.body.innerHTML = '<input id="campo" />'
    const campo = document.getElementById('campo') as HTMLInputElement
    expect(campo.scrollIntoView).toBeUndefined()

    expect(() => focarControle('campo')).not.toThrow()
    expect(campo).toHaveFocus()
  })

  it('controle desabilitado não recebe foco, mas não quebra', () => {
    document.body.innerHTML = '<input id="campo" disabled />'

    expect(() => focarControle('campo')).not.toThrow()
    expect(document.getElementById('campo')).not.toHaveFocus()
  })

  it('id vazio não quebra', () => {
    expect(() => focarControle('')).not.toThrow()
  })
})
