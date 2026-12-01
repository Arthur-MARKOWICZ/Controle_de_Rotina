import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as habitoApi from './api/habitoApi'
import type { HabitoMetricaHistoricoDia } from './api/habitoApi'
import { HabitoMetricaHistoricoSecao } from './HabitoMetricaHistoricoSecao'

vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return { ...actual, buscarHistoricoMetrica: vi.fn() }
})

function dia(parcial: Partial<HabitoMetricaHistoricoDia>): HabitoMetricaHistoricoDia {
  return {
    data: '2026-11-11',
    valor: 20,
    metaDia: 20,
    estado: 'COMPLETO',
    superou: false,
    xp: 10,
    ...parcial,
  }
}

describe('HabitoMetricaHistoricoSecao', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.buscarHistoricoMetrica).mockReset()
  })

  it('lista superou antes de parcial, na ordem recebida', async () => {
    vi.mocked(habitoApi.buscarHistoricoMetrica).mockResolvedValue([
      dia({ data: '2026-11-11', valor: 25, superou: true }),
      dia({ data: '2026-11-09', valor: 12, estado: 'PARCIAL', xp: 6 }),
    ])

    render(<HabitoMetricaHistoricoSecao habitoId="h-1" unidade="págs" />)

    const itens = await screen.findAllByRole('listitem')
    expect(itens).toHaveLength(2)
    expect(within(itens[0]).getByText('25/20 págs')).toBeInTheDocument()
    expect(within(itens[0]).getByText(/Superou \+5/)).toBeInTheDocument()
    expect(within(itens[1]).getByText('12/20 págs')).toBeInTheDocument()
    expect(within(itens[1]).getByText(/Parcial · \+6 XP/)).toBeInTheDocument()
    expect(habitoApi.buscarHistoricoMetrica).toHaveBeenCalledWith('h-1')
  })

  it('mostra meta batida sem "superou"', async () => {
    vi.mocked(habitoApi.buscarHistoricoMetrica).mockResolvedValue([dia({})])

    render(<HabitoMetricaHistoricoSecao habitoId="h-1" />)

    expect(await screen.findByText(/Meta batida · \+10 XP/)).toBeInTheDocument()
  })

  it('mostra estado vazio', async () => {
    vi.mocked(habitoApi.buscarHistoricoMetrica).mockResolvedValue([])

    render(<HabitoMetricaHistoricoSecao habitoId="h-1" />)

    expect(await screen.findByText('Nenhum registro ainda.')).toBeInTheDocument()
    expect(screen.queryByRole('listitem')).not.toBeInTheDocument()
  })

  it('mostra erro 500 e recarrega com "Tentar de novo"', async () => {
    vi.mocked(habitoApi.buscarHistoricoMetrica)
      .mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
      .mockResolvedValueOnce([dia({})])
    const user = userEvent.setup()

    render(<HabitoMetricaHistoricoSecao habitoId="h-1" />)

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /tentar de novo/i }))
    expect(await screen.findByText(/Meta batida/)).toBeInTheDocument()
    expect(habitoApi.buscarHistoricoMetrica).toHaveBeenCalledTimes(2)
  })

  it('mostra o erro 404 do servidor', async () => {
    vi.mocked(habitoApi.buscarHistoricoMetrica).mockRejectedValue(
      new ApiError(404, 'Hábito não encontrado'),
    )

    render(<HabitoMetricaHistoricoSecao habitoId="h-x" />)

    expect(await screen.findByText('Hábito não encontrado')).toBeInTheDocument()
  })

  it('mostra o erro quando o proxy devolve HTML', async () => {
    vi.mocked(habitoApi.buscarHistoricoMetrica).mockRejectedValue(
      new ApiError(200, 'Resposta HTML da SPA em vez de JSON'),
    )

    render(<HabitoMetricaHistoricoSecao habitoId="h-1" />)

    expect(await screen.findByText(/Resposta HTML da SPA/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /tentar de novo/i })).toBeInTheDocument()
  })
})
