import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import * as habitoApi from '../api/habitoApi'
import type { HabitoPanorama } from '../api/habitoApi'
import { HabitosHistoricoPage } from './HabitosHistoricoPage'

vi.mock('../api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/habitoApi')>()
  return { ...actual, buscarPanoramaHabitos: vi.fn() }
})

function item(p: Partial<HabitoPanorama> & Pick<HabitoPanorama, 'id' | 'titulo' | 'classificacao'>): HabitoPanorama {
  return {
    tipo: 'TEMPO',
    aderencia14d: 80,
    aderenciaAnterior14d: null,
    streakAtual: 1,
    melhorStreak: 3,
    diasSemCumprimento: 0,
    ...p,
  }
}

const tres: HabitoPanorama[] = [
  item({ id: 'p', titulo: 'Meditar', classificacao: 'PARADO', aderencia14d: 33, diasSemCumprimento: 9 }),
  item({ id: 'a', titulo: 'Ler', classificacao: 'ATENCAO', aderencia14d: 60, aderenciaAnterior14d: 78 }),
  item({ id: 'e1', titulo: 'Correr', classificacao: 'EM_DIA', aderencia14d: 100 }),
  item({ id: 'e2', titulo: 'Água', classificacao: 'EM_DIA', aderencia14d: null }),
]

function Url() {
  const l = useLocation()
  return <p data-testid="url">{l.pathname}</p>
}

function renderPagina() {
  return render(
    <MemoryRouter initialEntries={['/habitos/historico']}>
      <Routes>
        <Route path="/habitos/historico" element={<HabitosHistoricoPage />} />
        <Route path="/habitos/nova" element={<Url />} />
        <Route path="/habitos/:id" element={<Url />} />
        <Route path="/habitos" element={<Url />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('HabitosHistoricoPage', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockReset()
  })

  it('mostra totais e linhas na ordem de risco com a explicação em texto', async () => {
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockResolvedValue(tres)
    renderPagina()

    const totais = await screen.findByRole('list', { name: 'Totais' })
    expect(within(totais).getByText('Em dia').closest('li')).toHaveTextContent('2 Em dia')
    expect(within(totais).getByText('Atenção').closest('li')).toHaveTextContent('1 Atenção')
    expect(within(totais).getByText('Parado').closest('li')).toHaveTextContent('1 Parado')

    const linhas = screen.getAllByRole('listitem').filter((li) => li.querySelector('a'))
    expect(linhas.map((li) => li.querySelector('p')?.textContent)).toEqual(['Meditar', 'Ler', 'Correr', 'Água'])
    expect(linhas[0]).toHaveTextContent('Parado há 9 dias · aderência 33%')
    expect(linhas[1]).toHaveTextContent('Atenção · aderência caiu de 78% para 60%')
    expect(linhas[2]).toHaveTextContent('Em dia · aderência 100%')
    expect(linhas[3]).toHaveTextContent('Em dia · sem dias previstos ainda')
  })

  it('atenção por aderência baixa explica pelo percentual', async () => {
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockResolvedValue([
      item({ id: 'a', titulo: 'Ler', classificacao: 'ATENCAO', aderencia14d: 40, aderenciaAnterior14d: 45 }),
    ])
    renderPagina()

    expect(await screen.findByText('Atenção · aderência 40%')).toBeInTheDocument()
  })

  it('"Ver" abre a página do hábito', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockResolvedValue(tres)
    renderPagina()

    await user.click(await screen.findByRole('link', { name: 'Ver Meditar' }))

    expect(screen.getByTestId('url')).toHaveTextContent('/habitos/p')
  })

  it('sem hábitos ativos mostra o estado vazio com criar hábito e nenhum total', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockResolvedValue([])
    renderPagina()

    expect(await screen.findByText('Nenhum hábito ativo para acompanhar.')).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Totais' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Criar hábito' }))
    expect(screen.getByTestId('url')).toHaveTextContent('/habitos/nova')
  })

  it('mostra carregamento antes da resposta', () => {
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockReturnValue(new Promise(() => {}))
    renderPagina()

    expect(screen.queryByRole('list', { name: 'Totais' })).not.toBeInTheDocument()
    expect(screen.queryByText('Nenhum hábito ativo para acompanhar.')).not.toBeInTheDocument()
  })

  it('500 mostra o erro e "Tentar de novo" refaz a consulta sem dados antigos', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockRejectedValueOnce(new ApiError(500, 'x'))
    renderPagina()

    expect(await screen.findByText('Não foi possível carregar o histórico dos hábitos.')).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Totais' })).not.toBeInTheDocument()

    vi.mocked(habitoApi.buscarPanoramaHabitos).mockResolvedValue(tres)
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('list', { name: 'Totais' })).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar o histórico dos hábitos.')).not.toBeInTheDocument()
  })

  it('resposta inválida do proxy (HTML) mostra a mensagem padrão sem quebrar', async () => {
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockRejectedValue(new SyntaxError("Unexpected token '<'"))
    renderPagina()

    expect(await screen.findByText('Não foi possível carregar o histórico dos hábitos.')).toBeInTheDocument()
  })

  it('cada linha tem o rótulo em texto e "Ver" recebe foco por Tab, na ordem visual', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.buscarPanoramaHabitos).mockResolvedValue(tres)
    renderPagina()
    await screen.findByRole('list', { name: 'Totais' })

    for (const nome of ['Ver Meditar', 'Ver Ler', 'Ver Correr', 'Ver Água']) {
      await user.tab()
      // pode haver controles antes (cabeçalho): avança até o link esperado
      while (document.activeElement?.getAttribute('aria-label') !== nome) {
        await user.tab()
      }
      expect(screen.getByRole('link', { name: nome })).toHaveFocus()
    }
  })
})
