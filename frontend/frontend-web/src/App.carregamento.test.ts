import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

describe('carregamento inicial', () => {
  it('naoDeveImportarEstaticamenteTelasNemDrawersAlemDoLogin', () => {
    const app = readFileSync(resolve(__dirname, 'App.tsx'), 'utf8')

    const estaticas = [...app.matchAll(/^import \{([^}]*)\} from/gm)]
      .flatMap((m) => m[1].split(',').map((nome) => nome.trim()))
      .filter((nome) => /(Page|Drawer)$/.test(nome))

    expect(estaticas).toEqual(['LoginPage'])
  })
})
