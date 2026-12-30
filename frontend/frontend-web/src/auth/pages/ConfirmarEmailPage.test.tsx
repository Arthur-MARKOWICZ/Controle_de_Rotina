import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from '../api/authApi'
import { ConfirmarEmailPage } from './ConfirmarEmailPage'

vi.mock('../api/authApi', () => ({
  confirmarEmail: vi.fn(),
  ApiError: class ApiError extends Error {
    status: number
    title?: string
    constructor(status: number, message: string, title?: string) {
      super(message)
      this.status = status
      this.title = title
    }
  },
}))

function renderPagina(hash = '#token=tok-abc') {
  window.history.replaceState(null, '', `/confirmar-email${hash}`)
  return render(
    <MemoryRouter initialEntries={['/confirmar-email']}>
      <ConfirmarEmailPage />
    </MemoryRouter>,
  )
}

const botao = () => screen.getByRole('button', { name: /confirmar e-mail|confirmando/i })

describe('ConfirmarEmailPage', () => {
  beforeEach(() => {
    vi.mocked(authApi.confirmarEmail).mockReset()
  })

  afterEach(() => {
    window.history.replaceState(null, '', '/')
  })

  it('só abrir o link não faz requisição e remove o token da barra de endereço', () => {
    renderPagina()

    expect(authApi.confirmarEmail).not.toHaveBeenCalled()
    expect(window.location.hash).toBe('')
    expect(window.location.pathname).toBe('/confirmar-email')
  })

  it('confirma ao acionar o botão e oferece um link para continuar', async () => {
    vi.mocked(authApi.confirmarEmail).mockResolvedValue(undefined)
    renderPagina()

    await userEvent.click(botao())

    expect(vi.mocked(authApi.confirmarEmail).mock.calls).toEqual([['tok-abc']])
    expect(await screen.findByText(/e-mail (foi )?confirmado/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /continuar/i })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /confirmar e-mail/i })).not.toBeInTheDocument()
  })

  it('desabilita o botão durante o envio e não envia duas vezes', async () => {
    vi.mocked(authApi.confirmarEmail).mockReturnValue(new Promise(() => {}))
    renderPagina()

    await userEvent.click(botao())
    expect(botao()).toBeDisabled()
    await userEvent.click(botao())

    expect(authApi.confirmarEmail).toHaveBeenCalledTimes(1)
  })

  it.each(['', '#token=', '#outro=1'])('sem token (%s) mostra link inválido sem requisição', (hash) => {
    renderPagina(hash)

    expect(screen.getByRole('alert')).toHaveTextContent(/inválido|expirou/i)
    expect(screen.getByText(/entr(e|ar) na (sua )?conta/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /confirmar e-mail/i })).not.toBeInTheDocument()
    expect(authApi.confirmarEmail).not.toHaveBeenCalled()
  })

  it('400 mostra link inválido e orienta entrar na conta para pedir outro', async () => {
    vi.mocked(authApi.confirmarEmail).mockRejectedValue(
      new authApi.ApiError(400, 'x', 'Link inválido ou expirado'),
    )
    renderPagina()

    await userEvent.click(botao())

    expect(await screen.findByRole('alert')).toHaveTextContent(/inválido|expirou/i)
    expect(screen.getByText(/entr(e|ar) na (sua )?conta/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /confirmar e-mail/i })).not.toBeInTheDocument()
  })

  it.each([
    ['rede', new TypeError('Failed to fetch')],
    ['429', new authApi.ApiError(429, 'x')],
    ['500', new authApi.ApiError(500, 'x')],
    ['resposta não JSON', new authApi.ApiError(200, 'A resposta da API não é JSON válido.')],
  ])('falha temporária (%s) mostra erro e permite repetir com o mesmo token', async (_caso, erro) => {
    vi.mocked(authApi.confirmarEmail).mockRejectedValueOnce(erro).mockResolvedValueOnce(undefined)
    renderPagina()

    await userEvent.click(botao())
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(botao()).toBeEnabled()
    await userEvent.click(botao())

    expect(vi.mocked(authApi.confirmarEmail).mock.calls).toEqual([['tok-abc'], ['tok-abc']])
    expect(await screen.findByText(/e-mail (foi )?confirmado/i)).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})
