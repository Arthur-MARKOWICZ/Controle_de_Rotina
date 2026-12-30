import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import * as execucaoApi from '../../execucao/api/execucaoApi'
import { SessaoAtivaProvider } from '../../execucao/SessaoAtivaContext'
import { ToastProvider } from '../../feedback/ToastProvider'
import { XpProgressProvider } from '../../xp/XpProgressContext'
import * as habitoApi from '../api/habitoApi'
import { HabitoDrawer } from '../HabitoDrawer'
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
  atualizarMe: vi.fn(),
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
  return {
    ...actual,
    dataHojeIso: () => '2026-11-11',
  }
})

vi.mock('../api/habitoApi', () => ({
  listarHabitos: vi.fn(),
  listarHabitosDoDia: vi.fn(),
  pausarHabito: vi.fn(),
  reativarHabito: vi.fn(),
  excluirHabito: vi.fn(),
  restaurarHabito: vi.fn(),
  criarHabito: vi.fn(),
  buscarHabito: vi.fn(),
  atualizarHabito: vi.fn(),
  iniciarHabitoAvulso: vi.fn(),
  concluirHabitoDireto: vi.fn(),
  reordenarHabitos: vi.fn(),
}))

const pagina = {
  content: [
    {
      id: 'h-correr',
      titulo: 'Correr',
      descricao: null,
      duracaoMinutos: 30,
      diasSemana: ['SEGUNDA', 'QUARTA'] as const,
      horarioPreferencial: '07:00:00',
      status: 'ATIVO' as const,
      streakAtual: 4,
      melhorStreak: 10,
      createdAt: '2026-01-01T10:00:00Z',
      updatedAt: '2026-01-01T10:00:00Z',
      deletedAt: null,
      deletada: false,
    },
  ],
  page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
}

function renderLista(path = '/habitos') {
  return render(
    <ToastProvider>
      <XpProgressProvider>
        <MemoryRouter initialEntries={[path]}>
          <SessaoAtivaProvider>
            <Routes>
              <Route path="/habitos" element={<HabitosPage />}>
                <Route path="nova" element={<HabitoDrawer />} />
                <Route path=":id" element={<HabitoDrawer />} />
              </Route>
            </Routes>
          </SessaoAtivaProvider>
        </MemoryRouter>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

describe('HabitosPage', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.listarHabitos).mockReset()
    vi.mocked(habitoApi.pausarHabito).mockReset()
    vi.mocked(habitoApi.listarHabitosDoDia).mockReset().mockResolvedValue([])
    vi.mocked(habitoApi.reativarHabito).mockReset()
    vi.mocked(habitoApi.excluirHabito).mockReset()
    vi.mocked(habitoApi.iniciarHabitoAvulso).mockReset()
    vi.mocked(habitoApi.concluirHabitoDireto).mockReset()
    vi.mocked(habitoApi.reordenarHabitos).mockReset()
    vi.mocked(habitoApi.reordenarHabitos).mockResolvedValue(undefined)
    vi.mocked(execucaoApi.listarExecucoes).mockReset()
    vi.mocked(execucaoApi.concluirExecucao).mockReset()
    vi.mocked(execucaoApi.abortarExecucao).mockReset()
    vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({ planoAprovado: null, itens: [] })
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(null)
    vi.mocked(habitoApi.listarHabitos).mockResolvedValue({
      ...pagina,
      content: pagina.content.map((h) => ({ ...h, diasSemana: [...h.diasSemana] })),
    })
  })

  it('T1: lista renderiza hábitos e pausar chama API', async () => {
    vi.mocked(habitoApi.pausarHabito).mockResolvedValue({
      ...pagina.content[0],
      diasSemana: [...pagina.content[0].diasSemana],
      status: 'PAUSADO',
    })
    vi.mocked(habitoApi.listarHabitos)
      .mockResolvedValueOnce({
        ...pagina,
        content: pagina.content.map((h) => ({ ...h, diasSemana: [...h.diasSemana] })),
      })
      .mockResolvedValueOnce({ ...pagina, content: [], page: { ...pagina.page, totalElements: 0, totalPages: 0 } })

    const user = userEvent.setup()
    renderLista()

    expect(await screen.findByText('Correr')).toBeInTheDocument()
    expect(habitoApi.listarHabitos).toHaveBeenCalledWith(
      expect.objectContaining({ status: 'ATIVO', page: 0, size: 20 }),
    )

    await user.click(screen.getByRole('button', { name: 'Mais ações de Correr' }))
    await user.click(screen.getByRole('button', { name: /^pausar$/i }))

    await waitFor(() => {
      expect(habitoApi.pausarHabito).toHaveBeenCalledWith('h-correr')
    })
  })

  it('tem o link "Histórico" para /habitos/historico', async () => {
    renderLista()

    expect(await screen.findByRole('link', { name: 'Histórico' })).toHaveAttribute('href', '/habitos/historico')
  })

  it('T5: streak aparece na lista quando a API envia streakAtual', async () => {
    renderLista()

    expect(await screen.findByLabelText('Sequência atual 4')).toHaveTextContent('Sequência 4')
  })

  it('T2: form exige ≥ 1 dia e duração múltipla de 15', async () => {
    const user = userEvent.setup()
    renderLista('/habitos/nova')

    expect(await screen.findByRole('heading', { name: 'Novo hábito' })).toBeInTheDocument()

    await user.type(screen.getByLabelText('Título'), 'Meditar')
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText(/pelo menos um dia/i)).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()

    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    await user.click(screen.getByRole('button', { name: 'Outro' }))
    await user.clear(screen.getByLabelText('Duração (minutos)'))
    await user.type(screen.getByLabelText('Duração (minutos)'), '20')
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText(/múltiplo de 15/i)).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  }, 20_000)

  describe('sessão Iniciar / Concluir', () => {
    beforeEach(() => {
      // Simula o servidor: depois de iniciar "Correr" (e antes de concluir/abortar),
      // GET /execucoes/ativa devolve essa sessão.
      vi.mocked(execucaoApi.buscarSessaoAtiva).mockImplementation(async () => {
        const iniciou = vi.mocked(habitoApi.iniciarHabitoAvulso).mock.calls.length > 0
        const encerrou =
          vi.mocked(execucaoApi.concluirExecucao).mock.calls.length > 0 ||
          vi.mocked(execucaoApi.abortarExecucao).mock.calls.length > 0
        if (!iniciou || encerrou) {
          return null
        }
        return {
          bloco: { id: 'b-1', duracaoMinutos: 30, ordem: 1 },
          tarefaResumo: null,
          habitoResumo: {
            id: 'h-correr',
            titulo: 'Correr',
            horarioPreferencial: '07:00:00',
            streakAtual: 4,
          },
          execucao: {
            id: 'e-1',
            blocoPlanoId: 'b-1',
            status: 'EM_ANDAMENTO',
            iniciadoEm: '2026-11-11T15:00:00Z',
            concluidoEm: null,
            abortadoEm: null,
          },
        }
      })
    })

    it('card ativo do dia oferece Iniciar e Concluir', async () => {
      renderLista()

      expect(await screen.findByRole('button', { name: /iniciar correr/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /concluir correr/i })).toBeInTheDocument()
    })

    it('Iniciar chama a API, confirma a sessão e troca para Finalizar e Pausar', async () => {
      vi.mocked(habitoApi.iniciarHabitoAvulso).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: '2026-11-11T15:00:00Z',
        concluidoEm: null,
        abortadoEm: null,
      })
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: /iniciar correr/i }))

      await waitFor(() => {
        expect(habitoApi.iniciarHabitoAvulso).toHaveBeenCalledWith('h-correr', '2026-11-11')
      })
      expect(await screen.findByText('Sessão iniciada')).toBeInTheDocument()
      const cardCorrer = screen.getByRole('link', { name: 'Correr' }).closest('li')
      expect(cardCorrer).not.toBeNull()
      expect(
        within(cardCorrer as HTMLElement).queryByRole('button', { name: /iniciar correr/i }),
      ).not.toBeInTheDocument()
      expect(
        within(cardCorrer as HTMLElement).queryByRole('button', { name: /concluir correr/i }),
      ).not.toBeInTheDocument()
      expect(
        within(cardCorrer as HTMLElement).getByRole('button', { name: /finalizar correr/i }),
      ).toBeInTheDocument()
      expect(
        within(cardCorrer as HTMLElement).getByRole('button', { name: /pausar sessão de correr/i }),
      ).toBeInTheDocument()
    })

    it('Finalizar conclui a execução em andamento e volta Iniciar/Concluir', async () => {
      vi.mocked(habitoApi.iniciarHabitoAvulso).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: '2026-11-11T15:00:00Z',
        concluidoEm: null,
        abortadoEm: null,
      })
      vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'CONCLUIDO',
        iniciadoEm: '2026-11-11T15:00:00Z',
        concluidoEm: '2026-11-11T15:20:00Z',
        abortadoEm: null,
        xp: {
          ganhoNesteRequest: 10,
          eventos: [{ tipo: 'BLOCO_CONCLUIDO', quantidade: 10 }],
          progresso: { xpTotal: 10, nivel: 1, xpNoNivel: 10, xpParaProximoNivel: 100 },
        },
      })
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: /iniciar correr/i }))
      await user.click(await screen.findByRole('button', { name: /finalizar correr/i }))

      await waitFor(() => {
        expect(execucaoApi.concluirExecucao).toHaveBeenCalledWith('e-1')
      })
      expect(await screen.findByText('+10 XP')).toBeInTheDocument()
      expect(await screen.findByRole('button', { name: /iniciar correr/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /concluir correr/i })).toBeInTheDocument()
    })

    it('Pausar aborta a sessão e volta Iniciar/Concluir', async () => {
      vi.mocked(habitoApi.iniciarHabitoAvulso).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: '2026-11-11T15:00:00Z',
        concluidoEm: null,
        abortadoEm: null,
      })
      vi.mocked(execucaoApi.abortarExecucao).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'ABORTADO',
        iniciadoEm: '2026-11-11T15:00:00Z',
        concluidoEm: null,
        abortadoEm: '2026-11-11T15:05:00Z',
      })
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: /iniciar correr/i }))
      await user.click(await screen.findByRole('button', { name: /pausar sessão de correr/i }))

      await waitFor(() => {
        expect(execucaoApi.abortarExecucao).toHaveBeenCalledWith('e-1')
      })
      expect(await screen.findByRole('button', { name: /iniciar correr/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /concluir correr/i })).toBeInTheDocument()
    })

    it('sessão já em andamento no dia mostra Finalizar e Pausar', async () => {
      vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue(
          {
            bloco: { id: 'b-1', duracaoMinutos: 30, ordem: 1 },
            tarefaResumo: null,
            habitoResumo: {
              id: 'h-correr',
              titulo: 'Correr',
              horarioPreferencial: '07:00:00',
              streakAtual: 4,
            },
            execucao: {
              id: 'e-1',
              blocoPlanoId: 'b-1',
              status: 'EM_ANDAMENTO',
              iniciadoEm: '2026-11-11T15:00:00Z',
              concluidoEm: null,
              abortadoEm: null,
            },
          },
      )
      renderLista()

      expect(await screen.findByRole('button', { name: /finalizar correr/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /pausar sessão de correr/i })).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /iniciar correr/i })).not.toBeInTheDocument()
    })

    it('Concluir chama a API e mostra o XP ganho', async () => {
      vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'CONCLUIDO',
        iniciadoEm: null,
        concluidoEm: '2026-11-11T15:20:00Z',
        abortadoEm: null,
        xp: {
          ganhoNesteRequest: 10,
          eventos: [{ tipo: 'BLOCO_CONCLUIDO', quantidade: 10 }],
          progresso: { xpTotal: 10, nivel: 1, xpNoNivel: 10, xpParaProximoNivel: 100 },
        },
      })
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: /concluir correr/i }))
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      await waitFor(() => {
        expect(habitoApi.concluirHabitoDireto).toHaveBeenCalledWith('h-correr', '2026-11-11', 30)
      })
      expect(await screen.findByText('+10 XP')).toBeInTheDocument()
    })

    it('excluir outro hábito mantém Finalizar e Pausar na sessão ativa', async () => {
      const correr = {
        ...pagina.content[0],
        diasSemana: [...pagina.content[0].diasSemana],
      }
      const meditar = {
        ...pagina.content[0],
        id: 'h-meditar',
        titulo: 'Meditar',
        diasSemana: ['QUARTA'] as const,
      }
      vi.mocked(habitoApi.listarHabitos)
        .mockResolvedValueOnce({
          ...pagina,
          page: { size: 20, number: 0, totalElements: 2, totalPages: 1 },
          content: [correr, { ...meditar, diasSemana: [...meditar.diasSemana] }],
        })
        .mockImplementation(
          () =>
            new Promise((resolve) => {
              setTimeout(() => {
                resolve({
                  ...pagina,
                  content: [correr],
                })
              }, 30)
            }),
        )
      vi.mocked(habitoApi.iniciarHabitoAvulso).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: '2026-11-11T15:00:00Z',
        concluidoEm: null,
        abortadoEm: null,
      })
      vi.mocked(habitoApi.excluirHabito).mockResolvedValue()
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: /iniciar correr/i }))
      expect(await screen.findByRole('button', { name: /finalizar correr/i })).toBeInTheDocument()

      const cardMeditar = screen.getByRole('link', { name: 'Meditar' }).closest('li')
      expect(cardMeditar).not.toBeNull()
      await user.click(
        within(cardMeditar as HTMLElement).getByRole('button', { name: 'Mais ações de Meditar' }),
      )
      await user.click(within(cardMeditar as HTMLElement).getByRole('button', { name: /^excluir$/i }))
      const dialog = await screen.findByRole('dialog')
      await user.click(within(dialog).getByRole('button', { name: /^excluir$/i }))

      await waitFor(() => {
        expect(habitoApi.excluirHabito).toHaveBeenCalledWith('h-meditar')
      })
      expect(await screen.findByRole('link', { name: 'Correr' })).toBeInTheDocument()
      await waitFor(() => {
        expect(screen.queryByRole('link', { name: 'Meditar' })).not.toBeInTheDocument()
      })
      expect(screen.getByRole('button', { name: /finalizar correr/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /pausar sessão de correr/i })).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /iniciar correr/i })).not.toBeInTheDocument()
    })

    it('não oferece sessão em hábito pausado, excluído ou fora do dia', async () => {
      vi.mocked(habitoApi.listarHabitos).mockResolvedValue({
        ...pagina,
        page: { size: 20, number: 0, totalElements: 3, totalPages: 1 },
        content: [
          {
            ...pagina.content[0],
            id: 'h-pausado',
            titulo: 'Pausado',
            diasSemana: ['QUARTA'],
            status: 'PAUSADO',
          },
          {
            ...pagina.content[0],
            id: 'h-excluido',
            titulo: 'Excluído',
            diasSemana: ['QUARTA'],
            deletada: true,
            deletedAt: '2026-11-10T10:00:00Z',
          },
          {
            ...pagina.content[0],
            id: 'h-domingo',
            titulo: 'Só domingo',
            diasSemana: ['DOMINGO'],
          },
        ],
      })
      renderLista()

      expect(await screen.findByRole('link', { name: 'Pausado' })).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /iniciar pausado/i })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /iniciar excluído/i })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /iniciar só domingo/i })).not.toBeInTheDocument()
    })
  })

  describe('menu do card: falhas e confirmação', () => {
    it('falha 409 ao pausar mostra o erro e o card permanece ativo', async () => {
      vi.mocked(habitoApi.pausarHabito).mockRejectedValue(new ApiError(409, 'Hábito em sessão'))
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: 'Mais ações de Correr' }))
      await user.click(screen.getByRole('button', { name: /^pausar$/i }))

      expect(await screen.findByText('Hábito em sessão')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /iniciar correr/i })).toBeInTheDocument()
      expect(habitoApi.listarHabitos).toHaveBeenCalledTimes(1)
    })

    it('falha 500 ao excluir mostra o erro e o card permanece', async () => {
      vi.mocked(habitoApi.excluirHabito).mockRejectedValue(new ApiError(500, 'Falha ao excluir'))
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: 'Mais ações de Correr' }))
      await user.click(screen.getByRole('button', { name: /^excluir$/i }))
      const dialog = await screen.findByRole('dialog')
      await user.click(within(dialog).getByRole('button', { name: /^excluir$/i }))

      expect(await screen.findByText('Falha ao excluir')).toBeInTheDocument()
      expect(screen.getByRole('link', { name: 'Correr' })).toBeInTheDocument()
    })

    it('cancelar a confirmação de Excluir não chama a API', async () => {
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: 'Mais ações de Correr' }))
      await user.click(screen.getByRole('button', { name: /^excluir$/i }))
      const dialog = await screen.findByRole('dialog')
      await user.click(within(dialog).getByRole('button', { name: /cancelar/i }))

      expect(habitoApi.excluirHabito).not.toHaveBeenCalled()
      expect(screen.getByRole('link', { name: 'Correr' })).toBeInTheDocument()
    })
  })

  describe('selo Feito hoje', () => {
    const doDia = (cumprido: boolean) => ({
      id: 'h-correr',
      titulo: 'Correr',
      duracaoMinutos: 30,
      horarioPreferencial: null,
      streakAtual: 4,
      cumprido,
      noPlanoAprovado: false,
    })

    it('mostra o selo e esconde Iniciar/Concluir quando a lista do dia marca cumprido', async () => {
      vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([doDia(true)] as never)
      renderLista()

      expect(await screen.findByText('✓ Feito hoje')).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /iniciar correr/i })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /concluir correr/i })).not.toBeInTheDocument()
      expect(screen.getByRole('link', { name: /editar/i })).toBeInTheDocument()
    })

    it('hábito agendado mas não cumprido ou fora do dia fica sem selo', async () => {
      vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([doDia(false)] as never)
      renderLista()

      expect(await screen.findByRole('button', { name: /iniciar correr/i })).toBeInTheDocument()
      expect(screen.queryByText(/feito hoje/i)).not.toBeInTheDocument()
    })

    it('lista do dia vazia não mostra selo', async () => {
      renderLista()

      await screen.findByRole('link', { name: 'Correr' })
      expect(screen.queryByText(/feito hoje/i)).not.toBeInTheDocument()
    })

    it.each([
      ['500', () => Promise.reject(new ApiError(500, 'Não foi possível carregar os hábitos do dia.'))],
      [
        'HTML do proxy',
        () => Promise.reject(new SyntaxError('Unexpected token \'<\', "<!doctype"')),
      ],
      ['JSON inválido', () => Promise.reject(new SyntaxError('JSON inválido'))],
    ])('falha %s na lista do dia mantém cards de tempo normais e avisa o progresso', async (_nome, falha) => {
      vi.mocked(habitoApi.listarHabitosDoDia).mockImplementation(falha)
      renderLista()

      expect(await screen.findByRole('button', { name: /iniciar correr/i })).toBeInTheDocument()
      expect(screen.queryByText(/feito hoje/i)).not.toBeInTheDocument()
      expect(
        screen.getByText('Não foi possível carregar o progresso de hoje dos hábitos.'),
      ).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /concluir correr/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
      expect(screen.getByText('1 hábito')).toBeInTheDocument()
      expect(screen.getAllByRole('link', { name: 'Correr' })).toHaveLength(1)
      expect(habitoApi.listarHabitos).toHaveBeenCalledTimes(1)
    })

    it('concluir pelo card: após o refetch aparece o selo e somem Iniciar/Concluir', async () => {
      vi.mocked(habitoApi.listarHabitosDoDia)
        .mockResolvedValueOnce([doDia(false)] as never)
        .mockResolvedValue([doDia(true)] as never)
      vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'CONCLUIDO',
        iniciadoEm: null,
        concluidoEm: '2026-11-11T15:20:00Z',
        abortadoEm: null,
      })
      const user = userEvent.setup()
      renderLista()

      await user.click(await screen.findByRole('button', { name: /concluir correr/i }))
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      expect(await screen.findByText('✓ Feito hoje')).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /iniciar correr/i })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /concluir correr/i })).not.toBeInTheDocument()
    })

    it('reordena com o novo card (selo + menu) pela seta do handle', async () => {
      vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([
        { ...doDia(true), id: 'h-a', titulo: 'Alfa' },
      ] as never)
      vi.mocked(habitoApi.listarHabitos).mockResolvedValue({
        ...pagina,
        page: { size: 20, number: 0, totalElements: 2, totalPages: 1 },
        content: [
          { ...pagina.content[0], id: 'h-a', titulo: 'Alfa', ordem: 0, diasSemana: ['QUARTA'] },
          { ...pagina.content[0], id: 'h-b', titulo: 'Beta', ordem: 1, diasSemana: ['TERCA'] },
        ],
      })
      const user = userEvent.setup()
      renderLista()

      expect(await screen.findByText('✓ Feito hoje')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Mais ações de Alfa' })).toBeInTheDocument()
      screen.getByRole('button', { name: 'Reordenar Alfa' }).focus()
      await user.keyboard('{ArrowDown}')

      await waitFor(() => {
        expect(habitoApi.reordenarHabitos).toHaveBeenCalledWith(['h-b', 'h-a'])
      })
    })
  })

  it('reordena hábitos com seta no handle', async () => {
    vi.mocked(habitoApi.listarHabitos).mockResolvedValue({
      ...pagina,
      page: { size: 20, number: 0, totalElements: 2, totalPages: 1 },
      content: [
        { ...pagina.content[0], id: 'h-a', titulo: 'Alfa', ordem: 0, diasSemana: ['SEGUNDA'] },
        { ...pagina.content[0], id: 'h-b', titulo: 'Beta', ordem: 1, diasSemana: ['TERCA'] },
      ],
    })
    const user = userEvent.setup()
    renderLista()

    await screen.findByText('Alfa')
    const handle = screen.getByRole('button', { name: 'Reordenar Alfa' })
    handle.focus()
    await user.keyboard('{ArrowDown}')

    await waitFor(() => {
      expect(habitoApi.reordenarHabitos).toHaveBeenCalledWith(['h-b', 'h-a'])
    })
  })
})
