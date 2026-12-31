import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import * as execucaoApi from '../../execucao/api/execucaoApi'
import { SessaoAtivaProvider } from '../../execucao/SessaoAtivaContext'
import { ToastProvider } from '../../feedback/ToastProvider'
import { XpProgressProvider } from '../../xp/XpProgressContext'
import * as habitoApi from '../api/habitoApi'
import type { HabitoDoDia, HabitoResponse, MetricaDia } from '../api/habitoApi'
import { HabitosPage } from './HabitosPage'

vi.mock('../../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))
vi.mock('../../auth/api/meApi', () => ({
  buscarMe: vi.fn().mockResolvedValue({
    id: 'u-1',
    nome: 'Teste',
    email: 't@t.com',
    xpTotal: 0,
    nivel: 1,
    xpNoNivel: 0,
    xpParaProximoNivel: 10,
    resumoEmail: false,
    emailVerificado: true,
  }),
}))
vi.mock('../../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../execucao/api/execucaoApi')>()
  return {
    ...actual,
    listarExecucoes: vi.fn().mockResolvedValue({ planoAprovado: null, itens: [] }),
    buscarSessaoAtiva: vi.fn().mockResolvedValue(null),
    concluirExecucao: vi.fn(),
    abortarExecucao: vi.fn(),
  }
})
vi.mock('../../planner/data', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../planner/data')>()
  return { ...actual, dataHojeIso: () => '2026-11-11' }
})
vi.mock('../api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/habitoApi')>()
  return {
    ...actual,
    listarHabitos: vi.fn(),
    listarHabitosDoDia: vi.fn(),
    lancarMetrica: vi.fn(),
    definirValorMetrica: vi.fn(),
    reordenarHabitos: vi.fn(),
  }
})

const ler: HabitoResponse = {
  id: 'h-ler',
  titulo: 'Ler',
  descricao: null,
  tipo: 'METRICA',
  duracaoMinutos: null,
  unidade: 'páginas',
  metaDiaria: 20,
  diasSemana: ['QUARTA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 3,
  melhorStreak: 5,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

function pagina(content: HabitoResponse[]) {
  return {
    content,
    page: { size: 20, number: 0, totalElements: content.length, totalPages: 1 },
  }
}

function doDia(valor: number, streakAtual = 3): HabitoDoDia {
  return {
    id: 'h-ler',
    titulo: 'Ler',
    tipo: 'METRICA',
    duracaoMinutos: null,
    unidade: 'páginas',
    metaDiaria: 20,
    valor,
    estado: valor >= 20 ? 'COMPLETO' : valor > 0 ? 'PARCIAL' : 'VAZIO',
    superou: valor > 20,
    xpDoDia: valor >= 20 ? 10 : valor > 0 ? 6 : 0,
    horarioPreferencial: null,
    streakAtual,
    cumprido: valor > 0,
    noPlanoAprovado: false,
    execucaoAvulsa: null,
    execucaoNoPlano: null,
  }
}

function metrica(valor: number, streakAtual: number, xpDoDia: number): MetricaDia {
  return {
    habitoId: 'h-ler',
    data: '2026-11-11',
    valor,
    metaDia: 20,
    estado: valor >= 20 ? 'COMPLETO' : valor > 0 ? 'PARCIAL' : 'VAZIO',
    superou: valor > 20,
    xpDoDia,
    xpAnterior: 0,
    streakAtual,
    melhorStreak: streakAtual,
    progresso: { xpTotal: xpDoDia, nivel: 1, xpNoNivel: xpDoDia, xpParaProximoNivel: 100 },
  }
}

function renderLista(path = '/habitos') {
  return render(
    <ToastProvider>
      <XpProgressProvider>
        <MemoryRouter initialEntries={[path]}>
          <SessaoAtivaProvider>
            <Routes>
              <Route path="/habitos" element={<HabitosPage />} />
            </Routes>
          </SessaoAtivaProvider>
        </MemoryRouter>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

describe('HabitosPage: contador de métrica', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.listarHabitos).mockReset().mockResolvedValue(pagina([ler]))
    vi.mocked(habitoApi.listarHabitosDoDia).mockReset().mockResolvedValue([doDia(12)])
    vi.mocked(habitoApi.lancarMetrica).mockReset()
    vi.mocked(habitoApi.definirValorMetrica).mockReset()
    vi.mocked(habitoApi.reordenarHabitos).mockReset().mockResolvedValue(undefined)
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(null)
  })

  it('carrega o do-dia com a data BRT e mostra o contador elegível', async () => {
    renderLista()

    expect(await screen.findByRole('group', { name: 'Progresso de hoje de Ler' })).toBeInTheDocument()
    expect(habitoApi.listarHabitosDoDia).toHaveBeenCalledWith('2026-11-11')
    expect(screen.getByRole('button', { name: /12\/20 páginas/ })).toBeInTheDocument()
    expect(document.querySelectorAll('li li')).toHaveLength(0)
  })

  it('+5 atualiza o card e a sequência após a confirmação', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(metrica(17, 4, 9))
    const user = userEvent.setup()
    renderLista()

    await user.click(await screen.findByRole('button', { name: 'Adicionar 5 a Ler' }))

    expect(habitoApi.lancarMetrica).toHaveBeenCalledWith('h-ler', 5)
    expect(await screen.findByRole('button', { name: /17\/20 páginas/ })).toBeInTheDocument()
    expect(await screen.findByLabelText('Sequência atual 4')).toHaveTextContent('Sequência 4')
    expect(screen.getByText('Parcial')).toBeInTheDocument()
  })

  it('primeiro lançamento mostra Parcial e Sequência 4, sem Feito hoje', async () => {
    vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([doDia(0, 3)])
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(metrica(1, 4, 1))
    const user = userEvent.setup()
    renderLista()

    await user.click(await screen.findByRole('button', { name: 'Adicionar 1 a Ler' }))

    expect(await screen.findByRole('button', { name: /1\/20 páginas/ })).toBeInTheDocument()
    expect(await screen.findByText('Parcial')).toBeInTheDocument()
    expect(await screen.findByLabelText('Sequência atual 4')).toBeInTheDocument()
    expect(screen.queryByText('✓ Feito hoje')).not.toBeInTheDocument()
  })

  it('alvo batido continua editável e +1 mostra Superou +1', async () => {
    vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([doDia(20)])
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(metrica(21, 3, 10))
    const user = userEvent.setup()
    renderLista()

    expect(await screen.findByText('Alvo batido')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Adicionar 1 a Ler' }))

    expect(await screen.findByText('Superou +1')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /21\/20 páginas/ })).toBeInTheDocument()
  })

  it('falha no lançamento reverte valor, selo e sequência', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockRejectedValue(new ApiError(500, 'Erro interno'))
    const user = userEvent.setup()
    renderLista()

    await user.click(await screen.findByRole('button', { name: 'Adicionar 1 a Ler' }))

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /12\/20 páginas/ })).toBeInTheDocument()
    expect(screen.getByText('Parcial')).toBeInTheDocument()
    expect(screen.getByLabelText('Sequência atual 3')).toBeInTheDocument()
  })

  it.each([
    ['500', () => Promise.reject(new ApiError(500, 'falhou'))],
    ['timeout', () => Promise.reject(new Error('Tempo esgotado'))],
    ['HTML do proxy', () => Promise.reject(new SyntaxError('Unexpected token'))],
  ])('falha %s no do-dia mostra aviso, Tentar de novo e —/N', async (_n, falha) => {
    vi.mocked(habitoApi.listarHabitosDoDia).mockImplementation(falha)
    renderLista()

    expect(
      await screen.findByText('Não foi possível carregar o progresso de hoje dos hábitos.'),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
    expect(screen.getByText('—/20 páginas')).toBeInTheDocument()
    expect(screen.queryByText('0/20 páginas')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).toBeDisabled()
  })

  it('Tentar de novo recupera o valor do servidor e some o aviso', async () => {
    vi.mocked(habitoApi.listarHabitosDoDia)
      .mockRejectedValueOnce(new ApiError(500, 'falhou'))
      .mockResolvedValueOnce([doDia(12)])
    const user = userEvent.setup()
    renderLista()

    await user.click(await screen.findByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('button', { name: /12\/20 páginas/ })).toBeInTheDocument()
    expect(
      screen.queryByText('Não foi possível carregar o progresso de hoje dos hábitos.'),
    ).not.toBeInTheDocument()
    expect(screen.getByText('Progresso de hoje carregado.')).toBeInTheDocument()
  })

  it('pausado e fora do dia não mostram contador', async () => {
    vi.mocked(habitoApi.listarHabitos).mockResolvedValue(
      pagina([
        { ...ler, id: 'h-p', titulo: 'Pausado', status: 'PAUSADO' },
        { ...ler, id: 'h-f', titulo: 'Folga', diasSemana: ['DOMINGO'] },
      ]),
    )
    vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([])
    renderLista()

    expect(await screen.findByRole('link', { name: 'Pausado' })).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: /progresso de hoje/i })).not.toBeInTheDocument()
    expect(screen.getByText('Não agendado para hoje')).toBeInTheDocument()
  })

  it('reordena cards com contador pela seta do handle', async () => {
    vi.mocked(habitoApi.listarHabitos).mockResolvedValue(
      pagina([
        { ...ler, id: 'h-a', titulo: 'Alfa', ordem: 0 },
        { ...ler, id: 'h-b', titulo: 'Beta', ordem: 1 },
      ]),
    )
    vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([
      { ...doDia(12), id: 'h-a', titulo: 'Alfa' },
      { ...doDia(4), id: 'h-b', titulo: 'Beta' },
    ])
    const user = userEvent.setup()
    renderLista()

    await screen.findByRole('group', { name: 'Progresso de hoje de Alfa' })
    screen.getByRole('button', { name: 'Reordenar Alfa' }).focus()
    await user.keyboard('{ArrowDown}')

    await waitFor(() => {
      expect(habitoApi.reordenarHabitos).toHaveBeenCalledWith(['h-b', 'h-a'])
    })
  })
})
