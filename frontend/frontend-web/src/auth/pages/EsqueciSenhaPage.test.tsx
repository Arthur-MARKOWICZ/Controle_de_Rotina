import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from '../api/authApi'
import { EsqueciSenhaPage } from './EsqueciSenhaPage'

vi.mock('../api/authApi', () => ({
  esqueciSenha: vi.fn(),
  ApiError: class ApiError extends Error {
    status: number
    constructor(status: number, message: string) {
      super(message)
      this.status = status
    }
  },
}))

function renderPagina() {
  return render(
    <MemoryRouter initialEntries={['/esqueci-senha']}>
      <Routes>
        <Route path="/esqueci-senha" element={<EsqueciSenhaPage />} />
        <Route path="/login" element={<p>Tela de login</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

async function enviar(email: string) {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText(/^email$/i), email)
  await user.click(screen.getByRole('button', { name: /enviar link/i }))
  return user
}

describe('EsqueciSenhaPage', () => {
  beforeEach(() => {
    vi.mocked(authApi.esqueciSenha).mockReset()
  })

  it('mostra a confirmação neutra depois de enviar e troca o formulário', async () => {
    vi.mocked(authApi.esqueciSenha).mockResolvedValue(undefined)
    renderPagina()

    await enviar('ana@email.com')

    expect(await screen.findByRole('status')).toHaveTextContent(/se o e-mail tiver conta, enviamos um link/i)
    expect(authApi.esqueciSenha).toHaveBeenCalledWith('ana@email.com')
    expect(screen.queryByRole('button', { name: /enviar link/i })).not.toBeInTheDocument()
  })

  it('e-mail inválido mostra o erro no campo e não faz requisição', async () => {
    renderPagina()

    await enviar('abc')

    expect(screen.getByRole('alert')).toHaveTextContent(/informe um email válido/i)
    expect(authApi.esqueciSenha).not.toHaveBeenCalled()
    expect(screen.getByLabelText(/^email$/i)).toHaveFocus()
  })

  it('campo vazio não faz requisição', async () => {
    const user = userEvent.setup()
    renderPagina()

    await user.click(screen.getByRole('button', { name: /enviar link/i }))

    expect(authApi.esqueciSenha).not.toHaveBeenCalled()
    expect(screen.getByRole('alert')).toHaveTextContent(/informe um email válido/i)
  })

  it('429 mostra o alerta de muitas tentativas e mantém o formulário editável', async () => {
    vi.mocked(authApi.esqueciSenha).mockRejectedValue(new authApi.ApiError(429, 'x'))
    renderPagina()

    await enviar('ana@email.com')

    expect(await screen.findByRole('alert')).toHaveTextContent(/muitas tentativas/i)
    expect(screen.getByLabelText(/^email$/i)).toBeEnabled()
    expect(screen.getByRole('button', { name: /enviar link/i })).toBeEnabled()
  })

  it('falha de rede mostra mensagem genérica e mantém o formulário', async () => {
    vi.mocked(authApi.esqueciSenha).mockRejectedValue(new TypeError('Failed to fetch'))
    renderPagina()

    await enviar('ana@email.com')

    expect(await screen.findByRole('alert')).toHaveTextContent(/não foi possível enviar o pedido/i)
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('desabilita o botão enquanto envia e não reenvia por duplo clique', async () => {
    let resolver: () => void = () => {}
    vi.mocked(authApi.esqueciSenha).mockReturnValue(new Promise<void>((r) => (resolver = r)))
    renderPagina()

    const user = await enviar('ana@email.com')
    const botao = screen.getByRole('button', { name: /enviando/i })
    expect(botao).toBeDisabled()
    await user.click(botao)
    expect(authApi.esqueciSenha).toHaveBeenCalledTimes(1)

    resolver()
    expect(await screen.findByRole('status')).toBeInTheDocument()
  })

  it('erro de rede seguido de novo envio bem-sucedido limpa o alerta', async () => {
    vi.mocked(authApi.esqueciSenha)
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValueOnce(undefined)
    renderPagina()

    const user = await enviar('ana@email.com')
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /enviar link/i }))

    expect(await screen.findByRole('status')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('link "Voltar para o login" leva ao login', async () => {
    const user = userEvent.setup()
    renderPagina()

    await user.click(screen.getByRole('link', { name: /voltar para o login/i }))

    expect(screen.getByText('Tela de login')).toBeInTheDocument()
  })
})
