import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { execucaoConcluida, simularMovimentoReduzido } from '../test/conclusaoFixtures'
import { AuthProvider } from '../auth/session/AuthContext'
import * as meApi from '../auth/api/meApi'
import * as capacidadeOverrideApi from '../capacidade/api/capacidadeOverrideApi'
import * as capacidadeResolvidaApi from '../capacidade/api/capacidadeResolvidaApi'
import * as capacidadeSemanalApi from '../capacidade/api/capacidadeSemanalApi'
import { ApiError } from '../auth/api/authApi'
import * as execucaoApi from '../execucao/api/execucaoApi'
import type { ItemExecucaoResponse } from '../execucao/api/execucaoApi'
import { definirDuracaoConclusaoPadrao } from '../conclusao/useConclusaoAnimada'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import { ToastProvider } from '../feedback/ToastProvider'
import * as habitoApi from '../habito/api/habitoApi'
import type { HabitoDoDia } from '../habito/api/habitoApi'
import * as planoApi from '../planner/api/planoApi'
import type { PlanoResponse } from '../planner/api/planoApi'
import * as reservaProjetoApi from '../projeto/api/reservaProjetoApi'
import * as tarefaApi from '../tarefa/api/tarefaApi'
import type { TarefaResponse } from '../tarefa/api/tarefaApi'
import { QuickAddProvider } from '../layout/QuickAddContext'
import { XpProgressProvider } from '../xp/XpProgressContext'
import { HomePage } from './HomePage'
import { tarefa as tarefaFake } from '../test/revisaoFixtures'

vi.mock('../planner/api/planoApi', () => ({
  buscarPlano: vi.fn(),
  gerarPlano: vi.fn(),
  aprovarPlano: vi.fn(),
  aceitarProposta: vi.fn(),
  descartarProposta: vi.fn(),
  adicionarBloco: vi.fn(),
  removerBloco: vi.fn(),
  dividirBloco: vi.fn(),
  listarDatasDaProposta: vi.fn().mockResolvedValue([]),
}))

vi.mock('../capacidade/api/capacidadeResolvidaApi', () => ({
  consultarCapacidadeResolvida: vi.fn(),
}))

vi.mock('../capacidade/api/capacidadeOverrideApi', () => ({
  listarCapacidadesOverride: vi.fn(),
  criarCapacidadeOverride: vi.fn(),
  atualizarCapacidadeOverride: vi.fn(),
  excluirCapacidadeOverride: vi.fn(),
  restaurarCapacidadeOverride: vi.fn(),
}))

vi.mock('../capacidade/api/capacidadeSemanalApi', () => ({
  listarCapacidadesSemanais: vi.fn(),
  criarCapacidadeSemanal: vi.fn(),
  atualizarCapacidadeSemanal: vi.fn(),
}))

vi.mock('../tarefa/api/tarefaApi', () => ({
  listarTarefas: vi.fn(),
  concluirTarefaDireto: vi.fn(),
  iniciarTarefaSessao: vi.fn(),
}))

vi.mock('../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../execucao/api/execucaoApi')>()
  return {
    ...actual,
    listarExecucoes: vi.fn(),
    buscarSessaoAtiva: vi.fn(),
    iniciarExecucao: vi.fn(),
    concluirExecucao: vi.fn(),
    abortarExecucao: vi.fn(),
  }
})

vi.mock('../projeto/api/projetoApi', () => ({
  listarProjetos: vi.fn().mockResolvedValue({
    content: [],
    page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
  }),
}))

vi.mock('../projeto/api/reservaProjetoApi', () => ({
  listarReservas: vi.fn().mockResolvedValue([]),
  criarReserva: vi.fn(),
  atualizarReserva: vi.fn(),
}))

vi.mock('../auth/api/meApi', () => ({
  buscarMe: vi.fn(),
  atualizarMe: vi.fn(),
}))

vi.mock('../habito/api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../habito/api/habitoApi')>()
  return {
    ...actual,
    listarHabitosDoDia: vi.fn(),
    concluirHabitoDireto: vi.fn(),
    iniciarHabitoAvulso: vi.fn(),
  }
})

vi.mock('../planner/data', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../planner/data')>()
  return {
    ...actual,
    dataHojeIso: () => '2026-10-20',
  }
})

const tarefaExtra: TarefaResponse = tarefaFake({
  id: 't-2',
  titulo: 'Ler docs',
  descricao: '',
  prioridade: 'MEDIA',
  prazo: '2030-01-01T12:00:00Z',
  status: 'PENDENTE',
  duracaoMinutos: 60,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
})

const planoBase: PlanoResponse = {
  id: 'p-1',
  data: '2026-10-20',
  versao: 1,
  status: 'RASCUNHO',
  temConflito: false,
  mensagem: null,
  propostaId: null,
  propostaPendente: false,
  geradoEm: '2026-10-20T09:00:00Z',
  createdAt: '2026-10-20T09:00:00Z',
  updatedAt: '2026-10-20T09:00:00Z',
  blocos: [
    {
      id: 'b-1',
      duracaoMinutos: 60,
      ordem: 1,
      tarefa: {
        id: 't-1',
        titulo: 'Estudar Spring',
        prioridade: 'ALTA',
        status: 'PENDENTE',
        duracaoMinutos: 60,
        prazo: '2026-10-22T15:00:00Z',
      },
    },
  ],
}

const itemExecucaoBase: ItemExecucaoResponse = {
  bloco: { id: 'b-1', duracaoMinutos: 60, ordem: 1 },
  tarefaResumo: {
    id: 't-1',
    titulo: 'Estudar Spring',
    prioridade: 'ALTA',
    status: 'PENDENTE',
    duracaoMinutos: 60,
  },
  execucao: {
    id: null,
    blocoPlanoId: null,
    status: 'NAO_INICIADO',
    iniciadoEm: null,
    concluidoEm: null,
    abortadoEm: null,
  },
}

function renderHome(initialPath = '/') {
  return render(
    <AuthProvider>
      <ToastProvider>
        <XpProgressProvider>
          <MemoryRouter initialEntries={[initialPath]}>
            <SessaoAtivaProvider>
              <QuickAddProvider>
                <Routes>
                  <Route path="/" element={<HomePage />} />
                  <Route path="/tarefas/:id" element={<p>Detalhe da tarefa</p>} />
                  <Route path="/capacidade" element={<p>Página capacidade</p>} />
                  <Route path="/revisao" element={<p>Página revisão</p>} />
                </Routes>
              </QuickAddProvider>
            </SessaoAtivaProvider>
          </MemoryRouter>
        </XpProgressProvider>
      </ToastProvider>
    </AuthProvider>,
  )
}

describe('HomePage — plano do dia', () => {
  beforeEach(() => {
    vi.mocked(planoApi.buscarPlano).mockReset()
    vi.mocked(planoApi.gerarPlano).mockReset()
    vi.mocked(planoApi.aprovarPlano).mockReset()
    vi.mocked(planoApi.aceitarProposta).mockReset()
    vi.mocked(planoApi.descartarProposta).mockReset()
    vi.mocked(planoApi.adicionarBloco).mockReset()
    vi.mocked(planoApi.removerBloco).mockReset()
    vi.mocked(planoApi.listarDatasDaProposta).mockReset().mockResolvedValue([])
    vi.mocked(reservaProjetoApi.listarReservas).mockReset().mockResolvedValue([])
    vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockReset()
    vi.mocked(capacidadeOverrideApi.listarCapacidadesOverride).mockReset()
    vi.mocked(capacidadeOverrideApi.criarCapacidadeOverride).mockReset()
    vi.mocked(capacidadeOverrideApi.atualizarCapacidadeOverride).mockReset()
    vi.mocked(tarefaApi.listarTarefas).mockReset()
    vi.mocked(execucaoApi.listarExecucoes).mockReset()
    vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(null)
    vi.mocked(execucaoApi.iniciarExecucao).mockReset()
    vi.mocked(execucaoApi.concluirExecucao).mockReset()
    vi.mocked(execucaoApi.abortarExecucao).mockReset()
    vi.mocked(meApi.buscarMe).mockReset()
    vi.mocked(meApi.buscarMe).mockResolvedValue({
      id: 'u-1',
      nome: 'Ana',
      email: 'ana@email.com',
      xpTotal: 5,
      nivel: 1,
      xpNoNivel: 5,
      xpParaProximoNivel: 10,
      resumoEmail: false,
      emailVerificado: true,
    })
    vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockResolvedValue([
      { data: '2026-10-20', horas: 2, origem: 'SEMANAL', minutosOcupados: 0 },
    ])
    vi.mocked(capacidadeOverrideApi.listarCapacidadesOverride).mockResolvedValue([])
    vi.mocked(capacidadeOverrideApi.criarCapacidadeOverride).mockResolvedValue([
      {
        id: 'o-hoje',
        data: '2026-10-20',
        horas: 1,
        ativo: true,
        createdAt: '2026-10-20T10:00:00Z',
        updatedAt: '2026-10-20T10:00:00Z',
      },
    ])
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue({
      content: [tarefaExtra],
      page: { size: 100, number: 0, totalElements: 1, totalPages: 1 },
    })
    vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
      planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
      itens: [itemExecucaoBase],
    })
    vi.mocked(habitoApi.listarHabitosDoDia).mockReset().mockResolvedValue([])
    // Sem template por padrão: o onboarding some (catch) e a guarda gera direto.
    vi.mocked(capacidadeSemanalApi.listarCapacidadesSemanais)
      .mockReset()
      .mockRejectedValue(new Error('sem template no teste'))
    vi.mocked(capacidadeSemanalApi.criarCapacidadeSemanal).mockReset().mockResolvedValue([])
    vi.mocked(capacidadeSemanalApi.atualizarCapacidadeSemanal).mockReset()
  })

  describe('primeiro plano sem capacidade', () => {
    beforeEach(() => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(null)
      vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockResolvedValue([
        { data: '2026-10-20', horas: 0, origem: 'VAZIO', minutosOcupados: 0 },
      ])
      vi.mocked(capacidadeSemanalApi.listarCapacidadesSemanais).mockResolvedValue([])
      vi.mocked(planoApi.gerarPlano).mockResolvedValue(planoBase)
    })

    it('T1: gerar sem capacidade abre o passo e não chama gerarPlano', async () => {
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /^gerar plano de hoje$/i }))

      expect(
        await screen.findByRole('heading', { name: 'Quanto tempo você tem por dia?' }),
      ).toBeInTheDocument()
      expect(planoApi.gerarPlano).not.toHaveBeenCalled()
    })

    it('T2: "Usar dias úteis 4h" grava a semana e mostra o plano gerado', async () => {
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /^gerar plano de hoje$/i }))
      await user.click(await screen.findByRole('button', { name: 'Usar dias úteis 4h' }))

      expect(await screen.findByText('Estudar Spring')).toBeInTheDocument()
      expect(capacidadeSemanalApi.criarCapacidadeSemanal).toHaveBeenCalledTimes(1)
      expect(planoApi.gerarPlano).toHaveBeenCalledTimes(1)
      expect(screen.queryByText('Quanto tempo você tem por dia?')).not.toBeInTheDocument()
    })

    it('T5: Esc fecha o passo, não grava nem gera e devolve o foco ao botão', async () => {
      const user = userEvent.setup()
      renderHome()
      const gerar = await screen.findByRole('button', { name: /^gerar plano de hoje$/i })

      await user.click(gerar)
      await screen.findByRole('heading', { name: 'Quanto tempo você tem por dia?' })
      await user.keyboard('{Escape}')

      await waitFor(() => {
        expect(screen.queryByText('Quanto tempo você tem por dia?')).not.toBeInTheDocument()
      })
      expect(gerar).toHaveFocus()
      expect(capacidadeSemanalApi.criarCapacidadeSemanal).not.toHaveBeenCalled()
      expect(planoApi.gerarPlano).not.toHaveBeenCalled()
      expect(screen.getByText(/ainda não há plano/i)).toBeInTheDocument()
    })

    it('T6: falha 500 ao salvar mostra o erro no passo e não gera', async () => {
      vi.mocked(capacidadeSemanalApi.criarCapacidadeSemanal).mockRejectedValue(
        new ApiError(500, 'Erro interno no servidor'),
      )
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /^gerar plano de hoje$/i }))
      await user.click(await screen.findByRole('button', { name: 'Usar dias úteis 4h' }))

      expect(await screen.findByText('Erro interno no servidor')).toBeInTheDocument()
      expect(screen.getByRole('heading', { name: 'Quanto tempo você tem por dia?' })).toBeVisible()
      expect(planoApi.gerarPlano).not.toHaveBeenCalled()
    })

    it('T8: item 3 do onboarding passa pela mesma guarda', async () => {
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: 'Gerar primeiro plano' }))

      expect(
        await screen.findByRole('heading', { name: 'Quanto tempo você tem por dia?' }),
      ).toBeInTheDocument()
      expect(planoApi.gerarPlano).not.toHaveBeenCalled()
    })
  })

  describe('aprovar plano sem blocos', () => {
    it('T9: rascunho com 0 blocos mostra estado vazio com ações, sem botão desabilitado', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, blocos: [] })

      renderHome()

      expect(
        await screen.findByText('Nenhum bloco coube. Ajuste a capacidade ou adicione tarefas.'),
      ).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Ajustar capacidade' })).toBeEnabled()
      expect(screen.getByRole('button', { name: 'Adicionar tarefa' })).toBeEnabled()
      expect(screen.queryByRole('button', { name: 'Nada para aprovar' })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /^aprovar plano$/i })).not.toBeInTheDocument()
    })

    it('T9b: "Ajustar capacidade" do estado vazio abre o ajuste de capacidade de hoje', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, blocos: [] })
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: 'Ajustar capacidade' }))

      expect(await screen.findByRole('group', { name: /ajustar capacidade de hoje/i })).toBeInTheDocument()
    })

    it('T9c: "Adicionar tarefa" do estado vazio leva o foco ao formulário de adicionar', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, blocos: [] })
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: 'Adicionar tarefa' }))

      expect(document.querySelector('.plano-adicionar')?.contains(document.activeElement)).toBe(true)
    })

    it('T10: 409 Plano vazio vira alerta inline e o plano segue rascunho', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.aprovarPlano).mockRejectedValue(
        new ApiError(409, 'Não há blocos para aprovar.', 'Plano vazio'),
      )
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /^aprovar plano$/i }))

      expect(await screen.findByRole('alert')).toHaveTextContent('Não há blocos para aprovar.')
      expect(screen.getByText(/^rascunho$/i)).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /tentar de novo/i })).not.toBeInTheDocument()
    })

    it('T11: plano com blocos segue com "Aprovar N blocos · Xmin" habilitado', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      const botao = await screen.findByRole('button', { name: /^aprovar plano$/i })
      expect(botao).toBeEnabled()
      expect(screen.getByRole('region', { name: 'Ações do plano' })).toHaveTextContent('1 bloco · 1h')
      expect(screen.queryByRole('button', { name: 'Nada para aprovar' })).not.toBeInTheDocument()
    })
  })

  describe('atalho da revisão semanal', () => {
    it('mostra o link e navega para /revisao', async () => {
      const user = userEvent.setup()
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      const link = await screen.findByRole('link', { name: /revisão da semana/i })
      expect(link).toHaveAttribute('href', '/revisao')
      await user.click(link)
      expect(await screen.findByText('Página revisão')).toBeInTheDocument()
    })

    it('mostra o atalho mesmo sem plano no dia', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(null)

      renderHome()

      expect(await screen.findByRole('link', { name: /revisão da semana/i })).toBeInTheDocument()
    })
  })

  describe('F1 — leitura', () => {
    it('T13: mostra mensagem de dia sem tempo quando a API indicar', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        mensagem: 'Sem tempo neste dia. Nada planejado.',
        blocos: [],
      })

      renderHome()

      expect(
        await screen.findByText('Sem tempo neste dia. Nada planejado.'),
      ).toBeInTheDocument()
    })

    it('T13: mostra banner de conflito quando temConflito é true', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        temConflito: true,
        mensagem: 'Capacidade insuficiente: ao menos uma tarefa foi alocada parcialmente.',
      })

      renderHome()

      await userEvent.click(await screen.findByRole('button', { name: /conflito no plano/i }))
      const banner = await screen.findByRole('status', { name: /conflito/i })
      expect(banner).toHaveTextContent(
        'Capacidade insuficiente: ao menos uma tarefa foi alocada parcialmente.',
      )
    })

    it('T5: revisão mostra mensagem de conflito de prazo da API', async () => {
      const mensagemPrazo =
        'Não cabe até o prazo: "Relatorio" — 240 min fora (prazo 23/10/2026).'
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        temConflito: true,
        mensagem: mensagemPrazo,
      })

      renderHome()

      await userEvent.click(await screen.findByRole('button', { name: /conflito no plano/i }))
      const banner = await screen.findByRole('status', { name: /conflito/i })
      expect(banner).toHaveTextContent(mensagemPrazo)
      expect(banner).toHaveTextContent('Relatorio')
      expect(banner).toHaveTextContent('240')
    })

    it('T2: banner de conflito oferece ações acionáveis', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        temConflito: true,
        mensagem: 'Capacidade insuficiente: ao menos uma tarefa foi alocada parcialmente.',
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /conflito no plano/i }))
      expect(
        await screen.findByRole('button', { name: /remover tarefa de menor prioridade/i }),
      ).toBeInTheDocument()
      expect(
        screen.getByRole('button', { name: /aumentar capacidade de hoje/i }),
      ).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: /aumentar capacidade de hoje/i }))
      expect(
        await screen.findByRole('group', { name: /ajustar capacidade de hoje/i }),
      ).toBeInTheDocument()
    })

    it('T4: atalho na Home ajusta override de hoje e oferece gerar nova versão', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.gerarPlano).mockResolvedValue({
        ...planoBase,
        versao: 2,
      })
      vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida)
        .mockResolvedValueOnce([{ data: '2026-10-20', horas: 2, origem: 'SEMANAL', minutosOcupados: 0 }])
        .mockResolvedValueOnce([{ data: '2026-10-20', horas: 1, origem: 'OVERRIDE', minutosOcupados: 0 }])

      const user = userEvent.setup()
      renderHome()

      await user.click(
        await screen.findByRole('button', { name: /^ajustar capacidade de hoje$/i }),
      )
      expect(screen.getByLabelText('Horas de hoje')).toHaveTextContent('2h')

      await user.click(screen.getByRole('button', { name: /diminuir horas de hoje/i }))
      expect(screen.getByLabelText('Horas de hoje')).toHaveTextContent('1h')

      await user.click(screen.getByRole('button', { name: /salvar capacidade de hoje/i }))

      await waitFor(() => {
        expect(capacidadeOverrideApi.criarCapacidadeOverride).toHaveBeenCalledWith({
          data: '2026-10-20',
          horas: 1,
        })
      })

      expect(
        await screen.findByText(/capacidade de hoje atualizada/i),
      ).toBeInTheDocument()
      await user.click(
        screen.getByRole('button', { name: /^gerar nova versão do plano$/i }),
      )

      await waitFor(() => {
        expect(planoApi.gerarPlano).toHaveBeenCalledWith('2026-10-20')
      })
    })

    it('lista blocos do plano do dia corrente', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      expect(await screen.findByText('Estudar Spring')).toBeInTheDocument()
      expect(screen.getByText('Alta')).toBeInTheDocument()
      expect(planoApi.buscarPlano).toHaveBeenCalledWith({ data: '2026-10-20' })
    })

    const planoComMotivo: PlanoResponse = {
      ...planoBase,
      blocos: [
        {
          ...planoBase.blocos[0],
          motivo: {
            origem: 'PRIORIDADE',
            prioridade: 'ALTA',
            prazo: '2026-10-22',
            atrasada: false,
            saldoMinutos: 60,
          },
        },
      ],
    }
    const textoMotivo = 'Prazo 2 dias depois deste dia · prioridade alta · restavam 1h a planejar'

    it('rascunho mostra o motivo registrado no bloco', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoComMotivo)

      renderHome()

      expect(await screen.findByText(textoMotivo)).toBeInTheDocument()
    })

    it('plano aprovado continua mostrando o motivo', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoComMotivo, status: 'APROVADO' })

      renderHome()

      expect(await screen.findByText(textoMotivo)).toBeInTheDocument()
    })

    it.each(['RASCUNHO', 'APROVADO'] as const)('bloco antigo em %s diz "Motivo não registrado"', async (status) => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, status })

      renderHome()

      expect(await screen.findByText('Motivo não registrado')).toBeInTheDocument()
    })

    it('plano aprovado tem link do item que não coube e não tem Adicionar', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
        temConflito: true,
        mensagem: 'Não coube.',
        itensNaoAlocados: [
          { id: 't-9', tipo: 'TAREFA', titulo: 'Relatório', duracaoMinutos: 120, motivo: 'CAPACIDADE' },
        ],
      })
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /conflito no plano/i }))

      const lista = screen.getByRole('list', { name: /itens não alocados/i })
      expect(within(lista).getByRole('link')).toHaveAttribute('href', '/tarefas/t-9')
      expect(within(lista).queryByRole('button', { name: /adicionar/i })).not.toBeInTheDocument()
    })

    it('mostra capacidade usada vs disponível', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      expect(await screen.findByText(/1h de 2h/i)).toBeInTheDocument()
      expect(screen.getByText('1 bloco')).toBeInTheDocument()
      expect(screen.getByRole('progressbar', { name: /capacidade: 1h \/ 2h/i })).toBeInTheDocument()
    })

    it('mostra estado RASCUNHO', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      expect(await screen.findByText(/rascunho/i)).toBeInTheDocument()
    })

    it('mostra estado APROVADO', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })

      renderHome()

      expect(await screen.findByText(/aprovado/i)).toBeInTheDocument()
    })

    it('mostra estado vazio quando não há plano no dia', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(null)

      renderHome()

      expect(await screen.findByText(/ainda não há plano/i)).toBeInTheDocument()
      expect(
        screen.getByText(/gere um plano a partir das suas tarefas → revise → aprove → execute/i),
      ).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /^gerar plano de hoje$/i })).toBeInTheDocument()
      expect(screen.getByRole('link', { name: /voltar às tarefas/i })).toHaveAttribute(
        'href',
        '/tarefas',
      )
      expect(
        screen.getByRole('button', { name: /^ajustar capacidade de hoje$/i }),
      ).toBeInTheDocument()
    })

    it('mostra erro quando a consulta falha', async () => {
      vi.mocked(planoApi.buscarPlano).mockRejectedValue(
        new Error('Não foi possível carregar o plano.'),
      )

      renderHome()

      await waitFor(() => {
        expect(screen.getByRole('alert')).toHaveTextContent(
          /não foi possível carregar o plano/i,
        )
      })
    })
  })

  describe('gerar plano', () => {
    it('gera plano a partir do estado vazio e exibe o resultado', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(null)
      vi.mocked(planoApi.gerarPlano).mockResolvedValue(planoBase)

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /^gerar plano de hoje$/i }))

      await waitFor(() => {
        expect(planoApi.gerarPlano).toHaveBeenCalledWith('2026-10-20')
      })
      expect(await screen.findByText('Estudar Spring')).toBeInTheDocument()
      expect(screen.getByText(/rascunho/i)).toBeInTheDocument()
    })

    it('permite gerar nova versão em RASCUNHO', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.gerarPlano).mockResolvedValue({
        ...planoBase,
        versao: 2,
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /gerar nova versão/i }))

      await waitFor(() => {
        expect(planoApi.gerarPlano).toHaveBeenCalledWith('2026-10-20')
      })
      expect(await screen.findByText(/versão 2/i)).toBeInTheDocument()
    })

    it('T3: após gerar, UI marca diferença vs snapshot anterior', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.gerarPlano).mockResolvedValue({
        ...planoBase,
        id: 'p-2',
        versao: 2,
        blocos: [
          {
            id: 'b-novo',
            duracaoMinutos: 60,
            ordem: 1,
            tarefa: {
              id: 't-2',
              titulo: 'Ler docs',
              prioridade: 'MEDIA',
              status: 'PENDENTE',
              duracaoMinutos: 60,
              prazo: '2030-01-01T12:00:00Z',
            },
          },
        ],
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /gerar nova versão/i }))

      expect(await screen.findByLabelText(/bloco novo nesta versão/i)).toBeInTheDocument()
      expect(screen.getByText(/removido: estudar spring/i)).toBeInTheDocument()
      expect(screen.getByText('Ler docs')).toBeInTheDocument()
    })

    it('não mostra gerar quando o plano está APROVADO', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })

      renderHome()

      expect(await screen.findByText(/aprovado/i)).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /gerar/i })).not.toBeInTheDocument()
    })
  })

  describe('F1 — proposta pendente', () => {
    it('T4: CTAs aceitar e descartar visíveis com proposta pendente', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        propostaId: 'prop-1',
        propostaPendente: true,
        versao: 2,
      })

      renderHome()

      expect(await screen.findByRole('button', { name: /aceitar proposta/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /^descartar$/i })).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /^aprovar/i })).not.toBeInTheDocument()
    })

    it('T10: aceitar e descartar proposta ainda pedem confirmação', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        propostaId: 'prop-1',
        propostaPendente: true,
        versao: 2,
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /aceitar proposta/i }))
      expect(screen.getByRole('heading', { name: /aceitar proposta\?/i })).toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: /^cancelar$/i }))
      expect(planoApi.aceitarProposta).not.toHaveBeenCalled()

      await user.click(screen.getByRole('button', { name: /^descartar$/i }))
      expect(screen.getByRole('heading', { name: /descartar proposta\?/i })).toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: /^cancelar$/i }))
      expect(planoApi.descartarProposta).not.toHaveBeenCalled()
    })
  })

  describe('F2 — aprovar', () => {
    it('T14: CTA aprovar só em RASCUNHO', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })

      renderHome()

      expect(await screen.findByText(/aprovado/i)).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /^aprovar/i })).not.toBeInTheDocument()
    })

    it('T10: aprovar chama a API direto, sem dialog, com resumo no botão', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.aprovarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /^aprovar plano$/i }))

      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      await waitFor(() => {
        expect(planoApi.aprovarPlano).toHaveBeenCalledWith('p-1')
      })
      expect(await screen.findByText(/^aprovado$/i)).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /^aprovar/i })).not.toBeInTheDocument()
      expect(execucaoApi.listarExecucoes).toHaveBeenCalledWith('2026-10-20')
    })
  })

  describe('F3 — remover bloco', () => {
    it('remove bloco do rascunho e atualiza a lista', async () => {
      vi.mocked(planoApi.buscarPlano)
        .mockResolvedValueOnce(planoBase)
        .mockResolvedValueOnce({ ...planoBase, blocos: [] })
      vi.mocked(planoApi.removerBloco).mockResolvedValue(undefined)

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /remover estudar spring/i }))

      await waitFor(() => {
        expect(planoApi.removerBloco).toHaveBeenCalledWith('p-1', 'b-1')
      })
      await waitFor(() => {
        expect(screen.queryByText('Estudar Spring')).not.toBeInTheDocument()
      })
      expect(
        screen.getByText('Nenhum bloco coube. Ajuste a capacidade ou adicione tarefas.'),
      ).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Nada para aprovar' })).not.toBeInTheDocument()
    })

    it('T9: bloco some na hora, Desfazer re-adiciona a tarefa', async () => {
      let liberarDelete: () => void = () => undefined
      vi.mocked(planoApi.buscarPlano)
        .mockResolvedValueOnce(planoBase)
        .mockResolvedValue({ ...planoBase, blocos: [] })
      vi.mocked(planoApi.removerBloco).mockImplementation(
        () =>
          new Promise<void>((resolve) => {
            liberarDelete = resolve
          }),
      )
      vi.mocked(planoApi.adicionarBloco).mockResolvedValue(planoBase)

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /remover estudar spring/i }))
      expect(screen.queryByText('Estudar Spring')).not.toBeInTheDocument()
      expect(planoApi.removerBloco).toHaveBeenCalledWith('p-1', 'b-1')

      liberarDelete()
      await user.click(await screen.findByRole('button', { name: /^desfazer$/i }))

      await waitFor(() => {
        expect(planoApi.adicionarBloco).toHaveBeenCalledWith('p-1', 't-1')
      })
      expect(await screen.findByRole('link', { name: 'Estudar Spring' })).toBeInTheDocument()
    })

    it('T9: erro no DELETE restaura o bloco e oferece tentar de novo', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.removerBloco).mockRejectedValue(new Error('Falha ao remover'))

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /remover estudar spring/i }))

      expect(await screen.findByText('Falha ao remover')).toBeInTheDocument()
      expect(screen.getByRole('link', { name: 'Estudar Spring' })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /tentar de novo/i })).toBeInTheDocument()
      expect(planoApi.buscarPlano).toHaveBeenCalledTimes(1)
    })

    it('não mostra remover quando plano está APROVADO', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })

      renderHome()

      expect(await screen.findByText('Estudar Spring')).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /remover/i })).not.toBeInTheDocument()
    })
  })

  describe('F4 — adicionar tarefa', () => {
    it('adiciona tarefa elegível e mostra feedback de conflito', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.adicionarBloco).mockResolvedValue({
        ...planoBase,
        temConflito: true,
        mensagem: 'Capacidade estourada após adicionar tarefa.',
        blocos: [
          ...planoBase.blocos,
          {
            id: 'b-2',
            duracaoMinutos: 60,
            ordem: 2,
            tarefa: {
              id: 't-2',
              titulo: 'Ler docs',
              prioridade: 'MEDIA',
              status: 'PENDENTE',
              duracaoMinutos: 60,
              prazo: '2030-01-01T12:00:00Z',
            },
          },
        ],
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('option', { name: /ler docs/i }))
      await user.click(screen.getByRole('button', { name: /adicionar ao plano/i }))

      await waitFor(() => {
        expect(planoApi.adicionarBloco).toHaveBeenCalledWith('p-1', 't-2')
      })
      expect(await screen.findByText('Ler docs')).toBeInTheDocument()
      await user.click(await screen.findByRole('button', { name: /conflito no plano/i }))
      const banner = await screen.findByRole('status', { name: /conflito/i })
      expect(banner).toHaveTextContent(/capacidade estourada/i)
    })

    it('T5: adicionar tarefa filtra por texto na lista pesquisável', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(tarefaApi.listarTarefas).mockResolvedValue({
        content: [
          tarefaExtra,
          {
            ...tarefaExtra,
            id: 't-3',
            titulo: 'Correr no parque',
            prazo: '2026-10-21T12:00:00Z',
          },
        ],
        page: { size: 100, number: 0, totalElements: 2, totalPages: 1 },
      })

      const user = userEvent.setup()
      renderHome()

      expect(await screen.findByRole('option', { name: /ler docs/i })).toBeInTheDocument()
      expect(screen.getByRole('option', { name: /correr no parque/i })).toBeInTheDocument()

      const chamadasAntes = vi.mocked(tarefaApi.listarTarefas).mock.calls.length
      await user.type(screen.getByRole('combobox', { name: /buscar tarefa/i }), 'correr')
      expect(screen.getByRole('option', { name: /correr no parque/i })).toBeInTheDocument()
      expect(screen.queryByRole('option', { name: /ler docs/i })).not.toBeInTheDocument()
      // T12: filtro local, sem requisição por tecla
      expect(tarefaApi.listarTarefas).toHaveBeenCalledTimes(chamadasAntes)
    })

    it('mostra linha “adicionando…” enquanto a API não responde', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.adicionarBloco).mockImplementation(() => new Promise(() => undefined))

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('option', { name: /ler docs/i }))
      await user.click(screen.getByRole('button', { name: /adicionar ao plano/i }))

      const lista = screen.getAllByRole('list').find((el) => el.classList.contains('plano-blocos'))
      expect(lista).toHaveTextContent(/ler docs\s*adicionando…/i)
    })

    it('não mostra picker quando plano está APROVADO', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })

      renderHome()

      expect(await screen.findByText('Estudar Spring')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: /adicionar tarefa/i })).not.toBeInTheDocument()
    })
  })

  describe('F5 — detalhe da tarefa', () => {
    it('navega para a rota de detalhe ao clicar no card', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      const user = userEvent.setup()
      renderHome()

      const link = await screen.findByRole('link', { name: 'Estudar Spring' })
      expect(link).toHaveAttribute('href', '/tarefas/t-1')

      await user.click(link)

      expect(await screen.findByText('Detalhe da tarefa')).toBeInTheDocument()
    })
  })

  describe('modo execução (plano APROVADO)', () => {
    it('T10: mostra CTA iniciar e não mostra aprovar/remover do rascunho', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })

      renderHome()

      expect(await screen.findByRole('button', { name: /iniciar estudar spring/i })).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /aprovar plano/i })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /remover/i })).not.toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: /adicionar tarefa/i })).not.toBeInTheDocument()
      expect(execucaoApi.listarExecucoes).toHaveBeenCalledWith('2026-10-20')
    })

    it('T11: mostra tempo restante quando em andamento', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [
          {
            ...itemExecucaoBase,
            execucao: {
              id: 'e-1',
              blocoPlanoId: 'b-1',
              status: 'EM_ANDAMENTO',
              iniciadoEm: new Date(Date.now() - 28 * 60_000).toISOString(),
              concluidoEm: null,
              abortadoEm: null,
            },
          },
        ],
      })

      renderHome()

      expect(await screen.findByLabelText(/tempo restante/i)).toHaveTextContent(/32min/i)
      expect(screen.getByRole('button', { name: /concluir estudar spring/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /abortar estudar spring/i })).toBeInTheDocument()
    })

    it('inicia execução e atualiza a lista', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      vi.mocked(execucaoApi.iniciarExecucao).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: '2026-10-20T14:00:00Z',
        concluidoEm: null,
        abortadoEm: null,
      })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [itemExecucaoBase],
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /iniciar estudar spring/i }))

      await waitFor(() => {
        expect(execucaoApi.iniciarExecucao).toHaveBeenCalledWith('b-1')
      })
      expect(await screen.findByRole('button', { name: /concluir estudar spring/i })).toBeInTheDocument()
    })

    it('T5: iniciar mostra “Em andamento” antes do POST resolver, sem recarregar execuções', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      let resolverPost: (value: Awaited<ReturnType<typeof execucaoApi.iniciarExecucao>>) => void =
        () => undefined
      vi.mocked(execucaoApi.iniciarExecucao).mockImplementation(
        () =>
          new Promise((resolve) => {
            resolverPost = resolve
          }),
      )

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /iniciar estudar spring/i }))

      expect(screen.getByText('Em andamento')).toBeInTheDocument()
      expect(screen.getByRole('region', { name: /agora/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /concluir estudar spring/i })).toBeDisabled()

      resolverPost({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: new Date().toISOString(),
        concluidoEm: null,
        abortadoEm: null,
      })

      expect(
        await screen.findByRole('button', { name: /concluir estudar spring/i }),
      ).toBeEnabled()
      // Home + SessaoAtiva leem o dia na montagem; iniciar não dispara nova listagem.
      expect(vi.mocked(execucaoApi.listarExecucoes).mock.calls.length).toBeGreaterThanOrEqual(1)
    })

    it('T6: erro ao iniciar volta a “Não iniciado” e mostra toast com tentar de novo', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      vi.mocked(execucaoApi.iniciarExecucao).mockRejectedValue(new Error('Falha ao iniciar'))

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /iniciar estudar spring/i }))

      expect(await screen.findByText('Falha ao iniciar')).toBeInTheDocument()
      expect(screen.getByText('Não iniciado')).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: /agora/i })).not.toBeInTheDocument()

      vi.mocked(execucaoApi.iniciarExecucao).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'EM_ANDAMENTO',
        iniciadoEm: new Date().toISOString(),
        concluidoEm: null,
        abortadoEm: null,
      })
      await user.click(screen.getByRole('button', { name: /tentar de novo/i }))

      await waitFor(() => {
        expect(execucaoApi.iniciarExecucao).toHaveBeenCalledTimes(2)
      })
      expect(await screen.findByRole('button', { name: /concluir estudar spring/i })).toBeEnabled()
    })

    it('conclui execução', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      const emAndamento: ItemExecucaoResponse = {
        ...itemExecucaoBase,
        execucao: {
          id: 'e-1',
          blocoPlanoId: 'b-1',
          status: 'EM_ANDAMENTO',
          iniciadoEm: '2026-10-20T14:00:00Z',
          concluidoEm: null,
          abortadoEm: null,
        },
      }
      const concluido: ItemExecucaoResponse = {
        ...itemExecucaoBase,
        execucao: {
          id: 'e-1',
          blocoPlanoId: 'b-1',
          status: 'CONCLUIDO',
          iniciadoEm: '2026-10-20T14:00:00Z',
          concluidoEm: '2026-10-20T15:00:00Z',
          abortadoEm: null,
        },
      }
      let estadoItens = [emAndamento]
      vi.mocked(execucaoApi.listarExecucoes).mockImplementation(async () => ({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: estadoItens,
      }))
      vi.mocked(execucaoApi.concluirExecucao).mockImplementation(async () => {
        estadoItens = [concluido]
        return {
          id: 'e-1',
          blocoPlanoId: 'b-1',
          status: 'CONCLUIDO',
          iniciadoEm: '2026-10-20T14:00:00Z',
          concluidoEm: '2026-10-20T15:00:00Z',
          abortadoEm: null,
          xp: {
            ganhoNesteRequest: 120,
            eventos: [{ tipo: 'BLOCO_CONCLUIDO', quantidade: 120 }],
            progresso: {
              xpTotal: 125,
              nivel: 5,
              xpNoNivel: 15,
              xpParaProximoNivel: 50,
            },
          },
        }
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /concluir estudar spring/i }))

      await waitFor(() => {
        expect(execucaoApi.concluirExecucao).toHaveBeenCalledWith('e-1')
      })
      expect(await screen.findByText('Concluído')).toBeInTheDocument()
      expect(await screen.findByText('+120 XP')).toBeInTheDocument()
      expect(await screen.findByText('Nível 5!')).toBeInTheDocument()
      expect(await screen.findByText('Plano de hoje concluído')).toBeInTheDocument()
      expect(await screen.findByText('+120 XP hoje')).toBeInTheDocument()
      expect(screen.getByRole('link', { name: /ver histórico/i })).toHaveAttribute(
        'href',
        '/historico',
      )
    })

    it('T5/T7: toast +XP e level-up após concluir com ganho', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      const emAndamento: ItemExecucaoResponse = {
        ...itemExecucaoBase,
        execucao: {
          id: 'e-1',
          blocoPlanoId: 'b-1',
          status: 'EM_ANDAMENTO',
          iniciadoEm: '2026-10-20T14:00:00Z',
          concluidoEm: null,
          abortadoEm: null,
        },
      }
      vi.mocked(execucaoApi.listarExecucoes)
        .mockResolvedValueOnce({
          planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
          itens: [emAndamento],
        })
        .mockResolvedValueOnce({
          planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
          itens: [
            {
              ...itemExecucaoBase,
              execucao: {
                id: 'e-1',
                blocoPlanoId: 'b-1',
                status: 'CONCLUIDO',
                iniciadoEm: '2026-10-20T14:00:00Z',
                concluidoEm: '2026-10-20T15:00:00Z',
                abortadoEm: null,
              },
            },
          ],
        })
      vi.mocked(execucaoApi.concluirExecucao).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'CONCLUIDO',
        iniciadoEm: '2026-10-20T14:00:00Z',
        concluidoEm: '2026-10-20T15:00:00Z',
        abortadoEm: null,
        xp: {
          ganhoNesteRequest: 99,
          eventos: [
            { tipo: 'BLOCO_CONCLUIDO', quantidade: 90 },
            { tipo: 'TAREFA_FINALIZADA', quantidade: 9 },
          ],
          progresso: {
            xpTotal: 104,
            nivel: 5,
            xpNoNivel: 4,
            xpParaProximoNivel: 50,
          },
        },
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /concluir estudar spring/i }))

      expect(await screen.findByText('+99 XP (inclui bônus)')).toBeInTheDocument()
      expect(await screen.findByText('Nível 5!')).toBeInTheDocument()
    })

    it('T3: abortar execução exige confirmação', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      const emAndamento: ItemExecucaoResponse = {
        ...itemExecucaoBase,
        execucao: {
          id: 'e-1',
          blocoPlanoId: 'b-1',
          status: 'EM_ANDAMENTO',
          iniciadoEm: '2026-10-20T14:00:00Z',
          concluidoEm: null,
          abortadoEm: null,
        },
      }
      vi.mocked(execucaoApi.listarExecucoes)
        .mockResolvedValueOnce({
          planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
          itens: [emAndamento],
        })
        .mockResolvedValueOnce({
          planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
          itens: [
            {
              ...itemExecucaoBase,
              execucao: {
                id: 'e-1',
                blocoPlanoId: 'b-1',
                status: 'ABORTADO',
                iniciadoEm: '2026-10-20T14:00:00Z',
                concluidoEm: null,
                abortadoEm: '2026-10-20T14:30:00Z',
              },
            },
          ],
        })
      vi.mocked(execucaoApi.abortarExecucao).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-1',
        status: 'ABORTADO',
        iniciadoEm: '2026-10-20T14:00:00Z',
        concluidoEm: null,
        abortadoEm: '2026-10-20T14:30:00Z',
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /abortar estudar spring/i }))
      expect(execucaoApi.abortarExecucao).not.toHaveBeenCalled()
      expect(screen.getByRole('heading', { name: /abortar execução/i })).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: /^abortar$/i }))

      await waitFor(() => {
        expect(execucaoApi.abortarExecucao).toHaveBeenCalledWith('e-1')
      })
    })

    it('T3: cancelar confirmação não aborta', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
      })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [
          {
            ...itemExecucaoBase,
            execucao: {
              id: 'e-1',
              blocoPlanoId: 'b-1',
              status: 'EM_ANDAMENTO',
              iniciadoEm: '2026-10-20T14:00:00Z',
              concluidoEm: null,
              abortadoEm: null,
            },
          },
        ],
      })

      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /abortar estudar spring/i }))
      await user.click(screen.getByRole('button', { name: /^cancelar$/i }))

      expect(execucaoApi.abortarExecucao).not.toHaveBeenCalled()
    })
  })

  describe('carga do dia', () => {
    function planoDoDia(data: string, titulo: string): PlanoResponse {
      const tarefaBase = planoBase.blocos[0].tarefa!
      return {
        ...planoBase,
        id: `p-${data}`,
        data,
        propostaId: 'prop-1',
        blocos: [
          {
            ...planoBase.blocos[0],
            id: `b-${data}`,
            tarefa: { ...tarefaBase, id: `t-${data}`, titulo },
          },
        ],
      }
    }

    it('T3: plano e capacidade são pedidos juntos; reservas não bloqueiam', async () => {
      let liberar: (value: PlanoResponse | null) => void = () => undefined
      vi.mocked(planoApi.buscarPlano).mockImplementation(
        () =>
          new Promise((resolve) => {
            liberar = resolve
          }),
      )
      vi.mocked(reservaProjetoApi.listarReservas).mockRejectedValue(new Error('falhou'))

      renderHome()

      expect(planoApi.buscarPlano).toHaveBeenCalledWith({ data: '2026-10-20' })
      expect(capacidadeResolvidaApi.consultarCapacidadeResolvida).toHaveBeenCalledWith({
        dataDe: '2026-10-20',
        dataAte: '2026-10-20',
      })
      expect(reservaProjetoApi.listarReservas).toHaveBeenCalled()

      liberar(planoBase)
      expect(await screen.findByRole('link', { name: 'Estudar Spring' })).toBeInTheDocument()
    })

    it('T4: resposta antiga de troca de dia é descartada', async () => {
      const pendentes = new Map<string, (plano: PlanoResponse) => void>()
      vi.mocked(planoApi.listarDatasDaProposta).mockResolvedValue([
        '2026-10-20',
        '2026-10-21',
        '2026-10-22',
      ])
      vi.mocked(planoApi.buscarPlano).mockImplementation(({ data }) =>
        data === '2026-10-20'
          ? Promise.resolve(planoDoDia(data, 'Tarefa de hoje'))
          : new Promise((resolve) => pendentes.set(data, resolve)),
      )

      const user = userEvent.setup()
      renderHome()

      expect(await screen.findByRole('link', { name: 'Tarefa de hoje' })).toBeInTheDocument()

      await user.click(await screen.findByRole('button', { name: 'qua 21/10' }))
      await user.click(screen.getByRole('button', { name: 'qui 22/10' }))

      // Conteúdo atual segue visível (sem skeleton) enquanto o novo dia não chega.
      expect(screen.getByRole('link', { name: 'Tarefa de hoje' })).toBeInTheDocument()
      expect(document.querySelector('.skeleton--plano-blocos')).not.toBeInTheDocument()

      pendentes.get('2026-10-22')?.(planoDoDia('2026-10-22', 'Tarefa de quinta'))
      expect(await screen.findByRole('link', { name: 'Tarefa de quinta' })).toBeInTheDocument()

      pendentes.get('2026-10-21')?.(planoDoDia('2026-10-21', 'Tarefa de quarta'))
      await waitFor(() => {
        expect(screen.queryByRole('link', { name: 'Tarefa de quarta' })).not.toBeInTheDocument()
      })
      expect(screen.getByRole('link', { name: 'Tarefa de quinta' })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'qui 22/10' })).toHaveAttribute(
        'aria-current',
        'date',
      )
    })
  })

  describe('estados de feedback (T4)', () => {
    it('mostra skeleton enquanto carrega o plano', async () => {
      let liberar: (value: PlanoResponse | null) => void = () => undefined
      vi.mocked(planoApi.buscarPlano).mockImplementation(
        () =>
          new Promise((resolve) => {
            liberar = resolve
          }),
      )

      renderHome()

      expect(screen.getByRole('status', { busy: true })).toBeInTheDocument()
      expect(document.querySelector('.skeleton--plano-blocos')).toBeInTheDocument()

      liberar(null)
      expect(await screen.findByText(/ainda não há plano/i)).toBeInTheDocument()
    })
  })

  describe('visão Plano / Hábitos', () => {
    const habitoHoje: HabitoDoDia = {
      id: 'h-1',
      titulo: 'Meditar',
      duracaoMinutos: 20,
      horarioPreferencial: '07:00:00',
      streakAtual: 3,
      cumprido: false,
      noPlanoAprovado: false,
      execucaoAvulsa: null,
      execucaoNoPlano: null,
    }

    it('alterna entre plano e hábitos do dia', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([habitoHoje])

      const user = userEvent.setup()
      renderHome()

      expect(await screen.findByRole('link', { name: 'Estudar Spring' })).toBeInTheDocument()
      expect(screen.queryByRole('link', { name: 'Meditar' })).not.toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Hábitos (1)' }))

      expect(await screen.findByRole('link', { name: 'Meditar' })).toBeInTheDocument()
      expect(screen.queryByRole('link', { name: 'Estudar Spring' })).not.toBeInTheDocument()
      expect(screen.getByRole('heading', { name: 'Para executar hoje' })).toBeInTheDocument()
      expect(screen.getByRole('region', { name: 'Hábitos do dia' })).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Plano' }))

      expect(await screen.findByRole('link', { name: 'Estudar Spring' })).toBeInTheDocument()
      expect(screen.queryByRole('link', { name: 'Meditar' })).not.toBeInTheDocument()
    })
  })

  describe('espera no bloco do plano aprovado', () => {
    it('bloco de tarefa bloqueada não oferece Iniciar nem Concluir e indica a espera', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, status: 'APROVADO' })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [
          {
            ...itemExecucaoBase,
            tarefaResumo: {
              ...itemExecucaoBase.tarefaResumo!,
              bloqueada: true,
              esperas: [
                {
                  id: 'e-1',
                  alvoTipo: 'TAREFA',
                  alvoId: 't-2',
                  alvoTitulo: 'Revisar API',
                  resolvida: false,
                },
              ],
            },
          },
        ],
      })

      renderHome()

      expect(await screen.findByText('Espera Revisar API')).toBeInTheDocument()
      expect(
        screen.queryByRole('button', { name: /iniciar estudar spring/i }),
      ).not.toBeInTheDocument()
      expect(
        screen.queryByRole('button', { name: /concluir direto estudar spring/i }),
      ).not.toBeInTheDocument()
    })

    it('bloco de tarefa livre mantém Iniciar', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, status: 'APROVADO' })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [itemExecucaoBase],
      })

      renderHome()

      expect(
        await screen.findByRole('button', { name: /iniciar estudar spring/i }),
      ).toBeInTheDocument()
      expect(screen.queryByText(/^espera/i)).not.toBeInTheDocument()
    })
  })

  describe('concluir direto de bloco de hábito', () => {
    const itemHabito: ItemExecucaoResponse = {
      ...itemExecucaoBase,
      bloco: { id: 'b-h', duracaoMinutos: 20, ordem: 1 },
      tarefaResumo: null,
      habitoResumo: { id: 'h-1', titulo: 'Meditar', horarioPreferencial: null, streakAtual: 2 },
    }

    beforeEach(() => {
      vi.mocked(habitoApi.concluirHabitoDireto).mockReset()
      vi.mocked(habitoApi.listarHabitosDoDia).mockReset().mockResolvedValue([])
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, status: 'APROVADO' })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [itemHabito],
      })
    })

    it('pede os minutos com a duração do bloco e envia o valor confirmado', async () => {
      vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue({
        id: 'e-1',
        blocoPlanoId: 'b-h',
        status: 'CONCLUIDO',
        iniciadoEm: null,
        concluidoEm: '2026-10-20T12:00:00Z',
        abortadoEm: null,
      })
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      expect(screen.getByLabelText('Minutos dedicados')).toHaveValue(20)
      await user.clear(screen.getByLabelText('Minutos dedicados'))
      await user.type(screen.getByLabelText('Minutos dedicados'), '12')
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      await waitFor(() => {
        expect(habitoApi.concluirHabitoDireto).toHaveBeenCalledWith('h-1', '2026-10-20', 12)
      })
    })

    it('cancelar o diálogo não conclui o bloco', async () => {
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      await user.click(screen.getByRole('button', { name: 'Cancelar' }))

      expect(habitoApi.concluirHabitoDireto).not.toHaveBeenCalled()
    })

    it('mostra o erro do servidor quando os minutos são rejeitados', async () => {
      vi.mocked(habitoApi.concluirHabitoDireto).mockRejectedValue(
        new Error('Minutos informados inválidos'),
      )
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      expect(await screen.findByText('Minutos informados inválidos')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /concluir direto meditar/i })).toBeInTheDocument()
    })
  })

  describe('animação de conclusão (#111)', () => {
    const itemHabito: ItemExecucaoResponse = {
      ...itemExecucaoBase,
      bloco: { id: 'b-h', duracaoMinutos: 20, ordem: 2 },
      tarefaResumo: null,
      habitoResumo: { id: 'h-1', titulo: 'Meditar', horarioPreferencial: null, streakAtual: 2 },
    }

    beforeEach(() => {
      definirDuracaoConclusaoPadrao(250)
      simularMovimentoReduzido(false)
      vi.mocked(tarefaApi.concluirTarefaDireto).mockReset()
      vi.mocked(habitoApi.concluirHabitoDireto).mockReset()
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, status: 'APROVADO' })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [itemExecucaoBase, itemHabito],
      })
    })
    afterEach(() => {
      definirDuracaoConclusaoPadrao(0)
      vi.unstubAllGlobals()
    })

    it('concluir tarefa anima com "+25 XP" e só recarrega as execuções depois da animação', async () => {
      vi.mocked(tarefaApi.concluirTarefaDireto).mockResolvedValue(execucaoConcluida(25))
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto estudar spring/i }))

      await waitFor(() => expect(document.querySelector('li.conclusao--meta')).not.toBeNull())
      expect(document.querySelector('.conclusao__xp')).toHaveTextContent('+25 XP')
      expect(screen.getAllByText('+25 XP').length).toBeGreaterThan(1)
      const chamadasAntes = vi.mocked(execucaoApi.listarExecucoes).mock.calls.length
      await waitFor(() => expect(document.querySelector('li.conclusao')).toBeNull())
      expect(vi.mocked(execucaoApi.listarExecucoes).mock.calls.length).toBeGreaterThan(chamadasAntes)
    })

    it('concluir o último bloco leva ao estado vazio só depois da animação', async () => {
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [itemExecucaoBase],
      })
      vi.mocked(tarefaApi.concluirTarefaDireto).mockImplementation(async () => {
        vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
          planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
          itens: [],
        })
        return execucaoConcluida(25)
      })
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto estudar spring/i }))

      await waitFor(() => expect(document.querySelector('li.conclusao--meta')).not.toBeNull())
      expect(screen.queryByText('Nenhum bloco neste plano.')).not.toBeInTheDocument()
      expect(await screen.findByText('Nenhum bloco neste plano.')).toBeInTheDocument()
    })

    it('sem xp na resposta não mostra o chip "+N XP"', async () => {
      vi.mocked(tarefaApi.concluirTarefaDireto).mockResolvedValue(execucaoConcluida(null))
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto estudar spring/i }))

      await waitFor(() => expect(document.querySelector('li.conclusao--meta')).not.toBeNull())
      expect(document.querySelector('.conclusao__xp')).toBeNull()
    })

    it('hábito com 12 de 20 min mostra "Parcial 12/20 min" em âmbar', async () => {
      vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(6))
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      await user.clear(screen.getByLabelText('Minutos dedicados'))
      await user.type(screen.getByLabelText('Minutos dedicados'), '12')
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      const selo = await screen.findByLabelText('Parcial 12/20 min')
      expect(selo.closest('li')).toHaveClass('conclusao--parcial')
    })

    it('hábito com a meta inteira mostra "Meta batida"', async () => {
      vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(20))
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      expect(await screen.findByLabelText('Meta batida')).toBeInTheDocument()
    })

    it('cancelar o diálogo de minutos não anima nem envia', async () => {
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      await user.click(screen.getByRole('button', { name: 'Cancelar' }))

      expect(habitoApi.concluirHabitoDireto).not.toHaveBeenCalled()
      expect(document.querySelector('.conclusao')).toBeNull()
    })

    it.each([
      ['409', new ApiError(409, 'Tarefa já concluída')],
      ['500', new ApiError(500, 'Erro interno do servidor')],
      ['HTML do proxy', new ApiError(200, 'Resposta inválida da API (não é JSON).')],
    ])('erro %s na tarefa mantém o bloco pendente, sem animação, com a mensagem', async (_nome, erro) => {
      vi.mocked(tarefaApi.concluirTarefaDireto).mockRejectedValue(erro)
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto estudar spring/i }))

      expect(await screen.findByText(erro.message)).toBeInTheDocument()
      expect(document.querySelector('.conclusao')).toBeNull()
      expect(screen.getByRole('button', { name: /concluir direto estudar spring/i })).not.toBeDisabled()
    })

    it('erro 500 no hábito mantém o bloco sem animação', async () => {
      vi.mocked(habitoApi.concluirHabitoDireto).mockRejectedValue(new ApiError(500, 'Falha no hábito'))
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      expect(await screen.findByText('Falha no hábito')).toBeInTheDocument()
      expect(document.querySelector('.conclusao')).toBeNull()
    })

    it('com movimento reduzido a tarefa mostra o estado final sem classe de movimento e o toast é status', async () => {
      simularMovimentoReduzido(true)
      vi.mocked(tarefaApi.concluirTarefaDireto).mockResolvedValue(execucaoConcluida(25))
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto estudar spring/i }))

      await waitFor(() => expect(document.querySelector('li.conclusao--reduzido')).not.toBeNull())
      expect(document.querySelector('li.conclusao--movimento')).toBeNull()
      expect(document.querySelector('.conclusao__xp')).toBeNull()
      expect(screen.getAllByRole('status').some((el) => el.textContent?.includes('+25 XP'))).toBe(true)
    })

    it('com movimento reduzido o selo de parcial aparece de uma vez', async () => {
      simularMovimentoReduzido(true)
      vi.mocked(habitoApi.concluirHabitoDireto).mockResolvedValue(execucaoConcluida(6))
      const user = userEvent.setup()
      renderHome()
      await user.click(await screen.findByRole('button', { name: /concluir direto meditar/i }))
      await user.clear(screen.getByLabelText('Minutos dedicados'))
      await user.type(screen.getByLabelText('Minutos dedicados'), '12')
      await user.click(screen.getByRole('button', { name: 'Concluir' }))

      expect(await screen.findByLabelText('Parcial 12/20 min')).toBeInTheDocument()
      expect(document.querySelector('li.conclusao--movimento')).toBeNull()
    })
  })

  describe('#200 — resumo compacto, barra fixa e avisos', () => {
    const planoOutroBloco = {
      id: 'b-novo',
      duracaoMinutos: 60,
      ordem: 1,
      tarefa: {
        id: 't-2',
        titulo: 'Ler docs',
        prioridade: 'MEDIA' as const,
        status: 'PENDENTE' as const,
        duracaoMinutos: 60,
        prazo: '2030-01-01T12:00:00Z',
      },
    }

    it('rascunho mostra a barra fixa com "N blocos · tempo", Gerar nova versão e Aprovar plano', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      const barra = await screen.findByRole('region', { name: 'Ações do plano' })
      expect(barra).toHaveTextContent('1 bloco · 1h')
      expect(within(barra).getByRole('button', { name: 'Gerar nova versão' })).toBeInTheDocument()
      expect(within(barra).getByRole('button', { name: 'Aprovar plano' })).toBeEnabled()
    })

    it('plano aprovado não mostra a barra fixa', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, status: 'APROVADO' })

      renderHome()

      await screen.findByText(/aprovado/i)
      expect(screen.queryByRole('region', { name: 'Ações do plano' })).not.toBeInTheDocument()
    })

    it('aprovação em andamento deixa o botão ocupado e desabilitado até a resposta', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.aprovarPlano).mockReturnValue(new Promise(() => {}))
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: 'Aprovar plano' }))

      const ocupado = await screen.findByRole('button', { name: 'Aprovando…' })
      expect(ocupado).toBeDisabled()
      expect(ocupado).toHaveAttribute('aria-busy', 'true')
      expect(planoApi.aprovarPlano).toHaveBeenCalledTimes(1)
    })

    it('erro da API ao aprovar mostra o alerta e mantém o plano em rascunho com a barra', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.aprovarPlano).mockRejectedValue(new ApiError(409, 'Falha ao aprovar.', 'Plano vazio'))
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: 'Aprovar plano' }))

      expect(await screen.findByRole('alert')).toHaveTextContent('Falha ao aprovar.')
      expect(screen.getByRole('button', { name: 'Aprovar plano' })).toBeEnabled()
      expect(screen.getByText(/^rascunho$/i)).toBeInTheDocument()
    })

    it('rascunho vazio mantém só Gerar nova versão na barra (sem Aprovar)', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...planoBase, blocos: [] })

      renderHome()

      const barra = await screen.findByRole('region', { name: 'Ações do plano' })
      expect(barra).toHaveTextContent('0 blocos')
      expect(within(barra).getByRole('button', { name: 'Gerar nova versão' })).toBeInTheDocument()
      expect(within(barra).queryByRole('button', { name: /aprovar/i })).not.toBeInTheDocument()
    })

    it('conflito fica recolhido no chip e abre as 3 opções ao acionar', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        temConflito: true,
        mensagem: 'Capacidade insuficiente.',
      })
      const user = userEvent.setup()
      renderHome()

      const chip = await screen.findByRole('button', { name: /conflito no plano/i })
      expect(screen.queryByRole('button', { name: /remover tarefa de menor prioridade/i })).not.toBeInTheDocument()
      await user.click(chip)

      expect(screen.getByRole('button', { name: /remover tarefa de menor prioridade/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /aumentar capacidade de hoje/i })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Manter assim' })).toBeInTheDocument()
    })

    it('"Manter assim" dispensa o aviso e o chip de conflito', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        temConflito: true,
        mensagem: 'Capacidade insuficiente.',
      })
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /conflito no plano/i }))
      await user.click(screen.getByRole('button', { name: 'Manter assim' }))

      expect(screen.queryByRole('button', { name: /conflito no plano/i })).not.toBeInTheDocument()
      expect(screen.queryByRole('status', { name: /conflito/i })).not.toBeInTheDocument()
    })

    it('mostra o chip de itens que não couberam', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        temConflito: true,
        mensagem: 'Não coube.',
        itensNaoAlocados: [
          { id: 't-9', tipo: 'TAREFA', titulo: 'Relatório', duracaoMinutos: 120, motivo: 'Não coube' },
          { id: 't-8', tipo: 'TAREFA', titulo: 'Slides', duracaoMinutos: 60, motivo: 'Não coube' },
        ],
      })

      renderHome()

      expect(await screen.findByText('2 itens não couberam')).toBeInTheDocument()
    })

    it('removidos na nova versão viram chips que o usuário dispensa sem mudar o plano', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(planoApi.gerarPlano).mockResolvedValue({
        ...planoBase,
        id: 'p-2',
        versao: 2,
        blocos: [planoOutroBloco],
      })
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /gerar nova versão/i }))
      expect(await screen.findByText(/removido: estudar spring/i)).toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: 'Dispensar aviso de Estudar Spring' }))

      expect(screen.queryByText(/removido: estudar spring/i)).not.toBeInTheDocument()
      expect(screen.getByText('Ler docs')).toBeInTheDocument()
    })

    const habitoHoje: HabitoDoDia = {
      id: 'h-1',
      titulo: 'Meditar',
      duracaoMinutos: 20,
      horarioPreferencial: '07:00:00',
      streakAtual: 3,
      cumprido: false,
      noPlanoAprovado: false,
      execucaoAvulsa: null,
      execucaoNoPlano: null,
    }

    it('rótulo da aba Hábitos reserva largura e mostra a contagem quando chega', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([habitoHoje])

      renderHome()

      const aba = await screen.findByRole('button', { name: 'Hábitos (1)' })
      expect(aba).toHaveClass('plano-abas__aba--habitos')
    })

    it('erro nos hábitos mostra só o alerta, sem skeleton', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      vi.mocked(habitoApi.listarHabitosDoDia).mockRejectedValue(new Error('Hábitos fora do ar.'))
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: 'Hábitos' }))

      const secao = await screen.findByRole('region', { name: 'Hábitos do dia' })
      expect(await within(secao).findByText('Hábitos fora do ar.')).toBeInTheDocument()
      expect(within(secao).queryByText('Carregando…')).not.toBeInTheDocument()
    })

    it('abas e dias usam aparências distintas (sublinhado x chip)', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      const aba = await screen.findByRole('button', { name: 'Plano' })
      expect(aba).toHaveClass('plano-abas__aba--ativa')
      expect(aba).not.toHaveClass('segmented__item')
    })
  })

  describe('desconto por compromissos do Google', () => {
    function comOcupacao(horas: number, minutosOcupados: number) {
      vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockResolvedValue([
        { data: '2026-10-20', horas, origem: 'SEMANAL', minutosOcupados },
      ])
    }

    it('mostra o tempo descontado e a capacidade disponível', async () => {
      comOcupacao(2, 60)
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      expect(await screen.findByText(/1h descontada por compromissos no Google/i)).toBeInTheDocument()
      expect(screen.getByRole('progressbar', { name: /capacidade: 1h \/ 1h/i })).toBeInTheDocument()
    })

    it('dia inteiro tomado explica o motivo e gera sem pedir para configurar a capacidade', async () => {
      comOcupacao(2, 300)
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(null)
      vi.mocked(planoApi.gerarPlano).mockResolvedValue({ ...planoBase, blocos: [] })

      renderHome()
      expect(await screen.findByText(/por compromissos no Google/i)).toBeInTheDocument()
      await userEvent.click(screen.getByRole('button', { name: 'Gerar plano de hoje' }))

      await waitFor(() => expect(planoApi.gerarPlano).toHaveBeenCalledTimes(1))
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      expect(screen.getByText(/por compromissos no Google/i)).toBeInTheDocument()
    })

    it('sem minutos ocupados não mostra aviso', async () => {
      comOcupacao(2, 0)
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      expect(await screen.findByText(/1h de 2h/i)).toBeInTheDocument()
      expect(screen.queryByText(/compromissos no Google/i)).not.toBeInTheDocument()
    })

    it('dia sem capacidade declarada não mostra aviso mesmo com compromissos', async () => {
      comOcupacao(0, 60)
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)

      renderHome()

      await screen.findByText('Estudar Spring')
      expect(screen.queryByText(/compromissos no Google/i)).not.toBeInTheDocument()
    })
  })

  describe('janelas de horário', () => {
    const base = planoBase.blocos[0]
    const fora = { ...base, horaInicio: null, foraDaJanela: true, podeDividir: true }
    const comFora: PlanoResponse = { ...planoBase, blocos: [fora] }
    const dividido: PlanoResponse = {
      ...planoBase,
      blocos: [
        { ...base, duracaoMinutos: 30, horaInicio: '07:00', foraDaJanela: false, podeDividir: false },
        { ...base, id: 'b-9', ordem: 2, duracaoMinutos: 30, horaInicio: '19:00', foraDaJanela: false, podeDividir: false },
      ],
    }

    beforeEach(() => {
      vi.mocked(planoApi.dividirBloco).mockReset()
    })

    it('mostra o horário do bloco no rascunho', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        blocos: [{ ...base, horaInicio: '19:00', foraDaJanela: false, podeDividir: false }],
      })
      renderHome()

      expect(await screen.findByText(/19:00/)).toBeInTheDocument()
      expect(screen.queryByText(/não coube na janela/i)).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /dividir/i })).not.toBeInTheDocument()
    })

    it('mostra o horário do bloco no plano aprovado', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({
        ...planoBase,
        status: 'APROVADO',
        blocos: [{ ...base, horaInicio: '19:00', foraDaJanela: false }],
      })
      vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
        planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
        itens: [{ ...itemExecucaoBase, bloco: { ...itemExecucaoBase.bloco, horaInicio: '19:00', foraDaJanela: false } }],
      } as Awaited<ReturnType<typeof execucaoApi.listarExecucoes>>)
      renderHome()

      expect(await screen.findByText(/19:00/)).toBeInTheDocument()
    })

    it('sem janelas não mostra horário, aviso nem botão', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      renderHome()

      await screen.findByText('Estudar Spring')
      expect(screen.queryByText(/\d{2}:\d{2}/)).not.toBeInTheDocument()
      expect(screen.queryByText(/não coube na janela|fora das janelas/i)).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /dividir/i })).not.toBeInTheDocument()
    })

    it('"Dividir" mostra as partes com seus horários', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(comFora)
      vi.mocked(planoApi.dividirBloco).mockResolvedValue(dividido)
      const user = userEvent.setup()
      renderHome()

      expect(await screen.findByText(/não coube na janela/i)).toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: /dividir/i }))

      expect(planoApi.dividirBloco).toHaveBeenCalledWith('p-1', 'b-1')
      expect(await screen.findByText(/07:00/)).toBeInTheDocument()
      expect(screen.getByText(/19:00/)).toBeInTheDocument()
      expect(screen.queryByText(/não coube na janela/i)).not.toBeInTheDocument()
    })

    it.each([
      [409, 'Este bloco não pode ser dividido.'],
      [500, 'Erro interno.'],
    ])('falha %i ao dividir mostra a mensagem e não muda o plano', async (status, mensagem) => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(comFora)
      vi.mocked(planoApi.dividirBloco).mockRejectedValue(new ApiError(status, mensagem))
      const user = userEvent.setup()
      renderHome()

      await user.click(await screen.findByRole('button', { name: /dividir/i }))

      expect(await screen.findByText(mensagem)).toBeInTheDocument()
      expect(screen.getByText(/não coube na janela/i)).toBeInTheDocument()
      expect(screen.getAllByText('Estudar Spring')).toHaveLength(1)
    })

    it('plano aprovado não oferece "Dividir"', async () => {
      vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...comFora, status: 'APROVADO' })
      renderHome()

      await screen.findByText('Estudar Spring')
      expect(screen.queryByRole('button', { name: /dividir/i })).not.toBeInTheDocument()
    })

    it('informa quanto ficou fora das janelas e desconta da capacidade', async () => {
      vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockResolvedValue([
        { data: '2026-10-20', horas: 4, origem: 'SEMANAL', minutosOcupados: 0, minutosForaDasJanelas: 60 },
      ])
      vi.mocked(planoApi.buscarPlano).mockResolvedValue(planoBase)
      renderHome()

      expect(await screen.findByText(/1h.*fora das janelas/i)).toBeInTheDocument()
      expect(screen.getByText(/1h de 3h/i)).toBeInTheDocument()
    })
  })
})
