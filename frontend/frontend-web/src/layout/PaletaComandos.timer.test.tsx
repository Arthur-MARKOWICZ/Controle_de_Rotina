import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as execucaoApi from '../execucao/api/execucaoApi'
import type { ExecucaoResponse } from '../execucao/api/execucaoApi'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import { ToastProvider } from '../feedback/ToastProvider'
import * as habitoApi from '../habito/api/habitoApi'
import type { HabitoDoDia } from '../habito/api/habitoApi'
import * as projetoApi from '../projeto/api/projetoApi'
import * as tarefaApi from '../tarefa/api/tarefaApi'
import { habito, pagina } from '../test/paletaFixtures'
import { tarefa } from '../test/revisaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import { PaletaComandos } from './PaletaComandos'
import { QuickAddProvider } from './QuickAddContext'

vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn().mockRejectedValue(new Error('sem me')) }))
vi.mock('../tarefa/api/tarefaApi', () => ({ listarTarefas: vi.fn(), iniciarTarefaSessao: vi.fn(), criarTarefa: vi.fn() }))
vi.mock('../projeto/api/projetoApi', () => ({ listarProjetos: vi.fn() }))
vi.mock('../habito/api/habitoApi', () => ({
  listarHabitos: vi.fn(),
  listarHabitosDoDia: vi.fn().mockResolvedValue([]),
  iniciarHabitoAvulso: vi.fn(),
}))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../execucao/api/execucaoApi')>()),
  buscarSessaoAtiva: vi.fn(),
  listarExecucoes: vi.fn(),
}))
vi.mock('../planner/data', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../planner/data')>()),
  dataHojeIso: () => '2026-10-20', // terça
}))

const execucao: ExecucaoResponse = {
  id: 'e-1',
  blocoPlanoId: 'b-1',
  status: 'EM_ANDAMENTO',
  iniciadoEm: '2026-10-20T10:00:00Z',
  concluidoEm: null,
  abortadoEm: null,
}

function Harness() {
  const [open, setOpen] = useState(true)
  return (
    <>
      <button type="button" onClick={() => setOpen(true)}>
        reabrir
      </button>
      <PaletaComandos open={open} onClose={() => setOpen(false)} />
    </>
  )
}

async function reabrirNoModoTimer(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole('button', { name: 'reabrir' }))
  await waitFor(() => expect(screen.queryByText('Carregando…')).not.toBeInTheDocument())
  await user.click(screen.getByRole('option', { name: 'Iniciar timer' }))
}

async function abrirModoTimer() {
  const user = userEvent.setup()
  render(
    <ToastProvider>
      <XpProgressProvider>
        <SessaoAtivaProvider>
          <MemoryRouter>
            <QuickAddProvider>
              <Harness />
            </QuickAddProvider>
          </MemoryRouter>
        </SessaoAtivaProvider>
      </XpProgressProvider>
    </ToastProvider>,
  )
  await waitFor(() => expect(screen.queryByText('Carregando…')).not.toBeInTheDocument())
  await user.click(screen.getByRole('option', { name: 'Iniciar timer' }))
  return user
}

const semPaleta = () =>
  expect(screen.queryByRole('dialog', { name: 'Paleta de comandos' })).not.toBeInTheDocument()

beforeEach(() => {
  vi.mocked(tarefaApi.listarTarefas)
    .mockReset()
    .mockResolvedValue(
      pagina([
        tarefa({ id: 't-1', titulo: 'Elegível', status: 'PENDENTE' }),
        tarefa({ id: 't-2', titulo: 'Bloqueada', bloqueada: true }),
        tarefa({ id: 't-3', titulo: 'Com filhos', temFilhos: true }),
        tarefa({ id: 't-4', titulo: 'Sem restante', restanteMinutos: 0 }),
      ]),
    )
  vi.mocked(projetoApi.listarProjetos).mockReset().mockResolvedValue(pagina([]))
  vi.mocked(habitoApi.listarHabitos)
    .mockReset()
    .mockResolvedValue(
      pagina([
        habito({ id: 'h-1', titulo: 'Alongar' }),
        habito({ id: 'h-2', titulo: 'Pausado', status: 'PAUSADO' }),
        habito({ id: 'h-3', titulo: 'Outro dia', diasSemana: ['QUARTA'] }),
        habito({ id: 'h-4', titulo: 'Métrica', tipo: 'METRICA', duracaoMinutos: null }),
      ]),
    )
  vi.mocked(habitoApi.iniciarHabitoAvulso).mockReset()
  vi.mocked(habitoApi.listarHabitosDoDia).mockReset().mockResolvedValue([])
  vi.mocked(tarefaApi.iniciarTarefaSessao).mockReset().mockResolvedValue(execucao)
  vi.mocked(execucaoApi.buscarSessaoAtiva).mockReset().mockResolvedValue(null)
  vi.mocked(execucaoApi.listarExecucoes).mockReset().mockResolvedValue({ planoAprovado: null, itens: [] })
})

describe('PaletaComandos — iniciar timer', () => {
  it('deveListarSomenteTarefasEHabitosElegiveisHoje', async () => {
    await abrirModoTimer()

    expect(screen.getAllByRole('option')).toHaveLength(2)
    expect(screen.getByRole('option', { name: 'Elegível' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Alongar' })).toBeInTheDocument()
  })

  it('naoDeveOferecerHabitoJaConcluidoHoje', async () => {
    vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([{ id: 'h-1', cumprido: true } as HabitoDoDia])

    await abrirModoTimer()

    expect(screen.queryByRole('option', { name: 'Alongar' })).not.toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Elegível' })).toBeInTheDocument()
  })

  it('naoDeveOferecerHabitoQuandoNaoDaParaSaberSeFoiFeito', async () => {
    vi.mocked(habitoApi.listarHabitosDoDia).mockRejectedValue(new ApiError(500, 'x'))

    await abrirModoTimer()

    expect(screen.queryByRole('option', { name: 'Alongar' })).not.toBeInTheDocument()
    expect(screen.getByText(/busca incompleta/i)).toBeInTheDocument()
  })

  it('naoDeveIniciarDuasVezesEnquantoOPrimeiroInicioNaoResponde', async () => {
    vi.mocked(habitoApi.iniciarHabitoAvulso).mockReturnValue(new Promise(() => {}))
    const user = await abrirModoTimer()

    await user.click(screen.getByRole('option', { name: 'Alongar' }))
    await reabrirNoModoTimer(user)
    await user.click(screen.getByRole('option', { name: 'Alongar' }))

    expect(habitoApi.iniciarHabitoAvulso).toHaveBeenCalledTimes(1)
    expect(await screen.findByText('Já há um timer sendo iniciado.')).toBeInTheDocument()
  })

  it('naoDeveAbrirODialogoDeDuracaoSobreAPaletaReaberta', async () => {
    let responder!: () => void
    vi.mocked(execucaoApi.listarExecucoes).mockReturnValue(
      new Promise((resolve) => {
        responder = () => resolve({ planoAprovado: null, itens: [] })
      }),
    )
    const user = await abrirModoTimer()

    await user.click(screen.getByRole('option', { name: 'Elegível' }))
    await user.click(screen.getByRole('button', { name: 'reabrir' }))
    responder()

    expect(await screen.findByText(/Escolha "Elegível" de novo/)).toBeInTheDocument()
    expect(screen.queryByRole('dialog', { name: 'Iniciar sessão' })).not.toBeInTheDocument()
  })

  it('deveIniciarHabitoEMostrarOBlocoAtivo', async () => {
    vi.mocked(habitoApi.iniciarHabitoAvulso).mockImplementation(async () => {
      vi.mocked(execucaoApi.buscarSessaoAtiva).mockResolvedValue({
        bloco: { id: 'b-1', duracaoMinutos: 30, ordem: 1 },
        tarefaResumo: null,
        habitoResumo: { id: 'h-1', titulo: 'Alongar', horarioPreferencial: null, streakAtual: 0 },
        execucao,
      })
      return execucao
    })
    const user = await abrirModoTimer()

    await user.click(screen.getByRole('option', { name: 'Alongar' }))

    expect(await screen.findByRole('region', { name: 'Agora' })).toHaveTextContent('Alongar')
    expect(habitoApi.iniciarHabitoAvulso).toHaveBeenCalledExactlyOnceWith('h-1', '2026-10-20')
    semPaleta()
  })

  it('deveIniciarDiretoQuandoHaBlocoAbertoNoPlanoAprovado', async () => {
    vi.mocked(execucaoApi.listarExecucoes).mockResolvedValue({
      planoAprovado: { id: 'p-1', data: '2026-10-20', versao: 1 },
      itens: [
        {
          bloco: { id: 'b-9', duracaoMinutos: 45, ordem: 1 },
          tarefaResumo: { id: 't-1', titulo: 'Elegível', prioridade: 'MEDIA', status: 'PENDENTE', duracaoMinutos: 60 },
          execucao: { ...execucao, id: null, status: 'NAO_INICIADO', iniciadoEm: null },
        },
      ],
    })
    const user = await abrirModoTimer()

    await user.click(screen.getByRole('option', { name: 'Elegível' }))

    await waitFor(() =>
      expect(tarefaApi.iniciarTarefaSessao).toHaveBeenCalledExactlyOnceWith(
        't-1',
        expect.objectContaining({ data: '2026-10-20', blocoId: 'b-9' }),
      ),
    )
    expect(screen.queryByRole('dialog', { name: 'Iniciar sessão' })).not.toBeInTheDocument()
  })

  it('deveIniciarTarefaSemBlocoSomenteAposConfirmarADuracao', async () => {
    const user = await abrirModoTimer()

    await user.click(screen.getByRole('option', { name: 'Elegível' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Iniciar sessão' })
    semPaleta()
    expect(tarefaApi.iniciarTarefaSessao).not.toHaveBeenCalled()
    await user.click(within(dialogo).getByRole('button', { name: '25 min' }))

    await waitFor(() =>
      expect(tarefaApi.iniciarTarefaSessao).toHaveBeenCalledExactlyOnceWith(
        't-1',
        expect.objectContaining({ data: '2026-10-20', duracaoMinutos: 25 }),
      ),
    )
    expect(await screen.findByText('Sessão iniciada')).toBeInTheDocument()
  })

  it('naoDeveIniciarQuandoODialogoDeDuracaoECancelado', async () => {
    const user = await abrirModoTimer()

    await user.click(screen.getByRole('option', { name: 'Elegível' }))
    await user.click(await screen.findByRole('button', { name: 'Cancelar' }))

    expect(tarefaApi.iniciarTarefaSessao).not.toHaveBeenCalled()
    expect(screen.queryByRole('dialog', { name: 'Iniciar sessão' })).not.toBeInTheDocument()
  })

  it.each([
    ['409', new ApiError(409, 'Já existe uma sessão em andamento.'), 'Já existe uma sessão em andamento.'],
    ['404', new ApiError(404, 'Hábito não encontrado.'), 'Hábito não encontrado.'],
    ['500', new ApiError(500, 'Não foi possível iniciar o hábito.'), 'Não foi possível iniciar o hábito.'],
  ])('deveMostrarOErroESemSessaoQuandoAApiRecusa %s', async (_status, erro, mensagem) => {
    vi.mocked(habitoApi.iniciarHabitoAvulso).mockRejectedValue(erro)
    const user = await abrirModoTimer()

    await user.click(screen.getByRole('option', { name: 'Alongar' }))

    expect(await screen.findByText(mensagem)).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Agora' })).not.toBeInTheDocument()
  })

  it('deveVoltarAListaPrincipalComBackspaceSomenteComBuscaVazia', async () => {
    const user = await abrirModoTimer()

    await user.type(screen.getByRole('combobox'), 'a{Backspace}')
    expect(screen.queryByRole('option', { name: 'Nova tarefa' })).not.toBeInTheDocument()
    await user.keyboard('{Backspace}')

    expect(screen.getByRole('option', { name: 'Nova tarefa' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Alongar' })).not.toBeInTheDocument()
  })
})
