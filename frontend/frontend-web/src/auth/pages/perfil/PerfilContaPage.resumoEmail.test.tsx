import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError, type UsuarioResponse } from '../../api/authApi'
import { notificarConta } from '../../api/contaEventos'
import * as meApi from '../../api/meApi'
import { AuthProvider } from '../../session/AuthContext'
import { PerfilContaPage } from './PerfilContaPage'

vi.mock('../../api/meApi', () => ({ buscarMe: vi.fn(), atualizarMe: vi.fn(), atualizarResumoEmail: vi.fn() }))

const ANA: UsuarioResponse = {
  id: '1',
  nome: 'Ana Silva',
  email: 'ana@email.com',
  xpTotal: 0,
  nivel: 1,
  xpNoNivel: 0,
  xpParaProximoNivel: 10,
  resumoEmail: false,
  emailVerificado: true,
}

function renderizar() {
  return render(
    <AuthProvider>
      <MemoryRouter>
        <PerfilContaPage />
      </MemoryRouter>
    </AuthProvider>,
  )
}

const controle = () => screen.findByRole('switch', { name: /resumo diário/i })

describe('PerfilContaPage: resumo por e-mail', () => {
  beforeEach(() => {
    vi.mocked(meApi.buscarMe).mockReset().mockResolvedValue(ANA)
    vi.mocked(meApi.atualizarMe).mockReset()
    vi.mocked(meApi.atualizarResumoEmail).mockReset()
  })

  it.each([true, false])('reflete o valor salvo (%s)', async (resumoEmail) => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({ ...ANA, resumoEmail })
    renderizar()

    expect(await controle()).toHaveProperty('checked', resumoEmail)
  })

  it('diz para qual e-mail vai e quando', async () => {
    renderizar()
    const secao = (await controle()).closest('section')

    expect(secao).toHaveTextContent('ana@email.com')
    expect(secao).toHaveTextContent(/07:00|\b7h/)
  })

  it('liga ao alternar, sem pedir senha, e confirma', async () => {
    vi.mocked(meApi.atualizarResumoEmail).mockResolvedValue({ ...ANA, resumoEmail: true })
    renderizar()

    await userEvent.click(await controle())

    expect(vi.mocked(meApi.atualizarResumoEmail).mock.calls).toEqual([[true]])
    expect(await screen.findByRole('status')).toBeInTheDocument()
    expect(await controle()).toBeChecked()
    expect(meApi.atualizarMe).not.toHaveBeenCalled()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('desliga ao alternar', async () => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({ ...ANA, resumoEmail: true })
    vi.mocked(meApi.atualizarResumoEmail).mockResolvedValue(ANA)
    renderizar()

    await userEvent.click(await controle())

    expect(vi.mocked(meApi.atualizarResumoEmail).mock.calls).toEqual([[false]])
    await waitFor(async () => expect(await controle()).not.toBeChecked())
  })

  it('fica indisponível enquanto salva e não envia duas vezes', async () => {
    let resolver: (usuario: UsuarioResponse) => void = () => {}
    vi.mocked(meApi.atualizarResumoEmail).mockReturnValue(new Promise((r) => (resolver = r)))
    renderizar()

    await userEvent.click(await controle())
    expect(await controle()).toBeDisabled()
    await userEvent.click(await controle())
    expect(meApi.atualizarResumoEmail).toHaveBeenCalledTimes(1)

    resolver({ ...ANA, resumoEmail: true })
    await waitFor(async () => expect(await controle()).toBeEnabled())
  })

  it.each([
    ['500', new ApiError(500, 'x')],
    ['401', new ApiError(401, 'x')],
    ['rede', new TypeError('Failed to fetch')],
  ])('falha (%s) mostra erro e volta ao valor salvo', async (_caso, erro) => {
    vi.mocked(meApi.atualizarResumoEmail).mockRejectedValue(erro)
    renderizar()

    await userEvent.click(await controle())

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(await controle()).not.toBeChecked()
    expect(await controle()).toBeEnabled()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('trocar o e-mail desliga o controle sem recarregar', async () => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({ ...ANA, resumoEmail: true })
    vi.mocked(meApi.atualizarMe).mockResolvedValue({ ...ANA, email: 'nova@email.com', resumoEmail: false })
    renderizar()
    expect(await controle()).toBeChecked()

    const email = screen.getByLabelText(/^email$/i)
    await userEvent.clear(email)
    await userEvent.type(email, 'nova@email.com')
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))

    await waitFor(async () => expect(await controle()).not.toBeChecked())
    expect(meApi.buscarMe).toHaveBeenCalledTimes(1)
  })

  it('salvar um e-mail novo limpa o aviso de resumo ligado', async () => {
    vi.mocked(meApi.atualizarResumoEmail).mockResolvedValue({ ...ANA, resumoEmail: true })
    vi.mocked(meApi.atualizarMe).mockResolvedValue({ ...ANA, email: 'nova@email.com', resumoEmail: false })
    renderizar()
    await userEvent.click(await controle())
    expect(await screen.findByText('Resumo diário ligado.')).toBeInTheDocument()

    const email = screen.getByLabelText(/^email$/i)
    await userEvent.clear(email)
    await userEvent.type(email, 'nova@email.com')
    await userEvent.type(screen.getByLabelText(/^senha atual$/i), 'Senha@123')
    await userEvent.click(screen.getByRole('button', { name: /salvar/i }))

    await waitFor(async () => expect(await controle()).not.toBeChecked())
    expect(screen.queryByText('Resumo diário ligado.')).not.toBeInTheDocument()
  })

  it('não confirmado e desligado: controle indisponível com a explicação', async () => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({ ...ANA, emailVerificado: false })
    renderizar()

    const switchResumo = await controle()

    expect(switchResumo).toBeDisabled()
    expect(switchResumo.closest('section')).toHaveTextContent(/confirm(e|ar) (o |seu )?e-mail/i)
    await userEvent.click(switchResumo)
    expect(meApi.atualizarResumoEmail).not.toHaveBeenCalled()
  })

  it('não confirmado e já ligado: consegue desligar e depois não religa', async () => {
    const ligado = { ...ANA, emailVerificado: false, resumoEmail: true }
    vi.mocked(meApi.buscarMe).mockResolvedValue(ligado)
    vi.mocked(meApi.atualizarResumoEmail).mockResolvedValue({ ...ligado, resumoEmail: false })
    renderizar()
    expect(await controle()).toBeEnabled()

    await userEvent.click(await controle())

    expect(vi.mocked(meApi.atualizarResumoEmail).mock.calls).toEqual([[false]])
    await waitFor(async () => expect(await controle()).toBeDisabled())
    expect(await controle()).not.toBeChecked()
  })

  it('confirmado: controle disponível e sem a explicação', async () => {
    renderizar()

    const switchResumo = await controle()

    expect(switchResumo).toBeEnabled()
    expect(switchResumo.closest('section')).not.toHaveTextContent(/confirm(e|ar) (o |seu )?e-mail/i)
  })

  it('libera o controle quando a conta relida chega confirmada', async () => {
    vi.mocked(meApi.buscarMe).mockResolvedValue({ ...ANA, emailVerificado: false })
    renderizar()
    expect(await controle()).toBeDisabled()

    act(() => {
      notificarConta(ANA)
    })

    expect(await controle()).toBeEnabled()
  })
})
