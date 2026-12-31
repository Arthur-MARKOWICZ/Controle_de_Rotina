import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { atualizarMe } from '../api/meApi'
import * as apiClient from '../session/apiClient'
import { AvisoEmailNaoConfirmado } from './AvisoEmailNaoConfirmado'

vi.mock('../session/apiClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../session/apiClient')>()
  return { ...actual, apiFetch: vi.fn() }
})

const ME = {
  id: '1',
  nome: 'Ana',
  email: 'ana@email.com',
  xpTotal: 0,
  nivel: 1,
  xpNoNivel: 0,
  xpParaProximoNivel: 10,
  resumoEmail: false,
  emailVerificado: false,
}

function json(status: number, corpo: unknown) {
  return new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } })
}

/** `me` é lido a cada chamada de GET /me; `reenvio` responde ao POST. */
let me: typeof ME
let reenvio: () => Promise<Response>

function renderizar() {
  return render(
    <MemoryRouter>
      <AvisoEmailNaoConfirmado />
    </MemoryRouter>,
  )
}

const reenviar = () => screen.findByRole('button', { name: /reenviar/i })
const semAviso = () => expect(screen.queryByRole('button', { name: /reenviar/i })).not.toBeInTheDocument()
const chamadasDeReenvio = () =>
  vi.mocked(apiClient.apiFetch).mock.calls.filter(([url]) => url === '/me/email/verificacao')

async function consultou() {
  await waitFor(() => expect(apiClient.apiFetch).toHaveBeenCalled())
  await act(async () => {})
}

describe('AvisoEmailNaoConfirmado', () => {
  beforeEach(() => {
    sessionStorage.clear()
    me = ME
    reenvio = async () => new Response(null, { status: 202 })
    vi.mocked(apiClient.apiFetch)
      .mockReset()
      .mockImplementation(async (url, init) => {
        if (url === '/me/email/verificacao') {
          return reenvio()
        }
        if (init?.method === 'PUT') {
          me = { ...me, ...(JSON.parse(init.body as string) as { email: string }), emailVerificado: false }
        }
        return json(200, me)
      })
  })

  it('mostra o endereço, "Reenviar" e "Corrigir e-mail"', async () => {
    renderizar()

    expect(await reenviar()).toBeEnabled()
    expect(screen.getByText(/ana@email\.com/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /corrigir e-mail/i })).toHaveAttribute('href', '/perfil/conta')
  })

  it('não aparece com o e-mail confirmado', async () => {
    me = { ...ME, emailVerificado: true }
    renderizar()

    await consultou()

    semAviso()
  })

  it.each([
    ['500', async () => json(500, { title: 'Erro' })],
    ['HTML do proxy', async () => new Response('<!doctype html>', { status: 200 })],
    ['rede', async () => Promise.reject(new TypeError('Failed to fetch'))],
  ])('não aparece quando a consulta da conta falha (%s)', async (_caso, resposta) => {
    vi.mocked(apiClient.apiFetch).mockImplementation(resposta)
    renderizar()

    await consultou()

    semAviso()
  })

  it('fica indisponível durante o reenvio e confirma o envio', async () => {
    let responder: (r: Response) => void = () => {}
    reenvio = () => new Promise((r) => (responder = r))
    renderizar()

    await userEvent.click(await reenviar())
    expect(await reenviar()).toBeDisabled()
    await userEvent.click(await reenviar())
    expect(chamadasDeReenvio()).toHaveLength(1)
    await act(async () => responder(new Response(null, { status: 202 })))

    expect(await screen.findByText(/enviad/i)).toBeInTheDocument()
  })

  it.each([
    ['429', async () => json(429, { title: 'Muitas tentativas', detail: 'Aguarde para reenviar.' }), /aguarde/i],
    ['500', async () => json(500, { title: 'Erro' }), /não foi possível|erro|tente/i],
    ['rede', async () => Promise.reject(new TypeError('Failed to fetch')), /não foi possível|tente/i],
  ])('reenvio com %s mostra a mensagem e permite tentar de novo', async (_caso, resposta, mensagem) => {
    reenvio = resposta
    renderizar()

    await userEvent.click(await reenviar())

    expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
    expect(await reenviar()).toBeEnabled()
  })

  it('some ao voltar o foco depois de confirmar em outra aba', async () => {
    renderizar()
    await reenviar()
    me = { ...ME, emailVerificado: true }

    act(() => {
      window.dispatchEvent(new Event('focus'))
    })

    await waitFor(semAviso)
  })

  it('aparece sem recarregar quando o e-mail é trocado no perfil', async () => {
    me = { ...ME, emailVerificado: true }
    renderizar()
    await consultou()
    semAviso()

    await act(async () => {
      await atualizarMe({ senhaAtual: 'Senha@123', email: 'nova@email.com' })
    })

    expect(await screen.findByText(/nova@email\.com/)).toBeInTheDocument()
  })

  it('dispensado não reaparece na mesma sessão para o mesmo endereço', async () => {
    const primeira = renderizar()
    await reenviar()

    await userEvent.click(screen.getByRole('button', { name: /dispensar|fechar/i }))
    semAviso()
    primeira.unmount()
    vi.mocked(apiClient.apiFetch).mockClear()
    renderizar()
    await consultou()

    semAviso()
  })

  it('dispensado volta a aparecer para outro endereço', async () => {
    const primeira = renderizar()
    await reenviar()
    await userEvent.click(screen.getByRole('button', { name: /dispensar|fechar/i }))
    primeira.unmount()
    me = { ...ME, email: 'outro@email.com' }

    renderizar()

    expect(await screen.findByText(/outro@email\.com/)).toBeInTheDocument()
  })
})
