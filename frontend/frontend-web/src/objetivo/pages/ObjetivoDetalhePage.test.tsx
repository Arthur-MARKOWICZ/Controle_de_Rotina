import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Route, Routes, useLocation, type InitialEntry } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { adicionarDiasIso } from '../../capacidade/semana'
import { ToastProvider } from '../../feedback/ToastProvider'
import { dataHojeIso } from '../../planner/data'
import * as objetivoApi from '../api/objetivoApi'
import type { ObjetivoEvolucao, ObjetivoItens, ObjetivoResponse } from '../api/objetivoApi'
import { ObjetivoDrawer } from '../ObjetivoDrawer'
import { ObjetivoDetalhePage } from './ObjetivoDetalhePage'

vi.mock('../api/objetivoApi', () => ({
  buscarObjetivo: vi.fn(),
  listarItensObjetivo: vi.fn(),
  obterEvolucaoObjetivo: vi.fn(),
  concluirObjetivo: vi.fn(),
  arquivarObjetivo: vi.fn(),
  reabrirObjetivo: vi.fn(),
  atualizarObjetivo: vi.fn(),
  criarObjetivo: vi.fn(),
}))

function objetivo(parcial: Partial<ObjetivoResponse> = {}): ObjetivoResponse {
  return {
    id: 'obj-1',
    titulo: 'Passar na certificação',
    descricao: 'Estudar todo dia',
    prazo: null,
    status: 'ATIVO',
    concluidoEm: null,
    arquivadoEm: null,
    createdAt: '2026-11-01T12:00:00Z',
    updatedAt: '2026-11-01T12:00:00Z',
    progresso: null,
    ...parcial,
  }
}

const ITENS: ObjetivoItens = {
  tarefas: [
    {
      id: 't-1',
      titulo: 'Estudar S3',
      status: 'PENDENTE',
      origem: 'DIRETO',
      projetoId: null,
      projetoNome: null,
    },
    {
      id: 't-2',
      titulo: 'Simulado 1',
      status: 'PENDENTE',
      origem: 'VIA_PROJETO',
      projetoId: 'p-1',
      projetoNome: 'Estudos AWS',
    },
  ],
  habitos: [{ id: 'h-1', titulo: 'Flashcards', status: 'ATIVO', origem: 'DIRETO' }],
  projetos: [{ id: 'p-1', nome: 'Estudos AWS', status: 'ATIVO', origem: 'DIRETO' }],
}

const SEM_ITENS: ObjetivoItens = { tarefas: [], habitos: [], projetos: [] }

const SEM_EVOLUCAO: ObjetivoEvolucao = { antesDoHistorico: 0, pontos: [] }

const COM_EVOLUCAO: ObjetivoEvolucao = {
  antesDoHistorico: 0,
  pontos: [
    { data: '2026-11-03', minutosNoDia: 30, minutosAcumulados: 30 },
    { data: '2026-11-05', minutosNoDia: 45, minutosAcumulados: 75 },
  ],
}

function LocationProbe() {
  const location = useLocation()
  return (
    <div data-testid="location">{`${location.pathname}${location.search}`}</div>
  )
}

function renderDetalhe(entry: InitialEntry = '/objetivos/obj-1') {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[entry]}>
        <LocationProbe />
        <Routes>
          <Route path="/objetivos" element={<p>lista de objetivos</p>} />
          <Route
            path="/objetivos/:id"
            element={
              <>
                <Link to="/objetivos/obj-2">Ir para o outro</Link>
                <ObjetivoDetalhePage />
              </>
            }
          >
            <Route path="editar" element={<ObjetivoDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

function h1(nome: string | RegExp) {
  return screen.findByRole('heading', { level: 1, name: nome })
}

async function confirmar(rotulo: string) {
  const dialog = await screen.findByRole('dialog')
  await userEvent.click(within(dialog).getByRole('button', { name: rotulo }))
}

async function acionar(user: ReturnType<typeof userEvent.setup>, rotulo: string) {
  await user.click(screen.getByRole('button', { name: 'Mais ações do objetivo' }))
  await user.click(await screen.findByRole('menuitem', { name: rotulo }))
}

async function itensDoMenu() {
  await userEvent.click(screen.getByRole('button', { name: 'Mais ações do objetivo' }))
  return within(screen.getByRole('menu')).getAllByRole('menuitem').map((i) => i.textContent)
}

describe('ObjetivoDetalhePage', () => {
  beforeEach(() => {
    vi.mocked(objetivoApi.buscarObjetivo).mockReset()
    vi.mocked(objetivoApi.listarItensObjetivo).mockReset()
    vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockReset()
    vi.mocked(objetivoApi.concluirObjetivo).mockReset()
    vi.mocked(objetivoApi.arquivarObjetivo).mockReset()
    vi.mocked(objetivoApi.reabrirObjetivo).mockReset()
    vi.mocked(objetivoApi.atualizarObjetivo).mockReset()
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo())
    vi.mocked(objetivoApi.listarItensObjetivo).mockResolvedValue(ITENS)
    vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockResolvedValue(SEM_EVOLUCAO)
  })

  describe('cabeçalho e itens', () => {
    it('mostra título, status, prazo, descrição, ações e os itens vinculados', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ prazo: adicionarDiasIso(dataHojeIso(), 3) }),
      )
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.getByText('Ativo', { selector: '.badge' })).toBeInTheDocument()
      expect(screen.getByText(/faltam 3 dias/)).toBeInTheDocument()
      expect(screen.getByText('Estudar todo dia')).toBeInTheDocument()
      expect(screen.getByRole('link', { name: /editar/i })).toHaveAttribute(
        'href',
        '/objetivos/obj-1/editar',
      )
      expect(await screen.findByRole('heading', { name: 'Tarefas (2)' })).toBeInTheDocument()
      expect(screen.getByText('via projeto Estudos AWS')).toBeInTheDocument()
      expect(objetivoApi.buscarObjetivo).toHaveBeenCalledWith('obj-1')
      expect(objetivoApi.listarItensObjetivo).toHaveBeenCalledWith('obj-1')
    })

    it('objetivo ativo vencido mostra "Prazo vencido" em texto', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ prazo: adicionarDiasIso(dataHojeIso(), -1) }),
      )
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.getByText(/Prazo vencido/)).toBeInTheDocument()
    })

    it('concluído mostra a data de conclusão e não destaca prazo vencido', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({
          status: 'CONCLUIDO',
          prazo: adicionarDiasIso(dataHojeIso(), -5),
          concluidoEm: '2026-11-12T15:00:00Z',
        }),
      )
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.getByText('Concluído')).toBeInTheDocument()
      expect(screen.getByText(/Concluído em 12\/11\/2026|Concluído em 12 nov/)).toBeInTheDocument()
      expect(screen.queryByText(/Prazo vencido/)).not.toBeInTheDocument()
    })

    it('"Voltar a Objetivos" leva à visão e página da lista de origem', async () => {
      renderDetalhe({
        pathname: '/objetivos/obj-1',
        state: { listaSearch: '?status=CONCLUIDO&page=2' },
      })

      await h1('Passar na certificação')
      expect(screen.getByRole('link', { name: /Voltar a Objetivos/ })).toHaveAttribute(
        'href',
        '/objetivos?status=CONCLUIDO&page=2',
      )
    })

    it('sem state de origem, "Voltar a Objetivos" leva a /objetivos', async () => {
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.getByRole('link', { name: /Voltar a Objetivos/ })).toHaveAttribute(
        'href',
        '/objetivos',
      )
    })

    it('objetivo sem itens mostra o estado vazio, sem grupos', async () => {
      vi.mocked(objetivoApi.listarItensObjetivo).mockResolvedValue(SEM_ITENS)
      renderDetalhe()

      expect(await screen.findByText('Nenhum item vinculado')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: /^Tarefas/ })).not.toBeInTheDocument()
    })

    it('falha nos itens mantém o cabeçalho e as ações do objetivo', async () => {
      vi.mocked(objetivoApi.listarItensObjetivo).mockRejectedValue(new TypeError('Failed to fetch'))
      renderDetalhe()

      await h1('Passar na certificação')
      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Não foi possível carregar os itens vinculados.',
      )
      expect(await itensDoMenu()).toEqual(['Concluir', 'Arquivar'])
      expect(screen.getByRole('menuitem', { name: 'Concluir' })).not.toHaveAttribute('aria-disabled')
      expect(screen.getByRole('link', { name: /editar/i })).toBeInTheDocument()
    })

    it('HTML do proxy nos itens mostra o alerta da seção e nenhum grupo', async () => {
      vi.mocked(objetivoApi.listarItensObjetivo).mockRejectedValue(
        new ApiError(200, 'Resposta inválida da API (não é JSON).'),
      )
      renderDetalhe()

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Não foi possível carregar os itens vinculados.',
      )
      expect(screen.queryByRole('heading', { name: /^Tarefas/ })).not.toBeInTheDocument()
    })

    it('trocar de objetivo descarta a resposta atrasada do anterior', async () => {
      const primeiro = deferred<ObjetivoResponse>()
      vi.mocked(objetivoApi.buscarObjetivo).mockImplementation((id) =>
        id === 'obj-1' ? primeiro.promise : Promise.resolve(objetivo({ id: 'obj-2', titulo: 'Correr 10 km' })),
      )
      const user = userEvent.setup()
      renderDetalhe()

      await user.click(screen.getByRole('link', { name: 'Ir para o outro' }))
      await h1('Correr 10 km')
      primeiro.resolve(objetivo({ id: 'obj-1', titulo: 'Passar na certificação' }))

      await waitFor(() => {
        expect(screen.queryByRole('heading', { level: 1, name: 'Passar na certificação' })).toBeNull()
      })
      expect(screen.getByRole('heading', { level: 1, name: 'Correr 10 km' })).toBeInTheDocument()
    })
  })

  describe('erros ao carregar o objetivo', () => {
    it('404 mostra a mensagem da API, sem ações nem itens', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockRejectedValue(
        new ApiError(404, 'Objetivo inexistente ou sem permissão de acesso.'),
      )
      vi.mocked(objetivoApi.listarItensObjetivo).mockRejectedValue(new ApiError(404, 'x'))
      renderDetalhe('/objetivos/alheio')

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Objetivo inexistente ou sem permissão de acesso.',
      )
      expect(screen.queryByRole('button', { name: 'Mais ações do objetivo' })).not.toBeInTheDocument()
      expect(screen.queryByRole('link', { name: /editar/i })).not.toBeInTheDocument()
      expect(screen.queryByText('Itens vinculados')).not.toBeInTheDocument()
    })

    it('erro de servidor mostra a mensagem padrão e nenhuma ação', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockRejectedValue(
        new ApiError(500, 'Não foi possível carregar o objetivo.'),
      )
      renderDetalhe()

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Não foi possível carregar o objetivo.',
      )
      expect(screen.queryByRole('button', { name: 'Mais ações do objetivo' })).not.toBeInTheDocument()
    })

    it('falha de rede cai na mensagem padrão', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockRejectedValue(new TypeError('Failed to fetch'))
      renderDetalhe()

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Não foi possível carregar o objetivo.',
      )
    })
  })

  describe('ações de ciclo de vida', () => {
    it('concluir confirmado atualiza o status, as ações e mostra o toast, sem sair da página', async () => {
      vi.mocked(objetivoApi.concluirObjetivo).mockResolvedValue(
        objetivo({ status: 'CONCLUIDO', concluidoEm: '2026-11-17T15:00:00Z' }),
      )
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await acionar(user, 'Concluir')
      const dialog = await screen.findByRole('dialog')
      expect(dialog).toHaveTextContent('Concluir objetivo?')
      await user.click(within(dialog).getByRole('button', { name: 'Concluir' }))

      expect(await screen.findByText('Objetivo concluído')).toBeInTheDocument()
      expect(objetivoApi.concluirObjetivo).toHaveBeenCalledOnce()
      expect(objetivoApi.concluirObjetivo).toHaveBeenCalledWith('obj-1')
      expect(screen.getByText('Concluído')).toBeInTheDocument()
      expect(await itensDoMenu()).toEqual(['Arquivar', 'Reabrir'])
      expect(screen.getByTestId('location')).toHaveTextContent(/^\/objetivos\/obj-1$/)
    })

    it('arquivar cancelado não envia requisição e mantém o status', async () => {
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await acionar(user, 'Arquivar')
      const dialog = await screen.findByRole('dialog')
      await user.click(within(dialog).getByRole('button', { name: /cancelar/i }))

      expect(objetivoApi.arquivarObjetivo).not.toHaveBeenCalled()
      expect(screen.getByText('Ativo', { selector: '.badge' })).toBeInTheDocument()
    })

    it('reabrir um arquivado não pede confirmação e mostra o toast', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ status: 'ARQUIVADO' }))
      vi.mocked(objetivoApi.reabrirObjetivo).mockResolvedValue(objetivo())
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await acionar(user, 'Reabrir')

      expect(await screen.findByText('Objetivo reaberto')).toBeInTheDocument()
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      expect(await itensDoMenu()).toEqual(['Concluir', 'Arquivar'])
    })

    it('clique repetido durante a ação envia uma única requisição', async () => {
      const pendente = deferred<ObjetivoResponse>()
      vi.mocked(objetivoApi.concluirObjetivo).mockReturnValue(pendente.promise)
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await acionar(user, 'Concluir')
      await confirmar('Concluir')
      await user.click(screen.getByRole('button', { name: 'Mais ações do objetivo' }))
      const emAndamento = await screen.findByRole('menuitem', { name: 'Concluindo…' })
      expect(emAndamento).toHaveAttribute('aria-disabled', 'true')
      await user.click(emAndamento)
      await user.click(screen.getByRole('menuitem', { name: 'Arquivar' }))

      expect(objetivoApi.concluirObjetivo).toHaveBeenCalledOnce()
      expect(objetivoApi.arquivarObjetivo).not.toHaveBeenCalled()
      pendente.resolve(objetivo({ status: 'CONCLUIDO' }))
      expect(await screen.findByText('Objetivo concluído')).toBeInTheDocument()
    })

    it('409 mostra a mensagem da API, sem toast, e recarrega o objetivo', async () => {
      vi.mocked(objetivoApi.concluirObjetivo).mockRejectedValue(
        new ApiError(409, 'O objetivo informado já está concluído.'),
      )
      vi.mocked(objetivoApi.buscarObjetivo)
        .mockResolvedValueOnce(objetivo())
        .mockResolvedValue(objetivo({ status: 'CONCLUIDO' }))
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await acionar(user, 'Concluir')
      await confirmar('Concluir')

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'O objetivo informado já está concluído.',
      )
      expect(screen.queryByText('Objetivo concluído')).not.toBeInTheDocument()
      await waitFor(() => expect(screen.getByText('Concluído')).toBeInTheDocument())
      expect(objetivoApi.buscarObjetivo).toHaveBeenCalledTimes(2)
    })

    it('500 ao reabrir mostra a mensagem padrão em alerta', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ status: 'ARQUIVADO' }))
      vi.mocked(objetivoApi.reabrirObjetivo).mockRejectedValue(new TypeError('Failed to fetch'))
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await acionar(user, 'Reabrir')

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Não foi possível reabrir o objetivo.',
      )
      expect(screen.queryByText('Objetivo reaberto')).not.toBeInTheDocument()
    })
  })

  describe('progresso', () => {
    const TEXTO_NAO_SOMAM = /Os itens vinculados ainda não somam tempo/

    it('mostra a barra com o tempo antes da seção de itens', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ progresso: { percentual: 80, minutosConcluidos: 120, minutosTotais: 150 } }),
      )
      renderDetalhe()

      const barra = await screen.findByRole('progressbar', {
        name: 'Progresso de Passar na certificação',
      })
      expect(barra).toHaveAttribute('aria-valuenow', '80')
      expect(barra).toHaveAttribute('aria-valuetext', '80%, 2h de 2h 30min concluídas')
      const secao = await screen.findByRole('heading', { name: 'Itens vinculados' })
      expect(
        barra.compareDocumentPosition(secao) & Node.DOCUMENT_POSITION_FOLLOWING,
      ).toBeTruthy()
    })

    it('progresso nulo com itens carregados explica que eles não somam tempo, sem barra', async () => {
      renderDetalhe()

      expect(await screen.findByText(TEXTO_NAO_SOMAM)).toBeInTheDocument()
      expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
    })

    it('objetivo sem itens não mostra texto de progresso nem repete o convite', async () => {
      vi.mocked(objetivoApi.listarItensObjetivo).mockResolvedValue(SEM_ITENS)
      renderDetalhe()

      expect(await screen.findByText('Nenhum item vinculado')).toBeInTheDocument()
      expect(screen.queryByText(TEXTO_NAO_SOMAM)).not.toBeInTheDocument()
      expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
      expect(screen.getAllByText(/Vincule/)).toHaveLength(1)
    })

    it('falha nos itens não inventa explicação para o progresso nulo', async () => {
      vi.mocked(objetivoApi.listarItensObjetivo).mockRejectedValue(new TypeError('Failed to fetch'))
      renderDetalhe()

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Não foi possível carregar os itens vinculados.',
      )
      expect(screen.queryByText(TEXTO_NAO_SOMAM)).not.toBeInTheDocument()
      expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
    })

    it('itens ainda carregando não mostram texto de progresso', async () => {
      const itens = deferred<ObjetivoItens>()
      vi.mocked(objetivoApi.listarItensObjetivo).mockReturnValue(itens.promise)
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.queryByText(TEXTO_NAO_SOMAM)).not.toBeInTheDocument()
      itens.resolve(ITENS)
      expect(await screen.findByText(TEXTO_NAO_SOMAM)).toBeInTheDocument()
    })

    it('progresso com total zero conta como nulo e não mostra barra', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ progresso: { percentual: 0, minutosConcluidos: 0, minutosTotais: 0 } }),
      )
      renderDetalhe()

      expect(await screen.findByText(TEXTO_NAO_SOMAM)).toBeInTheDocument()
      expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
    })

    it('concluir atualiza a barra com o progresso da resposta', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ progresso: { percentual: 50, minutosConcluidos: 60, minutosTotais: 120 } }),
      )
      vi.mocked(objetivoApi.concluirObjetivo).mockResolvedValue(
        objetivo({
          status: 'CONCLUIDO',
          concluidoEm: '2026-11-17T15:00:00Z',
          progresso: { percentual: 55, minutosConcluidos: 66, minutosTotais: 120 },
        }),
      )
      const user = userEvent.setup()
      renderDetalhe()
      expect(await screen.findByRole('progressbar')).toHaveAttribute('aria-valuenow', '50')

      await acionar(user, 'Concluir')
      await confirmar('Concluir')

      await waitFor(() => {
        expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '55')
      })
    })

    it('salvar no drawer de edição relê o objetivo e mostra o novo progresso', async () => {
      vi.mocked(objetivoApi.buscarObjetivo)
        .mockResolvedValueOnce(
          objetivo({ progresso: { percentual: 10, minutosConcluidos: 12, minutosTotais: 120 } }),
        )
        .mockResolvedValue(
          objetivo({
            titulo: 'Passar na prova',
            progresso: { percentual: 30, minutosConcluidos: 36, minutosTotais: 120 },
          }),
        )
      vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(
        objetivo({ titulo: 'Passar na prova' }),
      )
      const user = userEvent.setup()
      renderDetalhe()
      expect(await screen.findByRole('progressbar')).toHaveAttribute('aria-valuenow', '10')

      await user.click(screen.getByRole('link', { name: /editar/i }))
      const campo = await screen.findByLabelText('Título')
      await user.clear(campo)
      await user.type(campo, 'Passar na prova')
      await user.click(screen.getByRole('button', { name: 'Salvar' }))

      await waitFor(() => {
        expect(
          screen.getByRole('progressbar', { name: 'Progresso de Passar na prova' }),
        ).toHaveAttribute('aria-valuenow', '30')
      })
    })
  })

  describe('edição pelo drawer', () => {
    it('salvar no drawer volta ao detalhe com o novo título e relê os itens', async () => {
      vi.mocked(objetivoApi.buscarObjetivo)
        .mockResolvedValueOnce(objetivo())
        .mockResolvedValueOnce(objetivo())
        .mockResolvedValue(objetivo({ titulo: 'Passar na prova' }))
      vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(
        objetivo({ titulo: 'Passar na prova' }),
      )
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await user.click(screen.getByRole('link', { name: /editar/i }))
      const campo = await screen.findByLabelText('Título')
      await user.clear(campo)
      await user.type(campo, 'Passar na prova')
      await user.click(screen.getByRole('button', { name: 'Salvar' }))

      await h1('Passar na prova')
      await waitFor(() => {
        expect(screen.getByTestId('location')).toHaveTextContent(/^\/objetivos\/obj-1$/)
      })
      expect(objetivoApi.listarItensObjetivo).toHaveBeenCalledTimes(2)
    })
  })

  describe('evolução', () => {
    it('mostra a seção entre a barra de progresso e os itens vinculados', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ progresso: { percentual: 50, minutosConcluidos: 75, minutosTotais: 150 } }),
      )
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockResolvedValue(COM_EVOLUCAO)
      renderDetalhe()

      const barra = await screen.findByRole('progressbar', {
        name: 'Progresso de Passar na certificação',
      })
      const evolucao = await screen.findByRole('heading', { name: 'Evolução' })
      const itens = await screen.findByRole('heading', { name: 'Itens vinculados' })
      expect(barra.compareDocumentPosition(evolucao) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(evolucao.compareDocumentPosition(itens) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(objetivoApi.obterEvolucaoObjetivo).toHaveBeenCalledWith('obj-1')
      expect(screen.getByRole('table', { name: 'Minutos concluídos por dia' })).toBeInTheDocument()
    })

    it('mostra o placeholder enquanto a evolução carrega', async () => {
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockReturnValue(new Promise(() => {}))
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.getByRole('heading', { name: 'Evolução' })).toBeInTheDocument()
      expect(screen.queryByRole('table', { name: 'Minutos concluídos por dia' })).not.toBeInTheDocument()
    })

    it('falha na evolução mantém cabeçalho, barra e itens e oferece "Tentar de novo"', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ progresso: { percentual: 50, minutosConcluidos: 75, minutosTotais: 150 } }),
      )
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockRejectedValue(new ApiError(500, 'Erro interno'))
      renderDetalhe()

      expect(await screen.findByText('Não foi possível carregar a evolução.')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
      expect(screen.getByRole('heading', { level: 1, name: 'Passar na certificação' })).toBeInTheDocument()
      expect(screen.getByRole('progressbar')).toBeInTheDocument()
      expect(await screen.findByRole('heading', { name: 'Tarefas (2)' })).toBeInTheDocument()
    })

    it('"Tentar de novo" busca de novo e troca o alerta pelo gráfico', async () => {
      vi.mocked(objetivoApi.obterEvolucaoObjetivo)
        .mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
        .mockResolvedValue(COM_EVOLUCAO)
      const user = userEvent.setup()
      renderDetalhe()
      await user.click(await screen.findByRole('button', { name: 'Tentar de novo' }))

      expect(await screen.findByRole('table', { name: 'Minutos concluídos por dia' })).toBeInTheDocument()
      expect(screen.queryByText('Não foi possível carregar a evolução.')).not.toBeInTheDocument()
      expect(objetivoApi.obterEvolucaoObjetivo).toHaveBeenCalledTimes(2)
    })

    it('HTML do proxy na evolução mostra o alerta da seção', async () => {
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockRejectedValue(
        new ApiError(200, 'Resposta inválida da API (não é JSON).'),
      )
      renderDetalhe()

      expect(await screen.findByText('Não foi possível carregar a evolução.')).toBeInTheDocument()
      expect(screen.queryByText(/Resposta inválida/)).not.toBeInTheDocument()
    })

    it('sem pontos e sem "antes do histórico" a seção não aparece', async () => {
      renderDetalhe()

      await h1('Passar na certificação')
      await screen.findByRole('heading', { name: 'Tarefas (2)' })
      await waitFor(() => {
        expect(objetivoApi.obterEvolucaoObjetivo).toHaveBeenCalled()
      })
      expect(screen.queryByRole('heading', { name: 'Evolução' })).not.toBeInTheDocument()
    })

    it('só "antes do histórico" mostra o total em texto, sem gráfico', async () => {
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockResolvedValue({
        antesDoHistorico: 90,
        pontos: [],
      })
      renderDetalhe()

      expect(await screen.findByText(/1h 30min antes do histórico/)).toBeInTheDocument()
      expect(screen.queryByRole('table', { name: 'Minutos concluídos por dia' })).not.toBeInTheDocument()
    })

    it('objetivo não encontrado não mostra a seção de evolução', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockRejectedValue(
        new ApiError(404, 'Objetivo inexistente ou sem permissão de acesso.'),
      )
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockRejectedValue(
        new ApiError(404, 'Objetivo inexistente ou sem permissão de acesso.'),
      )
      renderDetalhe()

      expect(await screen.findByText('Objetivo inexistente ou sem permissão de acesso.')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Evolução' })).not.toBeInTheDocument()
    })

    it('concluir pelo detalhe relê a evolução e passa a mostrar o marcador de encerramento', async () => {
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockResolvedValue(COM_EVOLUCAO)
      vi.mocked(objetivoApi.concluirObjetivo).mockResolvedValue(
        objetivo({ status: 'CONCLUIDO', concluidoEm: '2026-11-12T15:00:00Z' }),
      )
      const user = userEvent.setup()
      renderDetalhe()
      await screen.findByRole('table', { name: 'Minutos concluídos por dia' })
      expect(screen.queryByText('Concluído em 12 nov', { selector: 'p' })).not.toBeInTheDocument()

      await acionar(user, 'Concluir')
      await confirmar('Concluir')

      expect(await screen.findByText('Objetivo concluído')).toBeInTheDocument()
      await waitFor(() => {
        expect(objetivoApi.obterEvolucaoObjetivo).toHaveBeenCalledTimes(2)
      })
      expect(screen.getByText('Concluído em 12 nov', { selector: '.objetivo-evolucao__legenda' })).toBeInTheDocument()
    })

    it('reabrir relê a evolução, porque a janela dos hábitos volta a avançar', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ status: 'ARQUIVADO', arquivadoEm: '2026-11-10T12:00:00Z' }),
      )
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockResolvedValue(COM_EVOLUCAO)
      vi.mocked(objetivoApi.reabrirObjetivo).mockResolvedValue(objetivo())
      const user = userEvent.setup()
      renderDetalhe()
      await screen.findByRole('table', { name: 'Minutos concluídos por dia' })

      await acionar(user, 'Reabrir')

      expect(await screen.findByText('Objetivo reaberto')).toBeInTheDocument()
      await waitFor(() => {
        expect(objetivoApi.obterEvolucaoObjetivo).toHaveBeenCalledTimes(2)
      })
    })

    it('arquivado direto mostra o marcador do arquivamento', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({ status: 'ARQUIVADO', arquivadoEm: '2026-11-18T15:00:00Z' }),
      )
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockResolvedValue(COM_EVOLUCAO)
      renderDetalhe()

      expect(
        await screen.findByText('Arquivado em 18 nov', { selector: '.objetivo-evolucao__legenda' }),
      ).toBeInTheDocument()
    })

    it('salvar no drawer de edição relê a evolução', async () => {
      vi.mocked(objetivoApi.obterEvolucaoObjetivo).mockResolvedValue(COM_EVOLUCAO)
      vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo({ titulo: 'Passar na prova' }))
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')
      await screen.findByRole('table', { name: 'Minutos concluídos por dia' })

      await user.click(screen.getByRole('link', { name: /editar/i }))
      const campo = await screen.findByLabelText('Título')
      await user.clear(campo)
      await user.type(campo, 'Passar na prova')
      await user.click(screen.getByRole('button', { name: 'Salvar' }))

      await waitFor(() => {
        expect(objetivoApi.obterEvolucaoObjetivo).toHaveBeenCalledTimes(2)
      })
    })

    it('trocar de objetivo busca a evolução do novo id', async () => {
      const user = userEvent.setup()
      renderDetalhe()
      await h1('Passar na certificação')

      await user.click(screen.getByRole('link', { name: 'Ir para o outro' }))

      await waitFor(() => {
        expect(objetivoApi.obterEvolucaoObjetivo).toHaveBeenCalledWith('obj-2')
      })
    })
  })

  describe('cabeçalho de detalhe com cartão de destaque (#200)', () => {
    it('mostra o percentual concluído e o prazo no cartão, junto do badge', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({
          prazo: adicionarDiasIso(dataHojeIso(), 3),
          progresso: { minutosConcluidos: 60, minutosTotais: 100, percentual: 60 },
        }),
      )
      renderDetalhe()

      await h1('Passar na certificação')
      const cartao = document.querySelector('.page-header__destaque') as HTMLElement
      expect(cartao).toHaveTextContent('60% concluído')
      expect(cartao).toHaveTextContent(/faltam 3 dias/)
      expect(document.querySelector('.page-header__titulo-linha .badge')).toHaveTextContent('Ativo')
    })

    it('sem progresso calculado omite o percentual e mantém título, badge e ações', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ progresso: null }))
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.queryByText(/% concluído/)).not.toBeInTheDocument()
      expect(screen.getByText('Ativo', { selector: '.badge' })).toBeInTheDocument()
      expect(screen.getByRole('link', { name: /editar/i })).toBeInTheDocument()
    })

    it('arquivado mostra o badge do estado e só oferece Reabrir', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ status: 'ARQUIVADO' }))
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.getByText('Arquivado', { selector: '.badge' })).toBeInTheDocument()
      expect(await itensDoMenu()).toEqual(['Reabrir'])
    })

    it('erro ao carregar mostra o alerta, Tentar de novo e Voltar, sem o cartão', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockRejectedValue(new ApiError(500, 'Falha ao carregar o objetivo'))
      renderDetalhe()

      expect(await screen.findByRole('alert')).toHaveTextContent('Falha ao carregar o objetivo')
      expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
      expect(screen.getByRole('link', { name: /voltar a objetivos/i })).toBeInTheDocument()
      expect(document.querySelector('.page-header__destaque')).toBeNull()
    })

    it('Tentar de novo busca o objetivo outra vez e mostra o cabeçalho', async () => {
      vi.mocked(objetivoApi.buscarObjetivo)
        .mockRejectedValueOnce(new ApiError(500, 'Falha'))
        .mockResolvedValueOnce(objetivo())
      const user = userEvent.setup()
      renderDetalhe()

      await user.click(await screen.findByRole('button', { name: 'Tentar de novo' }))

      await h1('Passar na certificação')
      expect(objetivoApi.buscarObjetivo).toHaveBeenCalledTimes(2)
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('o link Voltar aparece uma única vez quando o objetivo carregou', async () => {
      renderDetalhe()

      await h1('Passar na certificação')
      expect(screen.getAllByRole('link', { name: /voltar a objetivos/i })).toHaveLength(1)
    })

    it('concluído mostra o percentual no cartão sem destacar prazo vencido', async () => {
      vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
        objetivo({
          status: 'CONCLUIDO',
          concluidoEm: '2026-11-12T15:00:00Z',
          progresso: { minutosConcluidos: 100, minutosTotais: 100, percentual: 100 },
        }),
      )
      renderDetalhe()

      await h1('Passar na certificação')
      expect(document.querySelector('.page-header__destaque')).toHaveTextContent('100% concluído')
    })
  })
})
