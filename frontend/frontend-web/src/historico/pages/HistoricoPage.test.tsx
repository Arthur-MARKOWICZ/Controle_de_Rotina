import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { adicionarDiasIso } from '../../capacidade/semana'
import * as execucaoApi from '../../execucao/api/execucaoApi'
import * as marcoApi from '../../marco/api/marcoApi'
import * as historicoApi from '../api/historicoApi'
import { HistoricoPage } from './HistoricoPage'

vi.mock('../api/historicoApi', () => ({
  consultarHistoricoDia: vi.fn(),
  consultarHistoricoSemana: vi.fn(),
  consultarSemanaPorDia: vi.fn(),
  consultarCalibracao: vi.fn(),
}))

vi.mock('../../marco/api/marcoApi', () => ({
  listarMarcos: vi.fn(),
  consultarSemanasCumpridas: vi.fn(),
}))

vi.mock('../../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../execucao/api/execucaoApi')>()
  return { ...actual, listarExecucoes: vi.fn() }
})

const calibracao = {
  janela: { inicio: '2026-07-30', fim: '2026-10-27' },
  minimoAmostras: 5,
  geral: { amostras: 9, suficiente: true, razao: 1.4, desvioMedioMinutos: 12 },
  porTag: [],
  porProjeto: [],
}

const resumoDia = {
  periodo: { escopo: 'DIA' as const, inicio: '2026-10-27', fim: '2026-10-27' },
  tarefasFinalizadas: 4,
  blocosConcluidos: 6,
  minutosTrabalhados: 220,
  xpGanho: 280,
}

const resumoSemana = {
  periodo: { escopo: 'SEMANA' as const, inicio: '2026-10-26', fim: '2026-11-01' },
  tarefasFinalizadas: 18,
  blocosConcluidos: 24,
  minutosTrabalhados: 1270,
  xpGanho: 1120,
}

const resumoSemanaAnterior = {
  periodo: { escopo: 'SEMANA' as const, inicio: '2026-10-19', fim: '2026-10-25' },
  tarefasFinalizadas: 10,
  blocosConcluidos: 20,
  minutosTrabalhados: 1000,
  xpGanho: 1000,
}

const resumoVazio = {
  periodo: { escopo: 'DIA' as const, inicio: '2026-10-20', fim: '2026-10-20' },
  tarefasFinalizadas: 0,
  blocosConcluidos: 0,
  minutosTrabalhados: 0,
  xpGanho: 0,
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/historico']}>
      <Routes>
        <Route path="/historico" element={<HistoricoPage />} />
        <Route path="/plano" element={<div>Plano</div>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('HistoricoPage (T4)', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.setSystemTime(new Date(2026, 9, 27, 12, 0, 0))
    window.localStorage.clear()
    vi.mocked(historicoApi.consultarHistoricoDia).mockReset()
    vi.mocked(historicoApi.consultarHistoricoSemana).mockReset()
    vi.mocked(historicoApi.consultarSemanaPorDia).mockReset()
    vi.mocked(execucaoApi.listarExecucoes).mockReset()
    vi.mocked(marcoApi.listarMarcos).mockReset().mockResolvedValue([])
    vi.mocked(marcoApi.consultarSemanasCumpridas).mockReset().mockResolvedValue({ total: 0, semanas: [] })
    vi.mocked(historicoApi.consultarSemanaPorDia).mockImplementation(async (inicio) =>
      Array.from({ length: 7 }, (_, i) => ({
        ...resumoVazio,
        periodo: { escopo: 'DIA' as const, inicio: adicionarDiasIso(inicio, i), fim: adicionarDiasIso(inicio, i) },
        xpGanho: 40,
        blocosConcluidos: i === 1 ? 2 : 0,
      })),
    )
    vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
      planoAprovado: null,
      itens: [
        {
          bloco: { id: 'b-1', duracaoMinutos: 50, ordem: 1 },
          tarefaResumo: { id: 't-1', titulo: 'Escrever capítulo', prioridade: 'ALTA', status: 'EM_PROGRESSO', duracaoMinutos: 50 },
          execucao: { id: 'e-1', blocoPlanoId: 'b-1', status: 'CONCLUIDO', iniciadoEm: null, concluidoEm: '2026-10-27T15:30:00Z', abortadoEm: null },
        },
        {
          bloco: { id: 'b-2', duracaoMinutos: 30, ordem: 2 },
          tarefaResumo: { id: 't-2', titulo: 'Bloco abortado', prioridade: 'MEDIA', status: 'PENDENTE', duracaoMinutos: 30 },
          execucao: { id: 'e-2', blocoPlanoId: 'b-2', status: 'ABORTADO', iniciadoEm: null, concluidoEm: null, abortadoEm: null },
        },
      ],
    })
    vi.mocked(historicoApi.consultarCalibracao).mockReset()
    vi.mocked(historicoApi.consultarCalibracao).mockResolvedValue(calibracao)
    vi.mocked(historicoApi.consultarHistoricoDia).mockImplementation(async (data) => {
      if (data === '2026-10-27') {
        return resumoDia
      }
      return { ...resumoVazio, periodo: { escopo: 'DIA', inicio: data ?? '', fim: data ?? '' }, xpGanho: 40 }
    })
    vi.mocked(historicoApi.consultarHistoricoSemana).mockImplementation(async (semanaInicio) => {
      if (semanaInicio === '2026-10-19') {
        return resumoSemanaAnterior
      }
      return resumoSemana
    })
  })

  it('renderiza Esta semana por padrão e Hoje na visão Dia, a partir da API', async () => {
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Esta semana' })).toBeInTheDocument()
    expect(screen.getByText('+1120 XP')).toBeInTheDocument()
    expect(historicoApi.consultarHistoricoSemana).toHaveBeenCalledWith('2026-10-26')
    expect(historicoApi.consultarHistoricoSemana).toHaveBeenCalledWith('2026-10-19')

    await user.click(screen.getByRole('radio', { name: 'Dia' }))

    expect(await screen.findByRole('heading', { name: 'Hoje' })).toBeInTheDocument()
    expect(screen.getByText('3h40')).toBeInTheDocument()
    expect(screen.getByText('+280 XP')).toBeInTheDocument()
    expect(historicoApi.consultarHistoricoDia).toHaveBeenCalledWith('2026-10-27')
    expect(historicoApi.consultarHistoricoDia).toHaveBeenCalledWith('2026-10-26')
  })

  it('mostra comparação vs semana passada com seta e sinal nas métricas da semana', async () => {
    renderPage()

    // XP: 1120 vs 1000 = +12%
    const variacao = await screen.findByText('+12%')
    expect(variacao).toHaveClass('historico-variacao--alta')
    expect(variacao.querySelector('svg')).not.toBeNull()
  })

  it('T3: variação negativa mostra seta para baixo e texto com sinal', async () => {
    vi.mocked(historicoApi.consultarHistoricoSemana).mockImplementation(async (semanaInicio) => {
      if (semanaInicio === '2026-10-19') {
        return resumoSemanaAnterior
      }
      return { ...resumoSemana, xpGanho: 800 }
    })
    renderPage()

    const variacao = await screen.findByText('-20%')
    expect(variacao).toHaveClass('historico-variacao--queda')
    expect(variacao).not.toHaveClass('historico-variacao--alta')
    expect(variacao.querySelector('svg')).not.toBeNull()
  })

  it('navega dia e semana com query correta', async () => {
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    renderPage()

    await screen.findByRole('heading', { name: 'Esta semana' })
    await user.click(screen.getByRole('button', { name: /semana anterior/i }))
    await waitFor(() => {
      expect(historicoApi.consultarHistoricoSemana).toHaveBeenCalledWith('2026-10-12')
    })
    expect(await screen.findByRole('heading', { name: 'Semana passada' })).toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: 'Dia' }))
    await screen.findByRole('heading', { name: 'Hoje' })
    expect(screen.getByRole('button', { name: /próximo dia/i })).toBeDisabled()

    await user.click(screen.getByRole('button', { name: /dia anterior/i }))
    await waitFor(() => {
      expect(historicoApi.consultarHistoricoDia).toHaveBeenCalledWith('2026-10-25')
    })
    expect(await screen.findByRole('heading', { name: 'Ontem' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Hoje' }))
    expect(await screen.findByRole('heading', { name: 'Hoje' })).toBeInTheDocument()
  })

  it('exibe gráfico com alternativa textual e empty motivacional', async () => {
    vi.mocked(historicoApi.consultarHistoricoDia).mockResolvedValue(resumoVazio)
    vi.mocked(historicoApi.consultarHistoricoSemana).mockResolvedValue({
      ...resumoVazio,
      periodo: { escopo: 'SEMANA', inicio: '2026-10-26', fim: '2026-11-01' },
    })

    renderPage()

    await waitFor(() => {
      expect(screen.getByRole('table', { name: /xp por dia da semana/i })).toBeInTheDocument()
    })

    const empties = screen.getAllByText(/ainda sem atividade neste período/i)
    expect(empties.length).toBeGreaterThanOrEqual(1)
    const link = within(empties[0].closest('p') as HTMLElement).getByRole('link', {
      name: /ver o plano/i,
    })
    expect(link).toHaveAttribute('href', '/plano')
  })

  it('mostra o cartão de calibração nas visões Semana e Dia', async () => {
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Seu ritmo real' })).toBeInTheDocument()
    expect(await screen.findByText('Você costuma levar 1,4× o estimado')).toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: 'Dia' }))
    await screen.findByRole('heading', { name: 'Hoje' })
    expect(screen.getByText('Você costuma levar 1,4× o estimado')).toBeInTheDocument()
  })

  it('não consulta a calibração de novo ao navegar de período', async () => {
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    renderPage()

    await screen.findByText('Você costuma levar 1,4× o estimado')
    await user.click(screen.getByRole('button', { name: /semana anterior/i }))
    await screen.findByRole('heading', { name: 'Semana passada' })
    await user.click(screen.getByRole('radio', { name: 'Dia' }))
    await screen.findByRole('heading', { name: 'Hoje' })

    expect(historicoApi.consultarCalibracao).toHaveBeenCalledTimes(1)
  })

  it('erro da calibração não esconde os indicadores do período', async () => {
    vi.mocked(historicoApi.consultarCalibracao).mockRejectedValue(new Error('Falha 500.'))
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Falha 500.')
    expect(await screen.findByRole('heading', { name: 'Esta semana' })).toBeInTheDocument()
    expect(screen.getByText('+1120 XP')).toBeInTheDocument()
  })

  it('erro do período não esconde o cartão de calibração', async () => {
    vi.mocked(historicoApi.consultarHistoricoSemana).mockRejectedValue(new Error('Histórico fora.'))
    renderPage()

    expect(await screen.findByText('Histórico fora.')).toBeInTheDocument()
    expect(await screen.findByText('Você costuma levar 1,4× o estimado')).toBeInTheDocument()
  })

  describe('formato Resumo / Tabela e estados (#200)', () => {
    it('Resumo é o padrão e a escolha de Tabela é lembrada entre visitas', async () => {
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      const { unmount } = renderPage()
      expect(await screen.findByRole('radio', { name: 'Resumo' })).toHaveAttribute('aria-checked', 'true')

      await user.click(screen.getByRole('radio', { name: 'Tabela' }))
      expect(window.localStorage.getItem('historico.formato')).toBe('tabela')
      unmount()
      renderPage()

      expect(await screen.findByRole('radio', { name: 'Tabela' })).toHaveAttribute('aria-checked', 'true')
      expect(await screen.findByRole('table')).toBeInTheDocument()
    })

    it('Resumo diz a referência uma única vez e cada métrica mostra só o chip', async () => {
      renderPage()

      await screen.findByRole('heading', { name: 'Esta semana' })
      expect(screen.getAllByText('comparado à semana passada')).toHaveLength(1)
      expect(screen.queryByText(/vs semana passada/)).not.toBeInTheDocument()
      expect(screen.getByText('+12%')).toHaveClass('historico-variacao')
    })

    it('Tabela semanal mostra 7 linhas, total e variação usando a série já carregada', async () => {
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByRole('heading', { name: 'Esta semana' })
      vi.mocked(historicoApi.consultarHistoricoDia).mockClear()
      vi.mocked(historicoApi.consultarHistoricoSemana).mockClear()
      vi.mocked(historicoApi.consultarSemanaPorDia).mockClear()

      await user.click(screen.getByRole('radio', { name: 'Tabela' }))

      const tabela = await screen.findByRole('table')
      expect(within(tabela).getAllByRole('row')).toHaveLength(1 + 7 + 2)
      expect(within(tabela).getByRole('row', { name: /^Total/ })).toHaveTextContent('+1120')
      expect(within(tabela).getByRole('row', { name: /Variação vs semana passada/ })).toHaveTextContent('+12%')
      expect(historicoApi.consultarHistoricoDia).not.toHaveBeenCalled()
    })

    it('visão Semana faz exatamente 3 requisições de histórico', async () => {
      renderPage()

      await screen.findByRole('heading', { name: 'Esta semana' })
      expect(historicoApi.consultarHistoricoSemana).toHaveBeenCalledTimes(2)
      expect(historicoApi.consultarSemanaPorDia).toHaveBeenCalledTimes(1)
      expect(historicoApi.consultarHistoricoDia).not.toHaveBeenCalled()
    })

    it('visão Dia em Tabela lista só os blocos concluídos do dia', async () => {
      window.localStorage.setItem('historico.formato', 'tabela')
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByRole('radio', { name: 'Tabela' })

      await user.click(screen.getByRole('radio', { name: 'Dia' }))

      const secao = await screen.findByRole('region', { name: 'Blocos do plano aprovado deste dia' })
      expect(within(secao).getByText('Escrever capítulo')).toBeInTheDocument()
      expect(within(secao).getByText('50min')).toBeInTheDocument()
      expect(within(secao).queryByText('Bloco abortado')).not.toBeInTheDocument()
      expect(execucaoApi.listarExecucoes).toHaveBeenCalledWith('2026-10-27')
    })

    it('Dia em Tabela sem blocos concluídos mostra aviso e não uma tabela vazia', async () => {
      window.localStorage.setItem('historico.formato', 'tabela')
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({ planoAprovado: null, itens: [] })
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByRole('radio', { name: 'Tabela' })

      await user.click(screen.getByRole('radio', { name: 'Dia' }))

      expect(await screen.findByText('Nenhum bloco concluído neste dia.')).toBeInTheDocument()
    })

    it('falha ao listar os blocos do dia mostra o erro e mantém o resumo do dia', async () => {
      window.localStorage.setItem('historico.formato', 'tabela')
      vi.mocked(execucaoApi.listarExecucoes).mockRejectedValue(new Error('Execuções fora.'))
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByRole('radio', { name: 'Tabela' })

      await user.click(screen.getByRole('radio', { name: 'Dia' }))

      expect(await screen.findByText('Execuções fora.')).toBeInTheDocument()
      expect(screen.getByRole('heading', { name: 'Hoje' })).toBeInTheDocument()
    })

    it('erro de carga mostra Tentar de novo; acionar refaz a carga e limpa o alerta', async () => {
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      vi.mocked(historicoApi.consultarSemanaPorDia).mockRejectedValueOnce(new Error('Série fora.'))
      renderPage()

      expect(await screen.findByText('Série fora.')).toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))

      expect(await screen.findByRole('heading', { name: 'Esta semana' })).toBeInTheDocument()
      expect(screen.queryByText('Série fora.')).not.toBeInTheDocument()
    })

    it('erro ao navegar não mostra o período novo com métricas do antigo; Tentar de novo recupera', async () => {
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByText('+1120 XP')
      vi.mocked(historicoApi.consultarSemanaPorDia).mockRejectedValueOnce(new Error('Falhou ao navegar.'))

      await user.click(screen.getByRole('button', { name: /semana anterior/i }))

      expect(await screen.findByText('Falhou ao navegar.')).toBeInTheDocument()
      expect(screen.queryByText('+1120 XP')).not.toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Esta semana' })).not.toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))
      expect(await screen.findByText('+1000 XP')).toBeInTheDocument()
      expect(screen.queryByText('Falhou ao navegar.')).not.toBeInTheDocument()
    })

    it('erro ao ir de Dia para Semana em Tabela mostra só o alerta, sem tabela nem métricas do dia', async () => {
      window.localStorage.setItem('historico.formato', 'tabela')
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByRole('radio', { name: 'Tabela' })
      await user.click(screen.getByRole('radio', { name: 'Dia' }))
      await screen.findByRole('heading', { name: 'Hoje' })
      vi.mocked(historicoApi.consultarSemanaPorDia).mockRejectedValue(new Error('Série fora.'))

      await user.click(screen.getByRole('radio', { name: 'Semana' }))

      expect(await screen.findByText('Série fora.')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Hoje' })).not.toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
    })

    it('Dia em Tabela avisa quando o resumo e a lista de blocos divergem', async () => {
      window.localStorage.setItem('historico.formato', 'tabela')
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByRole('radio', { name: 'Tabela' })

      await user.click(screen.getByRole('radio', { name: 'Dia' }))

      const secao = await screen.findByRole('region', { name: 'Blocos do plano aprovado deste dia' })
      expect(within(secao).getByRole('note')).toHaveTextContent('resumo conta 6 blocos concluídos')
      expect(within(secao).getByRole('note')).toHaveTextContent('esta lista mostra 1')
    })

    it('Dia em Tabela não avisa quando a contagem da lista bate com o resumo', async () => {
      window.localStorage.setItem('historico.formato', 'tabela')
      vi.mocked(historicoApi.consultarHistoricoDia).mockResolvedValue({ ...resumoDia, blocosConcluidos: 1 })
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByRole('radio', { name: 'Tabela' })

      await user.click(screen.getByRole('radio', { name: 'Dia' }))

      const secao = await screen.findByRole('region', { name: 'Blocos do plano aprovado deste dia' })
      expect(within(secao).queryByRole('note')).not.toBeInTheDocument()
    })

    it('período vazio com anterior ativo mostra zeros e variação negativa, não o aviso', async () => {
      vi.mocked(historicoApi.consultarHistoricoSemana).mockImplementation(async (inicio) =>
        inicio === '2026-10-19'
          ? resumoSemanaAnterior
          : { ...resumoSemana, tarefasFinalizadas: 0, blocosConcluidos: 0, minutosTrabalhados: 0, xpGanho: 0 },
      )
      renderPage()

      expect(await screen.findByText('+0 XP')).toBeInTheDocument()
      expect(screen.getAllByText('-100%').length).toBeGreaterThanOrEqual(1)
      expect(screen.queryByText(/ainda sem atividade neste período/i)).not.toBeInTheDocument()
    })

    it('período vazio sem anterior mostra o aviso com link para o plano', async () => {
      vi.mocked(historicoApi.consultarHistoricoSemana).mockResolvedValue({
        ...resumoVazio,
        periodo: { escopo: 'SEMANA', inicio: '2026-10-26', fim: '2026-11-01' },
      })
      renderPage()

      expect(await screen.findByText(/ainda sem atividade neste período/i)).toBeInTheDocument()
      expect(screen.getByRole('link', { name: /ver o plano/i })).toHaveAttribute('href', '/plano')
    })

    it('a calibração tem texto próprio dizendo que não depende do período e não muda ao navegar', async () => {
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      renderPage()
      await screen.findByText('Você costuma levar 1,4× o estimado')
      expect(screen.getByText(/não muda com o período escolhido/i)).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: /semana anterior/i }))
      await screen.findByRole('heading', { name: 'Semana passada' })

      expect(screen.getByText('Você costuma levar 1,4× o estimado')).toBeInTheDocument()
    })
  })
})
