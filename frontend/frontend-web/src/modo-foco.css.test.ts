import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { describe, expect, it } from 'vitest'

const css = readFileSync(join(dirname(fileURLToPath(import.meta.url)), 'styles', 'modo-foco.css'), 'utf8')

/** Remove os blocos `@media (prefers-reduced-motion: no-preference)` contando chaves. */
function semMovimento(fonte: string): string {
  const inicio = fonte.indexOf('@media (prefers-reduced-motion: no-preference)')
  if (inicio < 0) {
    return fonte
  }
  let fim = fonte.indexOf('{', inicio)
  for (let profundidade = 0; fim < fonte.length; fim += 1) {
    if (fonte[fim] === '{') profundidade += 1
    if (fonte[fim] === '}' && --profundidade === 0) break
  }
  return semMovimento(fonte.slice(0, inicio) + fonte.slice(fim + 1))
}

describe('modo-foco.css', () => {
  it('só anima ou transiciona em prefers-reduced-motion: no-preference', () => {
    const fora = semMovimento(css)
    const comMovimento = (fora.match(/\b(animation|transition)[\w-]*\s*:[^;]+;/g) ?? []).filter(
      (d) => !/:\s*none\b/.test(d),
    )
    expect(comMovimento).toEqual([])
  })

  it('usa só tokens de tema, sem cor fixa nem !important', () => {
    expect(css).toMatch(/var\(--/)
    expect(css).not.toMatch(/#[0-9a-fA-F]{3,8}\b|\brgba?\(|!important/)
  })
})
