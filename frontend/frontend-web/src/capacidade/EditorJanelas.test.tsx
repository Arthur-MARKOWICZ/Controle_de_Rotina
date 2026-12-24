import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import * as janelaApi from './api/janelaHorarioApi'
import { EditorJanelas } from './EditorJanelas'

vi.mock('./api/janelaHorarioApi', () => ({ listarJanelas: vi.fn(), salvarJanelas: vi.fn() }))

const segunda = { diaSemana: 'SEGUNDA' as const, inicio: '19:00', fim: '22:00' }

function renderEditor() {
  render(
    <ToastProvider>
      <EditorJanelas />
    </ToastProvider>,
  )
}

const salvar = () => screen.getByRole('button', { name: /salvar janelas/i })
const adicionar = () => screen.findByRole('button', { name: /adicionar janela (em|na|no) segunda/i })
const inicio = (n: number) => screen.getByLabelText(new RegExp(`início da janela ${n} de segunda`, 'i'))
const fim = (n: number) => screen.getByLabelText(new RegExp(`fim da janela ${n} de segunda`, 'i'))

function preencher(n: number, de: string, ate: string) {
  fireEvent.change(inicio(n), { target: { value: de } })
  fireEvent.change(fim(n), { target: { value: ate } })
}

describe('EditorJanelas', () => {
  beforeEach(() => {
    vi.mocked(janelaApi.listarJanelas).mockReset().mockResolvedValue([])
    vi.mocked(janelaApi.salvarJanelas).mockReset().mockImplementation(async (j) => j)
  })

  it('informa que sem janelas não há horários e salva a janela adicionada', async () => {
    const user = userEvent.setup()
    renderEditor()

    expect(await screen.findByText(/sem janelas.*não tem horários/i)).toBeInTheDocument()
    await user.click(await adicionar())
    preencher(1, '19:00', '22:00')
    await user.click(salvar())

    expect(janelaApi.salvarJanelas).toHaveBeenCalledWith([segunda])
    expect(await screen.findByText(/janelas salvas/i)).toBeInTheDocument()
    expect(inicio(1)).toHaveValue('19:00')
    expect(fim(1)).toHaveValue('22:00')
  })

  it('edita e remove janelas existentes, enviando lista vazia', async () => {
    vi.mocked(janelaApi.listarJanelas).mockResolvedValue([segunda])
    const user = userEvent.setup()
    renderEditor()

    await user.click(
      await screen.findByRole('button', { name: /remover janela 1 de segunda/i }),
    )
    await user.click(salvar())

    expect(janelaApi.salvarJanelas).toHaveBeenCalledWith([])
  })

  it.each([
    ['fim antes do início', [['20:00', '19:00']], /depois do início/i],
    ['fim igual ao início', [['20:00', '20:00']], /depois do início/i],
    ['sobreposição', [['18:00', '20:00'], ['19:00', '21:00']], /sobrep/i],
  ])('erro local (%s) mostra mensagem, mantém o digitado e não chama a API', async (_, faixas, msg) => {
    const user = userEvent.setup()
    renderEditor()

    for (const [indice, [de, ate]] of faixas.entries()) {
      await user.click(await adicionar())
      preencher(indice + 1, de, ate)
    }
    await user.click(salvar())

    expect(await screen.findByText(msg)).toBeInTheDocument()
    expect(inicio(1)).toHaveValue(faixas[0][0])
    expect(janelaApi.salvarJanelas).not.toHaveBeenCalled()
  })

  it.each([
    [400, 'Cada janela precisa de pelo menos 30 minutos.'],
    [500, 'Erro interno.'],
  ])('erro %i da API mostra a mensagem e mantém o digitado', async (status, mensagem) => {
    vi.mocked(janelaApi.salvarJanelas).mockRejectedValue(new ApiError(status, mensagem))
    const user = userEvent.setup()
    renderEditor()

    await user.click(await adicionar())
    preencher(1, '19:00', '22:00')
    await user.click(salvar())

    expect(await screen.findByText(mensagem)).toBeInTheDocument()
    expect(inicio(1)).toHaveValue('19:00')
  })

  it('falha ao carregar mostra a mensagem', async () => {
    vi.mocked(janelaApi.listarJanelas).mockRejectedValue(new ApiError(500, 'Falhou ao carregar.'))
    renderEditor()

    expect(await screen.findByText('Falhou ao carregar.')).toBeInTheDocument()
  })
})
