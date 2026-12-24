import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as execucaoApi from '../execucao/api/execucaoApi'
import { AppShell } from '../layout/AppShell'
import { diaAprovado, instalarNotificacao, itemAviso, removerNotificacao } from '../test/avisoFixtures'
import { ThemeProvider } from '../theme/ThemeProvider'
import { gravarAvisoLigado } from './preferenciaAviso'

vi.mock('../auth/session/AuthContext', () => ({ useAuth: () => ({ logout: vi.fn() }) }))
vi.mock('../auth/api/meApi', () => ({
  buscarMe: vi.fn().mockRejectedValue(new Error('fora do teste')),
  atualizarMe: vi.fn(),
}))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../execucao/api/execucaoApi')>()),
  listarExecucoes: vi.fn(),
  buscarSessaoAtiva: vi.fn().mockResolvedValue(null),
}))

let notificacao: ReturnType<typeof instalarNotificacao>

function renderizar() {
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={['/x']}>
        <Routes>
          <Route element={<AppShell />}>
            <Route path="/x" element={<h1>tela</h1>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  )
}

beforeEach(() => {
  // Só o relógio é fixo: os timers seguem reais para o waitFor.
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-24T14:00:00-03:00') })
  localStorage.clear()
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('sem rede no teste')))
  notificacao = instalarNotificacao()
  gravarAvisoLigado(true)
  vi.mocked(execucaoApi.listarExecucoes).mockReset().mockResolvedValue(diaAprovado(itemAviso()))
})

afterEach(() => {
  vi.useRealTimers()
  removerNotificacao()
})

describe('AppShell com aviso de bloco', () => {
  it('deveAvisarEmQualquerTelaLogadaEFecharAoSair', async () => {
    const tela = renderizar()
    await waitFor(() => expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1))

    tela.unmount()

    await waitFor(() => {
      for (const n of notificacao.visiveis) expect(n.close).toHaveBeenCalled()
    })
  })

  it('naoDeveMostrarErroNaTelaQuandoAConsultaDoAvisoFalha', async () => {
    vi.mocked(execucaoApi.listarExecucoes).mockRejectedValue(new ApiError(500, 'Erro interno.'))

    renderizar()
    await waitFor(() => expect(execucaoApi.listarExecucoes).toHaveBeenCalled())

    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByText('Erro interno.')).not.toBeInTheDocument()
  })
})
