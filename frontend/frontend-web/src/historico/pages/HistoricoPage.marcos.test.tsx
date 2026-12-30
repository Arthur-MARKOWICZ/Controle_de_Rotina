import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { adicionarDiasIso } from '../../capacidade/semana'
import * as execucaoApi from '../../execucao/api/execucaoApi'
import * as marcoApi from '../../marco/api/marcoApi'
import type { MarcoResponse } from '../../marco/api/marcoApi'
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

/** 6 marcos, do mais recente ao mais antigo, como a API devolve. */
const SEIS: MarcoResponse[] = [
  { tipo: 'SEMANAS_CUMPRIDAS', limite: 12, alcancadoEm: '2026-12-27', objetivoId: null, objetivoTitulo: null },
  { tipo: 'HORAS_OBJETIVO', limite: 50, alcancadoEm: '2026-12-23', objetivoId: 'o-1', objetivoTitulo: 'Inglês B2' },
  { tipo: 'SEMANAS_CUMPRIDAS', limite: 4, alcancadoEm: '2026-10-25', objetivoId: null, objetivoTitulo: null },
  { tipo: 'HORAS_OBJETIVO', limite: 10, alcancadoEm: '2026-10-07', objetivoId: 'o-1', objetivoTitulo: 'Inglês B2' },
  { tipo: 'HORAS_OBJETIVO', limite: 10, alcancadoEm: '2026-09-15', objetivoId: 'o-2', objetivoTitulo: 'Violão' },
  { tipo: 'SEMANAS_CUMPRIDAS', limite: 1, alcancadoEm: '2026-08-09', objetivoId: null, objetivoTitulo: null },
]

/** 26 semanas encerradas até 21/12, com as `cumpridas` mais recentes marcadas. */
function semanasCumpridas(total: number) {
  return {
    total,
    semanas: Array.from({ length: 26 }, (_, i) => ({
      inicio: adicionarDiasIso('2026-12-21', (i - 25) * 7),
      cumprida: i >= 26 - total,
    })),
  }
}

function resumo(escopo: 'DIA' | 'SEMANA', inicio: string, ativo = true) {
  return {
    periodo: { escopo, inicio, fim: escopo === 'DIA' ? inicio : adicionarDiasIso(inicio, 6) },
    tarefasFinalizadas: ativo ? 3 : 0,
    blocosConcluidos: ativo ? 5 : 0,
    minutosTrabalhados: ativo ? 200 : 0,
    xpGanho: ativo ? 90 : 0,
  }
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/historico']}>
      <HistoricoPage />
    </MemoryRouter>,
  )
}

function usuario() {
  return userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
}

/** Card do resumo, identificado pelo título do período. */
function resumoDe(titulo: string) {
  return screen.findByRole('region', { name: titulo })
}

/** Seção Marcos já carregada (sem esqueleto, que tem role status). */
async function secaoMarcos() {
  await waitFor(() => {
    const secao = screen.getByRole('region', { name: 'Marcos' })
    expect(within(secao).queryByRole('status')).not.toBeInTheDocument()
  })
  return screen.getByRole('region', { name: 'Marcos' })
}

function tabelaSemanas() {
  return screen.findByRole('table', { name: /semanas/i })
}

describe('HistoricoPage: marcos', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.setSystemTime(new Date(2026, 11, 29, 12, 0, 0)) // terça
    window.localStorage.clear()
    vi.mocked(historicoApi.consultarHistoricoDia).mockReset()
    vi.mocked(historicoApi.consultarHistoricoSemana).mockReset()
    vi.mocked(historicoApi.consultarSemanaPorDia).mockReset()
    vi.mocked(historicoApi.consultarCalibracao).mockReset()
    vi.mocked(execucaoApi.listarExecucoes).mockReset()
    vi.mocked(marcoApi.listarMarcos).mockReset()
    vi.mocked(marcoApi.consultarSemanasCumpridas).mockReset()

    vi.mocked(historicoApi.consultarHistoricoDia).mockImplementation(async (data) => resumo('DIA', data ?? ''))
    vi.mocked(historicoApi.consultarHistoricoSemana).mockImplementation(async (inicio) =>
      resumo('SEMANA', inicio ?? ''),
    )
    vi.mocked(historicoApi.consultarSemanaPorDia).mockImplementation(async (inicio) =>
      Array.from({ length: 7 }, (_, i) => resumo('DIA', adicionarDiasIso(inicio, i))),
    )
    vi.mocked(historicoApi.consultarCalibracao).mockResolvedValue({
      janela: { inicio: '2026-10-01', fim: '2026-12-29' },
      minimoAmostras: 5,
      geral: { amostras: 9, suficiente: true, razao: 1.4, desvioMedioMinutos: 12 },
      porTag: [],
      porProjeto: [],
    })
    vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({ planoAprovado: null, itens: [] })
    vi.mocked(marcoApi.listarMarcos).mockResolvedValue(SEIS)
    vi.mocked(marcoApi.consultarSemanasCumpridas).mockResolvedValue(semanasCumpridas(12))
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  describe('linha no resumo do período', () => {
    it('semana de 21 a 27/12 mostra os dois marcos dela', async () => {
      const user = usuario()
      renderPage()
      await resumoDe('Esta semana')

      await user.click(screen.getByRole('button', { name: 'Semana anterior' }))

      const card = await resumoDe('Semana passada')
      await waitFor(() => expect(card).toHaveTextContent('12 semanas cumpridas · marco de 27/12'))
      expect(card).toHaveTextContent('50h em Inglês B2 · marco de 23/12')
    })

    it('marco de domingo não aparece na semana que começa na segunda seguinte', async () => {
      renderPage()
      await secaoMarcos()

      expect(await resumoDe('Esta semana')).not.toHaveTextContent(/marco de/)
    })

    it('visão Dia mostra só os marcos daquele dia', async () => {
      const user = usuario()
      renderPage()
      await secaoMarcos()
      await user.click(screen.getByRole('radio', { name: 'Dia' }))
      expect(await resumoDe('Hoje')).not.toHaveTextContent(/marco de/)

      await user.click(screen.getByRole('button', { name: 'Dia anterior' }))
      await user.click(screen.getByRole('button', { name: 'Dia anterior' }))

      const card = await resumoDe('Domingo, 27/12')
      expect(card).toHaveTextContent('12 semanas cumpridas · marco de 27/12')
      expect(card).not.toHaveTextContent('Inglês B2')
    })

    it('dia sem atividade com marco mostra o aviso de vazio e a linha do marco', async () => {
      vi.mocked(historicoApi.consultarHistoricoDia).mockImplementation(async (data) =>
        resumo('DIA', data ?? '', false),
      )
      const user = usuario()
      renderPage()
      await secaoMarcos()
      await user.click(screen.getByRole('radio', { name: 'Dia' }))
      await user.click(screen.getByRole('button', { name: 'Dia anterior' }))
      await user.click(screen.getByRole('button', { name: 'Dia anterior' }))

      const card = await resumoDe('Domingo, 27/12')
      expect(card).toHaveTextContent(/ainda sem atividade neste período/i)
      expect(card).toHaveTextContent('12 semanas cumpridas · marco de 27/12')
    })
  })

  describe('marcos recentes em Dia e Semana', () => {
    it('com 6 marcos mostra os 5 mais recentes e Ver todos, depois da calibração', async () => {
      renderPage()

      const secao = await secaoMarcos()
      const itens = within(secao).getAllByRole('listitem')
      expect(itens).toHaveLength(5)
      expect(itens[0]).toHaveTextContent('27/12/2026')
      expect(secao).not.toHaveTextContent('09/08/2026')
      expect(within(secao).getByRole('button', { name: 'Ver todos' })).toBeInTheDocument()
      expect(secao).toHaveTextContent(/não muda com o período/i)
      const calibracao = screen.getByRole('region', { name: 'Seu ritmo real' })
      expect(calibracao.compareDocumentPosition(secao) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    })

    it('com 5 marcos na visão Dia mostra os 5, sem Ver todos', async () => {
      vi.mocked(marcoApi.listarMarcos).mockResolvedValue(SEIS.slice(0, 5))
      const user = usuario()
      renderPage()

      await user.click(await screen.findByRole('radio', { name: 'Dia' }))

      const secao = await secaoMarcos()
      expect(within(secao).getAllByRole('listitem')).toHaveLength(5)
      expect(within(secao).queryByRole('button', { name: 'Ver todos' })).not.toBeInTheDocument()
    })

    it('com 1 marco mostra uma linha', async () => {
      vi.mocked(marcoApi.listarMarcos).mockResolvedValue([SEIS[5]])
      renderPage()

      expect(within(await secaoMarcos()).getAllByRole('listitem')).toHaveLength(1)
    })

    it('sem marcos a seção não aparece em Semana nem em Dia', async () => {
      vi.mocked(marcoApi.listarMarcos).mockResolvedValue([])
      const user = usuario()
      renderPage()
      await resumoDe('Esta semana')
      await waitFor(() => expect(marcoApi.listarMarcos).toHaveBeenCalled())
      expect(screen.queryByRole('region', { name: 'Marcos' })).not.toBeInTheDocument()

      await user.click(screen.getByRole('radio', { name: 'Dia' }))
      await resumoDe('Hoje')
      expect(screen.queryByRole('region', { name: 'Marcos' })).not.toBeInTheDocument()
    })

    it('continua aparecendo no formato Tabela', async () => {
      window.localStorage.setItem('historico.formato', 'tabela')
      renderPage()

      expect(within(await secaoMarcos()).getAllByRole('listitem')).toHaveLength(5)
    })

    it('Ver todos abre a visão Marcos com a lista completa', async () => {
      const user = usuario()
      renderPage()

      await user.click(within(await secaoMarcos()).getByRole('button', { name: 'Ver todos' }))

      expect(screen.getByRole('radio', { name: 'Marcos' })).toHaveAttribute('aria-checked', 'true')
      await tabelaSemanas()
      expect(screen.getByRole('main')).toHaveTextContent('09/08/2026')
    })

    it('Ver todos leva o foco ao título da visão Marcos', async () => {
      const user = usuario()
      renderPage()

      await user.click(within(await secaoMarcos()).getByRole('button', { name: 'Ver todos' }))

      expect(await screen.findByRole('heading', { name: '12 semanas cumpridas' })).toHaveFocus()
    })

    it('trocar de período mantém a seção sem nova carga', async () => {
      const user = usuario()
      renderPage()
      const antes = (await secaoMarcos()).textContent

      await user.click(screen.getByRole('button', { name: 'Semana anterior' }))
      await resumoDe('Semana passada')
      await user.click(screen.getByRole('radio', { name: 'Dia' }))
      await resumoDe('Hoje')

      expect((await secaoMarcos()).textContent).toBe(antes)
      expect(marcoApi.listarMarcos).toHaveBeenCalledTimes(1)
      expect(marcoApi.consultarSemanasCumpridas).not.toHaveBeenCalled()
    })

    it('falha dos marcos fica só na seção; Tentar de novo recupera', async () => {
      vi.mocked(marcoApi.listarMarcos).mockRejectedValueOnce(new Error('Marcos fora.'))
      const user = usuario()
      renderPage()

      const secao = await secaoMarcos()
      expect(await within(secao).findByRole('alert')).toHaveTextContent('Marcos fora.')
      expect(await resumoDe('Esta semana')).toHaveTextContent('+90 XP')
      expect(screen.getByRole('table', { name: /xp por dia da semana/i })).toBeInTheDocument()
      expect(await screen.findByText('Você costuma levar 1,4× o estimado')).toBeInTheDocument()
      vi.mocked(historicoApi.consultarHistoricoSemana).mockClear()

      await user.click(within(secao).getByRole('button', { name: 'Tentar de novo' }))

      await waitFor(() => expect(screen.queryByText('Marcos fora.')).not.toBeInTheDocument())
      expect(within(await secaoMarcos()).getAllByRole('listitem')).toHaveLength(5)
      expect(historicoApi.consultarHistoricoSemana).not.toHaveBeenCalled()
    })

    it('durante a nova tentativa a seção não some nem perde o foco', async () => {
      vi.mocked(marcoApi.listarMarcos)
        .mockRejectedValueOnce(new Error('Marcos fora.'))
        .mockReturnValueOnce(new Promise(() => {}))
      const user = usuario()
      renderPage()

      await user.click(within(await secaoMarcos()).getByRole('button', { name: 'Tentar de novo' }))

      const secao = screen.getByRole('region', { name: 'Marcos' })
      expect(within(secao).getByRole('status')).toHaveTextContent('Carregando')
      expect(within(secao).getByRole('heading', { name: 'Marcos' })).toHaveFocus()
    })

    it('falha do período não esconde os marcos', async () => {
      vi.mocked(historicoApi.consultarHistoricoSemana).mockRejectedValue(new Error('Histórico fora.'))
      renderPage()

      expect(await screen.findByText('Histórico fora.')).toBeInTheDocument()
      expect(within(await secaoMarcos()).getAllByRole('listitem')).toHaveLength(5)
    })
  })

  describe('visão Marcos', () => {
    async function abrirMarcos() {
      const user = usuario()
      renderPage()
      await resumoDe('Esta semana')
      await user.click(screen.getByRole('radio', { name: 'Marcos' }))
      return user
    }

    it('Semana continua sendo a visão inicial', async () => {
      renderPage()

      await resumoDe('Esta semana')
      expect(screen.getByRole('radio', { name: 'Semana' })).toHaveAttribute('aria-checked', 'true')
      expect(screen.getByRole('radio', { name: 'Marcos' })).toHaveAttribute('aria-checked', 'false')
    })

    it('mostra o total, a faixa de 26 semanas e os 6 marcos por data', async () => {
      await abrirMarcos()

      const tabela = await tabelaSemanas()
      expect(within(tabela).getAllByRole('row')).toHaveLength(1 + 26)
      expect(within(tabela).getAllByText('Cumprida')).toHaveLength(12)
      const texto = screen.getByRole('main').textContent ?? ''
      expect(texto).toContain('12 semanas cumpridas')
      const posicoes = ['27/12/2026', '23/12/2026', '25/10/2026', '07/10/2026', '15/09/2026', '09/08/2026'].map(
        (data) => texto.indexOf(data),
      )
      expect(posicoes).not.toContain(-1)
      expect(posicoes).toEqual([...posicoes].sort((a, b) => a - b))
    })

    it('aberta pelo seletor não move o foco, nem depois de já ter vindo de Ver todos', async () => {
      const user = usuario()
      renderPage()
      await user.click(within(await secaoMarcos()).getByRole('button', { name: 'Ver todos' }))
      await tabelaSemanas()
      await user.click(screen.getByRole('radio', { name: 'Semana' }))

      await user.click(screen.getByRole('radio', { name: 'Marcos' }))

      await tabelaSemanas()
      expect(screen.getByRole('radio', { name: 'Marcos' })).toHaveFocus()
    })

    it('a descrição da página acompanha a visão', async () => {
      const user = await abrirMarcos()
      expect(screen.getByText('Progresso ao longo dos meses')).toBeInTheDocument()

      await user.click(screen.getByRole('radio', { name: 'Dia' }))
      expect(screen.getByText('Progresso do dia e da semana')).toBeInTheDocument()
      expect(screen.queryByText('Progresso ao longo dos meses')).not.toBeInTheDocument()
    })

    it('o total vem das semanas cumpridas, não do último marco', async () => {
      vi.mocked(marcoApi.consultarSemanasCumpridas).mockResolvedValue(semanasCumpridas(13))
      await abrirMarcos()

      await tabelaSemanas()
      expect(screen.getByRole('main')).toHaveTextContent('13 semanas cumpridas')
    })

    it('não mostra navegação de período, formato, calibração nem resumo', async () => {
      await abrirMarcos()
      await tabelaSemanas()

      expect(screen.queryByRole('group', { name: 'Navegação do período' })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Hoje' })).not.toBeInTheDocument()
      expect(screen.queryByRole('radiogroup', { name: 'Formato' })).not.toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Seu ritmo real' })).not.toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Esta semana' })).not.toBeInTheDocument()
    })

    it('não consulta período nem recarrega os marcos ao abrir', async () => {
      const user = usuario()
      renderPage()
      await resumoDe('Esta semana')
      vi.mocked(historicoApi.consultarHistoricoSemana).mockClear()
      vi.mocked(historicoApi.consultarHistoricoDia).mockClear()
      vi.mocked(historicoApi.consultarSemanaPorDia).mockClear()

      await user.click(screen.getByRole('radio', { name: 'Marcos' }))
      await tabelaSemanas()

      expect(historicoApi.consultarHistoricoSemana).not.toHaveBeenCalled()
      expect(historicoApi.consultarHistoricoDia).not.toHaveBeenCalled()
      expect(historicoApi.consultarSemanaPorDia).not.toHaveBeenCalled()
      expect(marcoApi.listarMarcos).toHaveBeenCalledTimes(1)
      expect(marcoApi.consultarSemanasCumpridas).toHaveBeenCalledTimes(1)
    })

    it('voltar para Semana mostra a mesma semana de antes', async () => {
      const user = usuario()
      renderPage()
      await resumoDe('Esta semana')
      for (let i = 0; i < 3; i++) {
        await user.click(screen.getByRole('button', { name: 'Semana anterior' }))
      }
      expect(await screen.findByText('Semana 7–13 dez')).toBeInTheDocument()

      await user.click(screen.getByRole('radio', { name: 'Marcos' }))
      await tabelaSemanas()
      await user.click(screen.getByRole('radio', { name: 'Semana' }))

      expect(await screen.findByText('Semana 7–13 dez')).toBeInTheDocument()
      expect(await resumoDe('Semana selecionada')).toBeInTheDocument()
    })

    it('Tabela continua escolhida depois de passar por Marcos', async () => {
      const user = usuario()
      renderPage()
      await resumoDe('Esta semana')
      await user.click(screen.getByRole('radio', { name: 'Tabela' }))

      await user.click(screen.getByRole('radio', { name: 'Marcos' }))
      await tabelaSemanas()
      expect(screen.queryByRole('radio', { name: 'Tabela' })).not.toBeInTheDocument()
      expect(window.localStorage.getItem('historico.formato')).toBe('tabela')

      await user.click(screen.getByRole('radio', { name: 'Semana' }))
      expect(await screen.findByRole('radio', { name: 'Tabela' })).toHaveAttribute('aria-checked', 'true')
    })

    it('usuário sem marcos vê a explicação e as 26 semanas vazias, sem cobrança', async () => {
      vi.mocked(marcoApi.listarMarcos).mockResolvedValue([])
      vi.mocked(marcoApi.consultarSemanasCumpridas).mockResolvedValue(semanasCumpridas(0))
      await abrirMarcos()

      const tabela = await tabelaSemanas()
      expect(within(tabela).getAllByText('Não cumprida')).toHaveLength(26)
      const main = screen.getByRole('main')
      expect(main).toHaveTextContent(/80%/)
      expect(main).toHaveTextContent(/plano aprovado/i)
      expect(main).toHaveTextContent(/3 dias/)
      expect(main).toHaveTextContent(/horas.*objetivo|objetivo.*horas/i)
      expect(main).not.toHaveTextContent(/falta/i)
    })

    it('falha só das semanas mantém a lista; Tentar de novo recupera a faixa', async () => {
      vi.mocked(marcoApi.consultarSemanasCumpridas).mockRejectedValueOnce(new Error('Semanas fora.'))
      const user = await abrirMarcos()

      expect(await screen.findByRole('alert')).toHaveTextContent('Semanas fora.')
      expect(screen.getByRole('main')).toHaveTextContent('09/08/2026')
      expect(screen.queryByRole('table', { name: /semanas/i })).not.toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))

      expect(await tabelaSemanas()).toBeInTheDocument()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      expect(marcoApi.listarMarcos).toHaveBeenCalledTimes(1)
    })

    it('falha só da lista mantém a faixa e não mostra a explicação de quem não tem marcos', async () => {
      vi.mocked(marcoApi.listarMarcos).mockRejectedValue(new Error('Marcos fora.'))
      await abrirMarcos()

      expect(await tabelaSemanas()).toBeInTheDocument()
      expect(await screen.findByRole('alert')).toHaveTextContent('Marcos fora.')
      expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
      expect(screen.getByRole('main')).not.toHaveTextContent(/80%/)
    })

    it('marco novo não abre diálogo nem aviso, e não diz quanto falta', async () => {
      renderPage()
      await secaoMarcos()
      await resumoDe('Esta semana')

      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      await waitFor(() => expect(screen.queryByRole('status')).not.toBeInTheDocument())
      expect(screen.getByRole('main')).not.toHaveTextContent(/falta|próximo marco/i)
    })
  })
})
