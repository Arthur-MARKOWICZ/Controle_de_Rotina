import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as capacidadeResolvidaApi from '../capacidade/api/capacidadeResolvidaApi'
import * as capacidadeSemanalApi from '../capacidade/api/capacidadeSemanalApi'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import { ToastProvider } from '../feedback/ToastProvider'
import * as habitoApi from '../habito/api/habitoApi'
import type { HabitoDoDia } from '../habito/api/habitoApi'
import { QuickAddProvider } from '../layout/QuickAddContext'
import * as planoApi from '../planner/api/planoApi'
import { plano } from '../test/revisaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import { HomePage } from './HomePage'

vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn().mockRejectedValue(new Error('sem me')) }))
vi.mock('../planner/api/planoApi', () => ({
  buscarPlano: vi.fn(),
  gerarPlano: vi.fn(),
  listarDatasDaProposta: vi.fn().mockResolvedValue([]),
}))
vi.mock('../capacidade/api/capacidadeResolvidaApi', () => ({ consultarCapacidadeResolvida: vi.fn() }))
vi.mock('../capacidade/api/capacidadeOverrideApi', () => ({ listarCapacidadesOverride: vi.fn().mockResolvedValue([]) }))
vi.mock('../capacidade/api/capacidadeSemanalApi', () => ({ listarCapacidadesSemanais: vi.fn() }))
vi.mock('../tarefa/api/tarefaApi', () => ({
  listarTarefas: vi.fn().mockResolvedValue({ content: [], page: { size: 100, number: 0, totalElements: 0, totalPages: 0 } }),
}))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../execucao/api/execucaoApi')>()),
  listarExecucoes: vi.fn().mockResolvedValue({ planoAprovado: null, itens: [] }),
  buscarSessaoAtiva: vi.fn().mockResolvedValue(null),
}))
vi.mock('../projeto/api/projetoApi', () => ({
  listarProjetos: vi.fn().mockResolvedValue({ content: [], page: { size: 100, number: 0, totalElements: 0, totalPages: 0 } }),
}))
vi.mock('../projeto/api/reservaProjetoApi', () => ({ listarReservas: vi.fn().mockResolvedValue([]) }))
vi.mock('../habito/api/habitoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../habito/api/habitoApi')>()),
  listarHabitosDoDia: vi.fn().mockResolvedValue([]),
}))
vi.mock('../planner/data', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../planner/data')>()),
  dataHojeIso: () => '2026-10-20',
}))

const gerado = plano({ id: 'p-1', data: '2026-10-20', propostaId: null, propostaPendente: false })

function Sonda() {
  const { state } = useLocation()
  const navigate = useNavigate()
  return (
    <>
      <output data-testid="state">{JSON.stringify(state)}</output>
      <button type="button" onClick={() => navigate('/plano', { state: { gerar: true } })}>
        pedir geração
      </button>
    </>
  )
}

function renderPlano(state: unknown = { gerar: true }) {
  return render(
    <StrictMode>
      <ToastProvider>
        <XpProgressProvider>
          <MemoryRouter initialEntries={[{ pathname: '/plano', state }]}>
            <SessaoAtivaProvider>
              <QuickAddProvider>
                <Routes>
                  <Route path="/plano" element={<HomePage />} />
                </Routes>
                <Sonda />
              </QuickAddProvider>
            </SessaoAtivaProvider>
          </MemoryRouter>
        </XpProgressProvider>
      </ToastProvider>
    </StrictMode>,
  )
}

const stateLimpo = () => waitFor(() => expect(screen.getByTestId('state')).toHaveTextContent('null'))

beforeEach(() => {
  vi.mocked(planoApi.buscarPlano).mockReset().mockResolvedValue(null)
  vi.mocked(planoApi.gerarPlano).mockReset().mockResolvedValue(gerado)
  vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida)
    .mockReset()
    .mockResolvedValue([{ data: '2026-10-20', horas: 2, origem: 'SEMANAL', minutosOcupados: 0 }])
  vi.mocked(capacidadeSemanalApi.listarCapacidadesSemanais).mockReset().mockResolvedValue([])
})

describe('HomePage — gerar plano vindo da paleta', () => {
  it('deveGerarUmaUnicaVezELimparOState', async () => {
    renderPlano()

    await waitFor(() => expect(planoApi.gerarPlano).toHaveBeenCalledExactlyOnceWith('2026-10-20'))
    await stateLimpo()
  })

  it('deveGerarQuandoAAcaoChegaComATelaJaAberta', async () => {
    const user = userEvent.setup()
    renderPlano(null)
    await screen.findByRole('region', { name: 'Plano do dia' })
    expect(planoApi.gerarPlano).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'pedir geração' }))

    await waitFor(() => expect(planoApi.gerarPlano).toHaveBeenCalledTimes(1))
  })

  it.each([
    ['plano aprovado', { status: 'APROVADO' as const }, 'Já existe um plano aprovado para hoje.'],
    [
      'proposta pendente',
      { propostaId: 'prop-1', propostaPendente: true },
      'Há uma proposta pendente: aceite ou descarte antes de gerar outra.',
    ],
  ])('naoDeveGerarEExplicaOMotivo: %s', async (_nome, parcial, mensagem) => {
    vi.mocked(planoApi.buscarPlano).mockResolvedValue({ ...gerado, ...parcial })

    renderPlano()

    expect((await screen.findAllByText(mensagem)).length).toBe(1)
    expect(planoApi.gerarPlano).not.toHaveBeenCalled()
    await stateLimpo()
  })

  it('deveTrocarParaAAbaPlanoQuandoAAbaHabitosEstaAberta', async () => {
    const user = userEvent.setup()
    renderPlano(null)
    await screen.findByRole('region', { name: 'Plano do dia' })
    await user.click(screen.getByRole('button', { name: 'Hábitos' }))

    await user.click(screen.getByRole('button', { name: 'pedir geração' }))

    expect(await screen.findByRole('region', { name: 'Plano do dia' })).toBeInTheDocument()
    await waitFor(() => expect(planoApi.gerarPlano).toHaveBeenCalledTimes(1))
  })

  it('deveRecarregarOsHabitosQuandoASessaoMudaForaDaLista', async () => {
    const user = userEvent.setup()
    renderPlano(null)
    await user.click(screen.getByRole('button', { name: 'Hábitos' }))
    await screen.findByText('Nenhum hábito neste dia.')
    vi.mocked(habitoApi.listarHabitosDoDia).mockResolvedValue([
      {
        id: 'h-1',
        titulo: 'Alongar',
        tipo: 'TEMPO',
        duracaoMinutos: 30,
        streakAtual: 0,
        cumprido: false,
        noPlanoAprovado: false,
        execucaoNoPlano: null,
        execucaoAvulsa: { execucaoId: 'e-1', status: 'EM_ANDAMENTO' },
      } as unknown as HabitoDoDia,
    ])

    window.dispatchEvent(new CustomEvent('sessao-ativa:atualizada', { detail: {} }))

    expect(await screen.findByRole('button', { name: 'Abortar Alongar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Iniciar Alongar' })).not.toBeInTheDocument()
  })

  it('naoDeveGerarDeNovoSemState', async () => {
    renderPlano(null)

    await screen.findByRole('region', { name: 'Plano do dia' })

    expect(planoApi.gerarPlano).not.toHaveBeenCalled()
  })

  it('deveAbrirODialogoDeCapacidadeInicialSemGerar', async () => {
    vi.mocked(capacidadeResolvidaApi.consultarCapacidadeResolvida).mockResolvedValue([
      { data: '2026-10-20', horas: 0, origem: 'VAZIO', minutosOcupados: 0 },
    ])

    renderPlano()

    expect(await screen.findByRole('dialog')).toBeInTheDocument()
    expect(planoApi.gerarPlano).not.toHaveBeenCalled()
    await stateLimpo()
  })

  it('deveMostrarOErroDaApiComTentarDeNovo', async () => {
    vi.mocked(planoApi.gerarPlano).mockRejectedValue(new ApiError(500, 'Falha ao gerar.'))

    renderPlano()

    expect(await screen.findByText('Falha ao gerar.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /tentar de novo/i })).toBeInTheDocument()
    expect(planoApi.gerarPlano).toHaveBeenCalledTimes(1)
  })
})
