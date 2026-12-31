import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as api from './dispositivoApi'
import { McpAutorizarPage } from './McpAutorizarPage'

vi.mock('./dispositivoApi')

// 15:00 no fuso do ambiente de teste (o formato "HH:mm" não pode depender do TZ da máquina)
const PEDIDO_LOCAL = new Date(2026, 11, 21, 15, 0)
const AUTORIZACAO = {
  rotulo: 'Linux, Cursor',
  status: 'PENDENTE',
  criadoEm: PEDIDO_LOCAL.toISOString(),
  expiraEm: new Date(PEDIDO_LOCAL.getTime() + 600_000).toISOString(),
} as const

function renderizar(url = '/mcp/autorizar?codigo=WDJB-MJHT') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <McpAutorizarPage />
    </MemoryRouter>,
  )
}

describe('McpAutorizarPage', () => {
  beforeEach(() => {
    vi.mocked(api.consultarAutorizacao).mockReset().mockResolvedValue(AUTORIZACAO)
    vi.mocked(api.aprovarAutorizacao).mockReset().mockResolvedValue(undefined)
    vi.mocked(api.negarAutorizacao).mockReset().mockResolvedValue(undefined)
    vi.mocked(api.listarAgentes).mockReset().mockResolvedValue([])
    vi.mocked(api.revogarAgente).mockReset()
  })

  it('abre com código válido: mostra rótulo, código e os botões', async () => {
    renderizar()

    expect(await screen.findByText('Linux, Cursor')).toBeInTheDocument()
    expect(screen.getByText('WDJB-MJHT')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Autorizar' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Negar' })).toBeEnabled()
    expect(api.consultarAutorizacao).toHaveBeenCalledWith('WDJB-MJHT')
  })

  it('lista exatamente o que a allowlist do agente permite e nega', async () => {
    renderizar()
    await screen.findByText('Linux, Cursor')

    const pode = screen.getByRole('heading', { name: 'O agente pode' }).parentElement as HTMLElement
    const naoPode = screen.getByRole('heading', { name: 'O agente não pode' }).parentElement as HTMLElement
    for (const item of [/ver, criar e editar tarefas/i, /capacidade semanal/i, /plano do dia/i, /execuções/i, /histórico/i, /ler o seu perfil/i]) {
      expect(within(pode).getByText(item)).toBeInTheDocument()
    }
    for (const item of [/excluir/i, /lançamentos de avanço/i, /alterar ou apagar a conta/i, /integrações/i, /criar issues no github/i, /autorizar ou revogar outros agentes/i]) {
      expect(naoPode).toHaveTextContent(item)
    }
    expect(screen.queryByText(/ver a senha/i)).not.toBeInTheDocument()
  })

  it.each([
    ['hábitos', ['ver', 'criar', 'editar', 'marcar']],
    ['decidir', ['ver', 'criar', 'editar', 'promover']],
    ['projetos', ['ver', 'criar', 'editar', 'arquivar', 'reativar']],
    ['metas', ['ver', 'criar', 'editar', 'concluir', 'arquivar', 'reabrir', 'registrar e corrigir avanços']],
    ['tags', ['ver', 'criar', 'editar']],
  ])('lista o que o agente pode fazer com %s', async (area, verbos) => {
    renderizar()
    await screen.findByText('Linux, Cursor')

    const pode = screen.getByRole('heading', { name: 'O agente pode' }).parentElement as HTMLElement
    const item = within(pode).getByText(new RegExp(area, 'i'))
    for (const verbo of verbos) {
      expect(item).toHaveTextContent(new RegExp(verbo, 'i'))
    }
  })

  it('não diz mais que o agente está impedido de ver ou mudar projetos', async () => {
    renderizar()
    await screen.findByText('Linux, Cursor')

    const naoPode = screen.getByRole('heading', { name: 'O agente não pode' }).parentElement as HTMLElement
    expect(naoPode).not.toHaveTextContent(/ver ou mudar projetos/i)
  })

  it('mostra a hora do pedido para conferir com o terminal', async () => {
    renderizar()

    expect(await screen.findByText('pedido às 15:00')).toBeInTheDocument()
  })

  it('?codigo= inválido: mantém o campo preenchido e deixa digitar outro código', async () => {
    vi.mocked(api.consultarAutorizacao)
      .mockReset()
      .mockRejectedValueOnce(new ApiError(404, 'x', 'Código não encontrado'))
      .mockResolvedValue(AUTORIZACAO)
    renderizar('/mcp/autorizar?codigo=zzzzzzzz')

    expect(
      await screen.findByText('Código não encontrado ou expirado. Rode o comando de novo no terminal.'),
    ).toBeInTheDocument()
    const campo = screen.getByLabelText(/código/i)
    expect(campo).toHaveValue('zzzzzzzz')
    fireEvent.change(campo, { target: { value: 'wdjbmjht' } })
    fireEvent.click(screen.getByRole('button', { name: /continuar/i }))

    expect(await screen.findByText('Linux, Cursor')).toBeInTheDocument()
    expect(api.consultarAutorizacao).toHaveBeenLastCalledWith('WDJB-MJHT')
    expect(screen.queryByText(/não encontrado ou expirado/i)).not.toBeInTheDocument()
  })

  it('?codigo= válido: não mostra o campo de digitação', async () => {
    renderizar()

    await screen.findByText('Linux, Cursor')
    expect(screen.queryByLabelText(/código/i)).not.toBeInTheDocument()
  })

  it('aprovar duas vezes (2ª idempotente, 204): continua em "Agente autorizado"', async () => {
    renderizar()

    fireEvent.click(await screen.findByRole('button', { name: 'Autorizar' }))

    expect(await screen.findByText('Agente autorizado. Pode voltar ao terminal.')).toBeInTheDocument()
    expect(screen.queryByText(/não encontrado/i)).not.toBeInTheDocument()
  })

  it('Autorizar: aprova, confirma e recarrega a lista de agentes', async () => {
    renderizar()

    fireEvent.click(await screen.findByRole('button', { name: 'Autorizar' }))

    expect(await screen.findByText('Agente autorizado. Pode voltar ao terminal.')).toBeInTheDocument()
    expect(api.aprovarAutorizacao).toHaveBeenCalledWith('WDJB-MJHT')
    expect(api.negarAutorizacao).not.toHaveBeenCalled()
    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalledTimes(2))
    expect(screen.queryByRole('button', { name: 'Autorizar' })).not.toBeInTheDocument()
  })

  it('Negar: mostra "Autorização negada" e não recarrega agentes', async () => {
    renderizar()
    await screen.findByText('Linux, Cursor')
    const chamadasIniciais = vi.mocked(api.listarAgentes).mock.calls.length

    fireEvent.click(screen.getByRole('button', { name: 'Negar' }))

    expect(await screen.findByText('Autorização negada')).toBeInTheDocument()
    expect(api.negarAutorizacao).toHaveBeenCalledWith('WDJB-MJHT')
    expect(api.aprovarAutorizacao).not.toHaveBeenCalled()
    expect(vi.mocked(api.listarAgentes).mock.calls.length).toBe(chamadasIniciais)
  })

  it('sem ?codigo=: mostra o campo e consulta o código digitado em minúsculas', async () => {
    renderizar('/mcp/autorizar')

    expect(api.consultarAutorizacao).not.toHaveBeenCalled()
    fireEvent.change(screen.getByLabelText(/código/i), { target: { value: 'wdjbmjht' } })
    fireEvent.click(screen.getByRole('button', { name: /continuar/i }))

    expect(await screen.findByText('Linux, Cursor')).toBeInTheDocument()
    expect(screen.getByText('WDJB-MJHT')).toBeInTheDocument()
    expect(api.consultarAutorizacao).toHaveBeenCalledWith(expect.stringMatching(/^wdjb-?mjht$/i))
  })

  it('código em branco no campo: não consulta a API', async () => {
    renderizar('/mcp/autorizar')

    fireEvent.click(screen.getByRole('button', { name: /continuar/i }))

    expect(api.consultarAutorizacao).not.toHaveBeenCalled()
  })

  it('404 na consulta: mensagem de expirado e sem botão Autorizar', async () => {
    vi.mocked(api.consultarAutorizacao).mockRejectedValue(new ApiError(404, 'x', 'Código não encontrado'))
    renderizar()

    expect(
      await screen.findByText('Código não encontrado ou expirado. Rode o comando de novo no terminal.'),
    ).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Autorizar' })).not.toBeInTheDocument()
  })

  it('409 ao aprovar: "Este código já foi usado." e o campo/código continuam na tela', async () => {
    vi.mocked(api.aprovarAutorizacao).mockRejectedValue(new ApiError(409, 'x', 'Código já decidido'))
    renderizar()

    fireEvent.click(await screen.findByRole('button', { name: 'Autorizar' }))

    expect(await screen.findByText('Este código já foi usado.')).toBeInTheDocument()
    expect(screen.getByText('WDJB-MJHT')).toBeInTheDocument()
  })

  it('409 ao negar: "Este código já foi usado."', async () => {
    vi.mocked(api.negarAutorizacao).mockRejectedValue(new ApiError(409, 'x', 'Código já decidido'))
    renderizar()

    fireEvent.click(await screen.findByRole('button', { name: 'Negar' }))

    expect(await screen.findByText('Este código já foi usado.')).toBeInTheDocument()
  })

  it('HTML do proxy: mensagem genérica e nunca o texto de parse', async () => {
    vi.mocked(api.consultarAutorizacao).mockRejectedValue(
      new ApiError(200, 'Resposta inválida da API (não é JSON).'),
    )
    renderizar()

    expect(await screen.findByText('Não foi possível falar com o servidor.')).toBeInTheDocument()
    expect(screen.queryByText(/não é JSON/i)).not.toBeInTheDocument()
  })

  it('falha de rede ao aprovar: mensagem genérica e botões continuam disponíveis', async () => {
    vi.mocked(api.aprovarAutorizacao).mockRejectedValue(new TypeError('Failed to fetch'))
    renderizar()

    fireEvent.click(await screen.findByRole('button', { name: 'Autorizar' }))

    expect(await screen.findByText('Não foi possível falar com o servidor.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Autorizar' })).toBeEnabled()
  })

  it('clique duplo em Autorizar chama a API uma única vez', async () => {
    vi.mocked(api.aprovarAutorizacao).mockReturnValue(new Promise(() => {}))
    renderizar()
    const botao = await screen.findByRole('button', { name: 'Autorizar' })

    fireEvent.click(botao)
    fireEvent.click(botao)

    expect(api.aprovarAutorizacao).toHaveBeenCalledTimes(1)
  })
})
