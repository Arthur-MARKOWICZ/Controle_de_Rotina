import { describe, expect, it } from 'vitest'

import { contarAfetadasExclusao, idsVisiveisDaLista, intervaloDeIds } from './loteSelecao'

describe('loteSelecao', () => {
  it('lista ids visíveis incluindo subtarefas expandidas', () => {
    expect(
      idsVisiveisDaLista(
        [{ id: 'p' }, { id: 'q' }],
        { p: [{ id: 'f' }] },
        new Set(['p']),
      ),
    ).toEqual(['p', 'f', 'q'])
  })

  it('não inclui filhos de pai recolhido', () => {
    expect(idsVisiveisDaLista([{ id: 'p' }], { p: [{ id: 'f' }] }, new Set())).toEqual(['p'])
  })

  it('seleciona o intervalo nos dois sentidos', () => {
    expect(intervaloDeIds(['a', 'b', 'c'], 'a', 'c')).toEqual(['a', 'b', 'c'])
    expect(intervaloDeIds(['a', 'b', 'c'], 'c', 'a')).toEqual(['a', 'b', 'c'])
  })

  it('intervalo com âncora ausente devolve só o alvo', () => {
    expect(intervaloDeIds(['a'], 'x', 'a')).toEqual(['a'])
  })

  it('conta cascata de filhos carregados', () => {
    expect(
      contarAfetadasExclusao(
        [{ id: 'p', temFilhos: true }],
        { p: [{ id: 'f1' }, { id: 'f2' }] },
      ),
    ).toBe(3)
  })

  it('não duplica filha já selecionada', () => {
    expect(
      contarAfetadasExclusao(
        [
          { id: 'p', temFilhos: true },
          { id: 'f1' },
        ],
        { p: [{ id: 'f1' }] },
      ),
    ).toBe(2)
  })

  it('lista vazia devolve zero', () => {
    expect(contarAfetadasExclusao([], {})).toBe(0)
  })

  it('pai com filhos ainda não carregados conta só o pai', () => {
    expect(contarAfetadasExclusao([{ id: 'p', temFilhos: true }], {})).toBe(1)
  })
})
