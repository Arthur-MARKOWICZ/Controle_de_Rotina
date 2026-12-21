import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import * as api from './dispositivoApi'
import { McpIntegracaoPage } from './McpIntegracaoPage'

vi.mock('./dispositivoApi')

const AGENTE = (n: number) => ({ id: `a${n}`, rotulo: `Agente ${n}`, criadoEm: '2026-12-21T15:00:00Z', ultimoUsoEm: null })

function renderizar() {
  return render(
    <MemoryRouter initialEntries={['/perfil/integracoes/mcp']}>
      <McpIntegracaoPage />
    </MemoryRouter>,
  )
}

function definirClipboard(writeText: unknown) {
  Object.defineProperty(navigator, 'clipboard', { value: writeText === undefined ? undefined : { writeText }, configurable: true })
}

describe('McpIntegracaoPage', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.mocked(api.listarAgentes).mockReset().mockResolvedValue([])
    definirClipboard(vi.fn().mockResolvedValue(undefined))
  })

  afterEach(() => {
    definirClipboard(undefined)
  })

  it('mostra as abas Cursor, Claude Code e Claude Desktop com Cursor ativa', async () => {
    renderizar()

    expect(screen.getByRole('tab', { name: 'Cursor' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tab', { name: 'Claude Code' })).toHaveAttribute('aria-selected', 'false')
    expect(screen.getByRole('tab', { name: 'Claude Desktop' })).toBeInTheDocument()
    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalled())
  })

  it('o trecho do Claude Code traz a URL da instância (window.location.origin)', async () => {
    renderizar()

    fireEvent.click(screen.getByRole('tab', { name: 'Claude Code' }))

    expect(screen.getByTestId('trecho-mcp')).toHaveTextContent(`CONTROLE_ROTINA_API_BASE_URL=${window.location.origin}`)
    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalled())
  })

  it('digitar o caminho do clone atualiza o trecho', async () => {
    renderizar()

    fireEvent.change(screen.getByLabelText(/caminho do clone/i), { target: { value: '/home/ana/controle_rotina' } })

    expect(screen.getByTestId('trecho-mcp')).toHaveTextContent('/home/ana/controle_rotina/mcp/dist/index.js')
    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalled())
  })

  it('o caminho digitado é guardado no localStorage e restaurado na próxima visita', async () => {
    const { unmount } = renderizar()
    fireEvent.change(screen.getByLabelText(/caminho do clone/i), { target: { value: '/home/ana/controle_rotina' } })
    unmount()

    renderizar()

    expect(screen.getByLabelText(/caminho do clone/i)).toHaveValue('/home/ana/controle_rotina')
    expect(Object.values({ ...localStorage })).toContain('/home/ana/controle_rotina')
    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalled())
  })

  it('trocar de aba muda o formato do trecho e mantém o caminho', async () => {
    renderizar()
    fireEvent.change(screen.getByLabelText(/caminho do clone/i), { target: { value: '/home/ana/controle_rotina' } })
    const cursor = screen.getByTestId('trecho-mcp').textContent

    fireEvent.click(screen.getByRole('tab', { name: 'Claude Desktop' }))

    expect(screen.getByText(/claude_desktop_config\.json/)).toBeInTheDocument()
    expect(screen.getByLabelText(/caminho do clone/i)).toHaveValue('/home/ana/controle_rotina')
    expect(screen.getByTestId('trecho-mcp')).toHaveTextContent('/home/ana/controle_rotina/mcp/dist/index.js')
    expect(screen.getByRole('tab', { name: 'Claude Desktop' })).toHaveAttribute('aria-selected', 'true')
    expect(cursor).toBeTruthy()
    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalled())
  })

  it('Copiar: envia o trecho ao clipboard e confirma "Copiado"', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    definirClipboard(writeText)
    renderizar()
    const trecho = screen.getByTestId('trecho-mcp').textContent

    fireEvent.click(screen.getByRole('button', { name: 'Copiar' }))

    expect(await screen.findByRole('button', { name: 'Copiado' })).toBeInTheDocument()
    expect(writeText).toHaveBeenCalledWith(trecho)
  })

  it('clipboard indisponível: avisa e mantém o trecho visível', async () => {
    definirClipboard(undefined)
    renderizar()

    fireEvent.click(screen.getByRole('button', { name: 'Copiar' }))

    expect(await screen.findByText('Não foi possível copiar. Selecione e copie manualmente.')).toBeInTheDocument()
    expect(screen.getByTestId('trecho-mcp')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Copiado' })).not.toBeInTheDocument()
  })

  it('clipboard que rejeita: mesma mensagem de falha', async () => {
    definirClipboard(vi.fn().mockRejectedValue(new Error('negado')))
    renderizar()

    fireEvent.click(screen.getByRole('button', { name: 'Copiar' }))

    expect(await screen.findByText('Não foi possível copiar. Selecione e copie manualmente.')).toBeInTheDocument()
  })

  it('mostra o comando controle-rotina-login', async () => {
    renderizar()

    expect(screen.getByText(/controle-rotina-login/)).toBeInTheDocument()
    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalled())
  })

  it('topo: "2 agentes conectados" com dois agentes', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([AGENTE(1), AGENTE(2)])
    renderizar()

    expect(await screen.findByText('2 agentes conectados')).toBeInTheDocument()
  })

  it('topo: singular com um agente', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([AGENTE(1)])
    renderizar()

    expect(await screen.findByText('1 agente conectado')).toBeInTheDocument()
  })

  it('falha ao listar agentes não esconde as abas nem o trecho', async () => {
    vi.mocked(api.listarAgentes).mockRejectedValue(new Error('Falhou'))
    renderizar()

    await waitFor(() => expect(api.listarAgentes).toHaveBeenCalled())
    expect(screen.getByRole('tab', { name: 'Cursor' })).toBeInTheDocument()
    expect(screen.getByTestId('trecho-mcp')).toBeInTheDocument()
  })
})
