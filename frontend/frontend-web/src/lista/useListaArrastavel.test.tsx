import { act, fireEvent, render, renderHook, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useMemo } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ArrasteHandle } from './ArrasteHandle'
import { useListaArrastavel } from './useListaArrastavel'

function Lista({
  itens,
  onReordenar,
  disabled = false,
}: {
  itens: { id: string; titulo: string }[]
  onReordenar: (ids: string[]) => void | Promise<void>
  disabled?: boolean
}) {
  const ids = useMemo(() => itens.map((item) => item.id), [itens])
  const { idsVisiveis, handleProps, registrarItem, arrastandoId } = useListaArrastavel({
    ids,
    onReordenar,
    disabled,
  })
  const porId = new Map(itens.map((item) => [item.id, item]))

  return (
    <ul>
      {idsVisiveis.map((id) => {
        const item = porId.get(id)
        if (!item) {
          return null
        }
        return (
          <li key={id} ref={(el) => registrarItem(id, el)} data-arrastando={arrastandoId === id}>
            <ArrasteHandle label={`Reordenar ${item.titulo}`} {...handleProps(id)} />
            <span>{item.titulo}</span>
          </li>
        )
      })}
    </ul>
  )
}

const itens = [
  { id: 'a', titulo: 'Alfa' },
  { id: 'b', titulo: 'Beta' },
  { id: 'c', titulo: 'Gama' },
]

describe('useListaArrastavel', () => {
  it('move item para baixo com seta e persiste', async () => {
    const onReordenar = vi.fn()
    const user = userEvent.setup()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    screen.getByRole('button', { name: 'Reordenar Alfa' }).focus()
    await user.keyboard('{ArrowDown}')

    expect(onReordenar).toHaveBeenCalledWith(['b', 'a', 'c'])
  })

  it('move item para cima com seta', async () => {
    const onReordenar = vi.fn()
    const user = userEvent.setup()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    screen.getByRole('button', { name: 'Reordenar Beta' }).focus()
    await user.keyboard('{ArrowUp}')

    expect(onReordenar).toHaveBeenCalledWith(['b', 'a', 'c'])
  })

  it('não persiste quando a ordem não muda (seta além do limite)', async () => {
    const onReordenar = vi.fn()
    const user = userEvent.setup()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    screen.getByRole('button', { name: 'Reordenar Alfa' }).focus()
    await user.keyboard('{ArrowUp}')

    expect(onReordenar).not.toHaveBeenCalled()
  })

  it('não reordena quando disabled', () => {
    const onReordenar = vi.fn()
    render(<Lista itens={itens} onReordenar={onReordenar} disabled />)

    expect(screen.queryByRole('button', { name: /reordenar/i })).not.toBeInTheDocument()
    expect(screen.getByText('Alfa')).toBeInTheDocument()
    expect(onReordenar).not.toHaveBeenCalled()
  })

  it('reverte a ordem visível quando persistir rejeita', async () => {
    const onReordenar = vi.fn().mockRejectedValue(new Error('409'))
    const user = userEvent.setup()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    screen.getByRole('button', { name: 'Reordenar Alfa' }).focus()
    await user.keyboard('{ArrowDown}')

    expect(onReordenar).toHaveBeenCalled()
    expect(await screen.findByText('Alfa')).toBeInTheDocument()
    const titulos = screen.getAllByText(/Alfa|Beta|Gama/).map((el) => el.textContent)
    expect(titulos).toEqual(['Alfa', 'Beta', 'Gama'])
  })

  it('ignora teclas que não são setas', async () => {
    const onReordenar = vi.fn()
    const user = userEvent.setup()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    screen.getByRole('button', { name: 'Reordenar Alfa' }).focus()
    await user.keyboard('{Enter}')
    await user.keyboard('x')

    expect(onReordenar).not.toHaveBeenCalled()
  })

  it('expõe ids iniciais no hook', () => {
    const { result } = renderHook(() =>
      useListaArrastavel({ ids: ['a', 'b'], onReordenar: vi.fn() }),
    )

    expect(result.current.idsVisiveis).toEqual(['a', 'b'])
    expect(result.current.arrastandoId).toBeNull()
  })
})

describe('useListaArrastavel: arraste por ponteiro', () => {
  const ALTURA = 40
  const ordem = () => screen.getAllByRole('listitem').map((li) => li.textContent)
  const handle = (titulo: string) => screen.getByRole('button', { name: `Reordenar ${titulo}` })
  /** clientY no terço superior da linha `indice`. */
  const linha = (indice: number) => ({ clientY: indice * ALTURA + 10, pointerId: 1 })

  beforeEach(() => {
    // jsdom não tem captura de ponteiro nem layout.
    HTMLElement.prototype.setPointerCapture = vi.fn()
    vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
      const indice = Array.from(this.parentElement?.children ?? []).indexOf(this)
      return { top: indice * ALTURA, height: ALTURA } as DOMRect
    })
  })

  afterEach(() => {
    vi.restoreAllMocks()
    delete (HTMLElement.prototype as Partial<HTMLElement>).setPointerCapture
  })

  it('deveReordenarDuranteOArrasteEPersistirSoAoSoltar', () => {
    const onReordenar = vi.fn()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    fireEvent.pointerDown(handle('Alfa'), { button: 0, pointerId: 1 })
    fireEvent.pointerMove(handle('Alfa'), linha(1))

    expect(ordem()).toEqual(['Beta', 'Alfa', 'Gama'])
    expect(onReordenar).not.toHaveBeenCalled()

    fireEvent.pointerUp(handle('Alfa'), { pointerId: 1 })

    expect(onReordenar).toHaveBeenCalledExactlyOnceWith(['b', 'a', 'c'])
  })

  it('deveMandarParaOFimQuandoOPonteiroPassaDaUltimaLinha', () => {
    const onReordenar = vi.fn()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    fireEvent.pointerDown(handle('Alfa'), { button: 0, pointerId: 1 })
    fireEvent.pointerMove(handle('Alfa'), { clientY: 999, pointerId: 1 })
    fireEvent.pointerCancel(handle('Alfa'), { pointerId: 1 })

    expect(onReordenar).toHaveBeenCalledExactlyOnceWith(['b', 'c', 'a'])
  })

  it('naoDevePersistirQuandoSoltaNoMesmoLugar', () => {
    const onReordenar = vi.fn()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    fireEvent.pointerDown(handle('Alfa'), { button: 0, pointerId: 1 })
    fireEvent.pointerMove(handle('Alfa'), linha(0))
    fireEvent.pointerUp(handle('Alfa'), { pointerId: 1 })

    expect(onReordenar).not.toHaveBeenCalled()
  })

  it('naoDeveArrastarComBotaoDireitoNemMoverSemPressionar', () => {
    const onReordenar = vi.fn()
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    fireEvent.pointerDown(handle('Alfa'), { button: 2, pointerId: 1 })
    fireEvent.pointerMove(handle('Alfa'), linha(2))
    fireEvent.pointerUp(handle('Alfa'), { pointerId: 1 })

    expect(ordem()).toEqual(['Alfa', 'Beta', 'Gama'])
    expect(onReordenar).not.toHaveBeenCalled()
  })

  it('deveIgnorarListaNovaDoServidorDuranteOArraste', () => {
    const onReordenar = vi.fn()
    const tela = render(<Lista itens={itens} onReordenar={onReordenar} />)

    fireEvent.pointerDown(handle('Alfa'), { button: 0, pointerId: 1 })
    tela.rerender(<Lista itens={[itens[2], itens[1], itens[0]]} onReordenar={onReordenar} />)

    expect(ordem()).toEqual(['Alfa', 'Beta', 'Gama'])
  })

  it('deveAdotarAOrdemNovaDoServidorForaDoArraste', () => {
    const tela = render(<Lista itens={itens} onReordenar={vi.fn()} />)

    tela.rerender(<Lista itens={[itens[2], itens[0], itens[1]]} onReordenar={vi.fn()} />)

    expect(ordem()).toEqual(['Gama', 'Alfa', 'Beta'])
  })

  it('deveVoltarAOrdemDoServidorQuandoPersistirOArrasteFalha', async () => {
    const onReordenar = vi.fn().mockRejectedValue(new Error('409'))
    render(<Lista itens={itens} onReordenar={onReordenar} />)

    fireEvent.pointerDown(handle('Alfa'), { button: 0, pointerId: 1 })
    fireEvent.pointerMove(handle('Alfa'), linha(2))
    await act(async () => {
      fireEvent.pointerUp(handle('Alfa'), { pointerId: 1 })
    })

    expect(ordem()).toEqual(['Alfa', 'Beta', 'Gama'])
  })
})
