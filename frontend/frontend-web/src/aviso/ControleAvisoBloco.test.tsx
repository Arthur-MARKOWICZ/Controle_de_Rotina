import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import * as meApi from '../auth/api/meApi'
import { PerfilContaPage } from '../auth/pages/perfil/PerfilContaPage'
import { AuthProvider } from '../auth/session/AuthContext'
import { instalarNotificacao, removerNotificacao } from '../test/avisoFixtures'
import { gravarAvisoLigado, lerAvisoLigado } from './preferenciaAviso'

vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn(), atualizarMe: vi.fn() }))

function renderizar() {
  return render(
    <AuthProvider>
      <MemoryRouter>
        <PerfilContaPage />
      </MemoryRouter>
    </AuthProvider>,
  )
}

const controle = () => screen.findByRole('checkbox', { name: /avisar no início de cada bloco/i })
const COMO_LIBERAR = /liber[ea].*navegador|navegador.*liber[ea]/i

beforeEach(() => {
  localStorage.clear()
  vi.mocked(meApi.buscarMe).mockReset().mockResolvedValue({
    id: '1',
    nome: 'Ana',
    email: 'ana@email.com',
    xpTotal: 0,
    nivel: 1,
    xpNoNivel: 0,
    xpParaProximoNivel: 100,
    resumoEmail: false,
    emailVerificado: true,
  })
  vi.mocked(meApi.atualizarMe).mockReset()
})

afterEach(removerNotificacao)

describe('Perfil > Conta: aviso de bloco', () => {
  it('deveVirDesligadoSemPedirPermissaoEExplicarOsLimites', async () => {
    const { notification } = instalarNotificacao('default')
    renderizar()

    expect(await controle()).not.toBeChecked()
    expect(notification.requestPermission).not.toHaveBeenCalled()
    expect(screen.getByText(/tela bloqueada/i)).toBeInTheDocument()
    expect(screen.getByText(/app.*aberto/i)).toBeInTheDocument()
  })

  it('deveLigarQuandoConcedeEContinuarLigadoDepoisDeRecarregar', async () => {
    const { notification } = instalarNotificacao('default')
    notification.requestPermission.mockImplementation(async () => (notification.permission = 'granted'))
    const tela = renderizar()

    await userEvent.click(await controle())

    await waitFor(async () => expect(await controle()).toBeChecked())
    expect(notification.requestPermission).toHaveBeenCalledTimes(1)
    expect(lerAvisoLigado()).toBe(true)
    expect(meApi.atualizarMe).not.toHaveBeenCalled()

    tela.unmount()
    renderizar()
    expect(await controle()).toBeChecked()
  })

  it('deveDesligarEPersistir', async () => {
    instalarNotificacao('granted')
    gravarAvisoLigado(true)
    renderizar()

    await userEvent.click(await controle())

    expect(await controle()).not.toBeChecked()
    expect(lerAvisoLigado()).toBe(false)
  })

  it.each([
    ['negada na hora', 'default'],
    ['já bloqueada', 'denied'],
  ] as const)('deveContinuarDesligadoEExplicarQuandoPermissao %s', async (_nome, inicial) => {
    const { notification } = instalarNotificacao(inicial)
    notification.requestPermission.mockImplementation(async () => (notification.permission = 'denied'))
    renderizar()

    await userEvent.click(await controle())

    expect(await screen.findByText(COMO_LIBERAR)).toBeInTheDocument()
    expect(await controle()).not.toBeChecked()
    expect(lerAvisoLigado()).toBe(false)
  })

  it('deveContinuarDesligadoQuandoOPedidoEDispensado', async () => {
    instalarNotificacao('default')
    renderizar()

    await userEvent.click(await controle())

    expect(await controle()).not.toBeChecked()
    expect(lerAvisoLigado()).toBe(false)
  })

  it('deveMostrarErroEContinuarDesligadoQuandoRequestPermissionFalha', async () => {
    const { notification } = instalarNotificacao('default')
    notification.requestPermission.mockRejectedValue(new TypeError('falhou'))
    renderizar()

    await userEvent.click(await controle())

    expect(await screen.findByRole('alert')).toHaveTextContent(/não foi possível/i)
    expect(await controle()).not.toBeChecked()
    expect(lerAvisoLigado()).toBe(false)
  })

  it('deveMostrarDesligadoQuandoAPermissaoFoiRevogadaDepoisDeLigar', async () => {
    instalarNotificacao('denied')
    gravarAvisoLigado(true)
    renderizar()

    expect(await controle()).not.toBeChecked()
  })

  it('deveDesabilitarEOrientarAInstalarQuandoNaoHaNotificacao', async () => {
    renderizar()

    expect(await controle()).toBeDisabled()
    expect(screen.getByText(/instal[ea]/i)).toBeInTheDocument()
  })
})
