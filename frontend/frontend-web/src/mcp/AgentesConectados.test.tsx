import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { AgentesConectados } from './AgentesConectados'
import * as api from './dispositivoApi'

vi.mock('./dispositivoApi')

const AGENTE = { id: 'a1', rotulo: 'Linux, Cursor', criadoEm: '2026-12-21T15:00:00Z', ultimoUsoEm: '2026-12-21T16:00:00Z' }
const OUTRO = { id: 'a2', rotulo: 'macOS, Claude Code', criadoEm: '2026-12-20T15:00:00Z', ultimoUsoEm: null }

describe('AgentesConectados', () => {
  beforeEach(() => {
    vi.mocked(api.listarAgentes).mockReset()
    vi.mocked(api.revogarAgente).mockReset()
  })

  it('lista os agentes com rótulo e botão Revogar', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([AGENTE, OUTRO])
    render(<AgentesConectados />)

    expect(await screen.findByText('Linux, Cursor')).toBeInTheDocument()
    expect(screen.getByText('macOS, Claude Code')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /revogar/i })).toHaveLength(2)
  })

  it('lista vazia: mostra "Nenhum agente conectado"', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([])
    render(<AgentesConectados />)

    expect(await screen.findByText('Nenhum agente conectado')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /revogar/i })).not.toBeInTheDocument()
  })

  it('revogar com confirmação: chama a API e remove o agente da lista', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([AGENTE])
    vi.mocked(api.revogarAgente).mockResolvedValue(undefined)
    render(<AgentesConectados />)

    fireEvent.click(await screen.findByRole('button', { name: /revogar/i }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Revogar' }))

    await waitFor(() => expect(screen.queryByText('Linux, Cursor')).not.toBeInTheDocument())
    expect(api.revogarAgente).toHaveBeenCalledWith('a1')
    expect(await screen.findByText('Nenhum agente conectado')).toBeInTheDocument()
  })

  it('cancelar a revogação: nenhuma chamada e o agente continua', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([AGENTE])
    render(<AgentesConectados />)

    fireEvent.click(await screen.findByRole('button', { name: /revogar/i }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Cancelar' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(api.revogarAgente).not.toHaveBeenCalled()
    expect(screen.getByText('Linux, Cursor')).toBeInTheDocument()
  })

  it.each([404, 500])('revogar com %i: mostra o erro e mantém o agente', async (status) => {
    vi.mocked(api.listarAgentes).mockResolvedValue([AGENTE])
    vi.mocked(api.revogarAgente).mockRejectedValue(new ApiError(status, 'Falha ao revogar o agente.', 'x'))
    render(<AgentesConectados />)

    fireEvent.click(await screen.findByRole('button', { name: /revogar/i }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Revogar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Falha ao revogar o agente.')
    expect(screen.getByText('Linux, Cursor')).toBeInTheDocument()
  })

  it('revogar só remove o agente escolhido', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([AGENTE, OUTRO])
    vi.mocked(api.revogarAgente).mockResolvedValue(undefined)
    render(<AgentesConectados />)

    fireEvent.click((await screen.findAllByRole('button', { name: /revogar/i }))[1])
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Revogar' }))

    await waitFor(() => expect(screen.queryByText('macOS, Claude Code')).not.toBeInTheDocument())
    expect(api.revogarAgente).toHaveBeenCalledWith('a2')
    expect(screen.getByText('Linux, Cursor')).toBeInTheDocument()
  })

  it('falha ao carregar a lista: mostra o erro e nenhum agente', async () => {
    vi.mocked(api.listarAgentes).mockRejectedValue(new ApiError(500, 'Não foi possível carregar os agentes.'))
    render(<AgentesConectados />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os agentes.')
    expect(screen.queryByRole('button', { name: /revogar/i })).not.toBeInTheDocument()
  })

  it('agente nunca usado não quebra a renderização', async () => {
    vi.mocked(api.listarAgentes).mockResolvedValue([OUTRO])
    render(<AgentesConectados />)

    expect(await screen.findByText('macOS, Claude Code')).toBeInTheDocument()
  })
})
