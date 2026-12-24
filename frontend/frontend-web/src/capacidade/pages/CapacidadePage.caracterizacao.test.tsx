// Rede de segurança da issue #213: fixa o comportamento atual antes da quebra do arquivo.
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as planoApi from '../../planner/api/planoApi'
import * as projetoApi from '../../projeto/api/projetoApi'
import * as reservaApi from '../../projeto/api/reservaProjetoApi'
import * as overrideApi from '../api/capacidadeOverrideApi'
import * as resolvidaApi from '../api/capacidadeResolvidaApi'
import * as capacidadeApi from '../api/capacidadeSemanalApi'
import { CapacidadePage } from './CapacidadePage'

vi.mock('../api/janelaHorarioApi', () => ({
  listarJanelas: vi.fn().mockResolvedValue([]),
  salvarJanelas: vi.fn(),
}))

vi.mock('../api/capacidadeSemanalApi', () => ({
  listarCapacidadesSemanais: vi.fn(),
  criarCapacidadeSemanal: vi.fn(),
  atualizarCapacidadeSemanal: vi.fn(),
  excluirCapacidadeSemanal: vi.fn(),
  restaurarCapacidadeSemanal: vi.fn(),
}))

vi.mock('../api/capacidadeOverrideApi', () => ({
  listarCapacidadesOverride: vi.fn(),
  criarCapacidadeOverride: vi.fn(),
  atualizarCapacidadeOverride: vi.fn(),
  excluirCapacidadeOverride: vi.fn(),
  restaurarCapacidadeOverride: vi.fn(),
}))

vi.mock('../api/capacidadeResolvidaApi', () => ({
  consultarCapacidadeResolvida: vi.fn(),
}))

vi.mock('../../projeto/api/projetoApi', () => ({
  listarProjetos: vi.fn(),
}))

vi.mock('../../projeto/api/reservaProjetoApi', () => ({
  listarReservas: vi.fn(),
  criarReserva: vi.fn(),
  atualizarReserva: vi.fn(),
}))

vi.mock('../../planner/api/planoApi', () => ({
  buscarPlano: vi.fn(),
}))

const segunda = {
  id: 'c-1',
  diaSemana: 'SEGUNDA' as const,
  horas: 4,
  ativo: true,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
}

const overrideQuarta = {
  id: 'o-1',
  data: '2026-10-07',
  horas: 1,
  ativo: true,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
}

const resolvidaSemana = [
  { data: '2026-10-05', horas: 4, origem: 'SEMANAL' as const, minutosOcupados: 0 },
  { data: '2026-10-06', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-07', horas: 1, origem: 'OVERRIDE' as const, minutosOcupados: 0 },
  { data: '2026-10-08', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-09', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-10', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-11', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
]

const resolvidaSemanaSeguinte = [
  { data: '2026-10-12', horas: 4, origem: 'SEMANAL' as const, minutosOcupados: 0 },
  { data: '2026-10-13', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-14', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-15', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-16', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-17', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
  { data: '2026-10-18', horas: null, origem: 'VAZIO' as const, minutosOcupados: 0 },
]

function renderPage() {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={['/capacidade']}>
        <Routes>
          <Route path="/capacidade" element={<CapacidadePage />} />
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

function horasDoDia(dia: string) {
  return screen.getByRole('spinbutton', { name: new RegExp(`^horas de ${dia}$`, 'i') })
}

async function findHorasDoDia(dia: string) {
  return screen.findByRole('spinbutton', { name: new RegExp(`^horas de ${dia}$`, 'i') })
}

describe('CapacidadePage — caracterização', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    vi.setSystemTime(new Date(2026, 9, 8, 12, 0, 0))

    vi.mocked(capacidadeApi.listarCapacidadesSemanais).mockReset()
    vi.mocked(capacidadeApi.criarCapacidadeSemanal).mockReset()
    vi.mocked(capacidadeApi.atualizarCapacidadeSemanal).mockReset()
    vi.mocked(capacidadeApi.excluirCapacidadeSemanal).mockReset()
    vi.mocked(capacidadeApi.restaurarCapacidadeSemanal).mockReset()
    vi.mocked(overrideApi.listarCapacidadesOverride).mockReset()
    vi.mocked(overrideApi.criarCapacidadeOverride).mockReset()
    vi.mocked(overrideApi.atualizarCapacidadeOverride).mockReset()
    vi.mocked(overrideApi.excluirCapacidadeOverride).mockReset()
    vi.mocked(overrideApi.restaurarCapacidadeOverride).mockReset()
    vi.mocked(resolvidaApi.consultarCapacidadeResolvida).mockReset()

    vi.mocked(capacidadeApi.listarCapacidadesSemanais).mockResolvedValue([segunda])
    vi.mocked(overrideApi.listarCapacidadesOverride).mockResolvedValue([overrideQuarta])
    vi.mocked(resolvidaApi.consultarCapacidadeResolvida).mockResolvedValue(resolvidaSemana)
    vi.mocked(projetoApi.listarProjetos).mockReset()
    vi.mocked(reservaApi.listarReservas).mockReset()
    vi.mocked(reservaApi.criarReserva).mockReset()
    vi.mocked(reservaApi.atualizarReserva).mockReset()
    vi.mocked(planoApi.buscarPlano).mockReset()
    vi.mocked(projetoApi.listarProjetos).mockResolvedValue({
      content: [
        {
          id: 'proj-tcc',
          nome: 'TCC',
          descricao: null,
          status: 'ATIVO',
          createdAt: '2026-01-01T10:00:00Z',
          updatedAt: '2026-01-01T10:00:00Z',
        },
      ],
      page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
    })
    vi.mocked(reservaApi.listarReservas).mockResolvedValue([
      {
        id: 'r-1',
        projetoId: 'proj-tcc',
        diaSemana: 'SEGUNDA',
        minutosReservados: 60,
        createdAt: '2026-01-01T10:00:00Z',
        updatedAt: '2026-01-01T10:00:00Z',
      },
    ])
    vi.mocked(planoApi.buscarPlano).mockResolvedValue(null)
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  const user = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

  async function carregada() {
    const u = user()
    const utils = renderPage()
    await findHorasDoDia('segunda')
    return { u, ...utils }
  }

  const secao = (dia: string) =>
    within(screen.getByRole('region', { name: `Reservas por projeto — ${dia}` }))

  function adiado<T>() {
    let resolve!: (v: T) => void
    let reject!: (e: unknown) => void
    const promise = new Promise<T>((res, rej) => {
      resolve = res
      reject = rej
    })
    return { promise, resolve, reject }
  }

  async function criarNaTerca(u: ReturnType<typeof user>, minutos?: string) {
    await u.selectOptions(secao('terça').getByRole('combobox'), 'proj-tcc')
    if (minutos != null) {
      fireEvent.change(secao('terça').getByRole('spinbutton', { name: /nova reserva/i }), {
        target: { value: minutos },
      })
    }
    await u.click(secao('terça').getByRole('button', { name: 'Add' }))
  }

  const reservaCriada = {
    id: 'r-2',
    projetoId: 'proj-tcc',
    diaSemana: 'TERCA' as const,
    minutosReservados: 90,
    createdAt: '2026-01-01T10:00:00Z',
    updatedAt: '2026-01-01T10:00:00Z',
  }

  it('deveMostrarReservaOtimistaETrocarPelaRespostaQuandoCriar', async () => {
    const pedido = adiado<typeof reservaCriada>()
    vi.mocked(reservaApi.criarReserva).mockReturnValue(pedido.promise)
    const { u } = await carregada()

    await criarNaTerca(u, '90')

    expect(secao('terça').getByText('90 / 0 min')).toBeInTheDocument()
    expect(reservaApi.criarReserva).toHaveBeenCalledWith('proj-tcc', {
      diaSemana: 'TERCA',
      minutosReservados: 90,
    })

    pedido.resolve(reservaCriada)
    expect(await screen.findByText('Reserva criada')).toBeInTheDocument()
    expect(secao('terça').getByRole('spinbutton', { name: 'Minutos reservados para TCC' })).toHaveValue(90)
    expect(planoApi.buscarPlano).toHaveBeenCalledWith({ data: '2026-10-08' })
  })

  it('deveDesfazerReservaOtimistaERestaurarFormularioQuandoCriarFalha', async () => {
    vi.mocked(reservaApi.criarReserva).mockRejectedValue(new ApiError(409, 'Conflito de reserva', 'x'))
    const { u } = await carregada()

    await criarNaTerca(u, '90')

    await waitFor(() => expect(screen.getAllByText('Conflito de reserva').length).toBeGreaterThan(0))
    expect(secao('terça').getByText('0 / 0 min')).toBeInTheDocument()
    expect(secao('terça').getByRole('combobox')).toHaveValue('proj-tcc')
    expect(secao('terça').getByRole('spinbutton', { name: /nova reserva/i })).toHaveValue(90)
  })

  it.each(['0', '20'])('naoDeveCriarReservaComMinutosInvalidos (%s)', async (minutos) => {
    const { u } = await carregada()

    await criarNaTerca(u, minutos)

    expect(screen.getByText(/múltiplo de 15 minutos/i)).toBeInTheDocument()
    expect(reservaApi.criarReserva).not.toHaveBeenCalled()
    expect(secao('terça').getByText('0 / 0 min')).toBeInTheDocument()
  })

  it('naoDeveSalvarReservaComMinutosInvalidos', async () => {
    const { u } = await carregada()

    fireEvent.change(screen.getByRole('spinbutton', { name: 'Minutos reservados para TCC' }), {
      target: { value: '10' },
    })
    await u.click(screen.getByRole('button', { name: 'Salvar reserva de TCC' }))

    expect(screen.getByText(/múltiplo de 15 minutos/i)).toBeInTheDocument()
    expect(reservaApi.atualizarReserva).not.toHaveBeenCalled()
  })

  it('naoDeveMostrarCtaQuandoLeituraDaPropostaEResolvidaFalham', async () => {
    vi.mocked(reservaApi.atualizarReserva).mockResolvedValue({
      ...reservaCriada,
      id: 'r-1',
      diaSemana: 'SEGUNDA',
    })
    vi.mocked(planoApi.buscarPlano).mockRejectedValue(new Error('rede'))
    const { u } = await carregada()
    vi.mocked(resolvidaApi.consultarCapacidadeResolvida).mockRejectedValue(new Error('rede'))

    await u.click(screen.getByRole('button', { name: 'Salvar reserva de TCC' }))

    expect(await screen.findByText('Reserva atualizada')).toBeInTheDocument()
    await waitFor(() => expect(planoApi.buscarPlano).toHaveBeenCalled())
    expect(screen.queryByText(/proposta de plano pendente/i)).not.toBeInTheDocument()
    expect(screen.queryByText('rede')).not.toBeInTheDocument()
  })

  it('deveMostrarErroEGradeZeradaQuandoCargaInicialFalha', async () => {
    vi.mocked(reservaApi.listarReservas).mockRejectedValue(new ApiError(500, 'Falhou carga', 'x'))
    renderPage()

    expect(await screen.findByText('Falhou carga')).toBeInTheDocument()
    expect(horasDoDia('segunda')).toHaveValue(0)
    expect(screen.queryByRole('button', { name: 'Salvar reserva de TCC' })).not.toBeInTheDocument()
  })

  it('deveUsarMensagemPadraoQuandoErroNaoEError', async () => {
    vi.mocked(reservaApi.listarReservas).mockRejectedValue('x')
    renderPage()

    expect(await screen.findByText('Não foi possível carregar as capacidades.')).toBeInTheDocument()
  })

  it('deveIgnorarErroDeSemanaJaSubstituida', async () => {
    const { u } = await carregada()
    const velha = adiado<typeof resolvidaSemana>()
    vi.mocked(resolvidaApi.consultarCapacidadeResolvida)
      .mockReturnValueOnce(velha.promise)
      .mockResolvedValue(resolvidaSemanaSeguinte)

    await u.click(screen.getByRole('button', { name: 'Semana seguinte' }))
    await u.click(screen.getByRole('button', { name: 'Semana seguinte' }))
    await act(async () => velha.reject(new Error('velha')))

    expect(screen.queryByText('velha')).not.toBeInTheDocument()
  })

  it('devePreservarRascunhosAoTrocarDeSemana', async () => {
    const { u } = await carregada()
    await u.click(screen.getByRole('button', { name: /aumentar horas de segunda/i }))
    fireEvent.change(screen.getByRole('spinbutton', { name: 'Minutos reservados para TCC' }), {
      target: { value: '75' },
    })
    await u.selectOptions(secao('terça').getByRole('combobox'), 'proj-tcc')

    await u.click(screen.getByRole('button', { name: 'Semana seguinte' }))

    await waitFor(() => expect(resolvidaApi.consultarCapacidadeResolvida).toHaveBeenCalledTimes(2))
    expect(horasDoDia('segunda')).toHaveValue(5)
    expect(screen.getByRole('spinbutton', { name: 'Minutos reservados para TCC' })).toHaveValue(75)
    expect(secao('terça').getByRole('combobox')).toHaveValue('proj-tcc')
  })

  it('deveLimitarHorasDigitadasEAceitarSetas', async () => {
    await carregada()
    const campo = horasDoDia('segunda')

    fireEvent.change(campo, { target: { value: '40' } })
    expect(campo).toHaveValue(16)
    fireEvent.change(campo, { target: { value: '-3' } })
    expect(campo).toHaveValue(0)
    fireEvent.change(campo, { target: { value: '2.6' } })
    expect(campo).toHaveValue(3)
    fireEvent.keyDown(campo, { key: 'ArrowUp' })
    expect(campo).toHaveValue(4)
    fireEvent.keyDown(campo, { key: 'ArrowDown' })
    fireEvent.keyDown(campo, { key: 'a' })
    expect(campo).toHaveValue(3)
  })

  it('deveBloquearSaidaDaPaginaSoEnquantoSujo', async () => {
    const { u } = await carregada()
    const sair = () => {
      const evento = new Event('beforeunload', { cancelable: true })
      window.dispatchEvent(evento)
      return evento.defaultPrevented
    }

    expect(sair()).toBe(false)
    await u.click(screen.getByRole('button', { name: /aumentar horas de segunda/i }))
    expect(sair()).toBe(true)
    await u.click(screen.getByRole('button', { name: 'Descartar' }))
    expect(sair()).toBe(false)
  })

  it('deveCriarDiaSemTemplateEZerarBarraAposSalvar', async () => {
    vi.mocked(capacidadeApi.criarCapacidadeSemanal).mockResolvedValue([
      { ...segunda, id: 'c-2', diaSemana: 'TERCA' as never, horas: 1 },
    ])
    const { u } = await carregada()

    await u.click(screen.getByRole('button', { name: /aumentar horas de terça/i }))
    await u.click(screen.getByRole('button', { name: /salvar semana/i }))

    expect(await screen.findByText('Capacidade salva')).toBeInTheDocument()
    expect(capacidadeApi.criarCapacidadeSemanal).toHaveBeenCalledWith({ diaSemana: 'TERCA', horas: 1 })
    expect(screen.queryByText(/dia alterado/i)).not.toBeInTheDocument()
  })

  it('deveManterRascunhoQuandoSalvarSemanaFalha', async () => {
    vi.mocked(capacidadeApi.atualizarCapacidadeSemanal).mockRejectedValue(new ApiError(500, 'Falhou salvar', 'x'))
    const { u } = await carregada()

    await u.click(screen.getByRole('button', { name: /aumentar horas de segunda/i }))
    await u.click(screen.getByRole('button', { name: /salvar semana/i }))

    expect(await screen.findByText('Falhou salvar')).toBeInTheDocument()
    expect(horasDoDia('segunda')).toHaveValue(5)
    expect(screen.getByText('1 dia alterado')).toBeInTheDocument()
  })

  it('deveManterRascunhoQuandoCopiarSemanaAnteriorFalha', async () => {
    const { u } = await carregada()
    vi.mocked(resolvidaApi.consultarCapacidadeResolvida).mockRejectedValue(new ApiError(500, 'Falhou copiar', 'x'))

    await u.click(screen.getByRole('button', { name: /copiar semana anterior/i }))

    expect(await screen.findByText('Falhou copiar')).toBeInTheDocument()
    expect(horasDoDia('segunda')).toHaveValue(4)
  })

  const voltar = () => screen.getByRole('button', { name: /voltar ao padrão \(quarta\)/i })
  const quarta = () => within(screen.getByText('Quarta').closest('article')!)

  it('deveRestaurarExcecaoQuandoRemoverFalha', async () => {
    vi.mocked(overrideApi.excluirCapacidadeOverride).mockRejectedValue(new ApiError(404, 'Não achei', 'x'))
    const { u } = await carregada()

    await u.click(voltar())

    expect(await screen.findByText('Não achei')).toBeInTheDocument()
    expect(quarta().getByText('Exceção')).toBeInTheDocument()
    expect(quarta().getByText('Efetivas: 1h')).toBeInTheDocument()
  })

  it('deveVoltarAExcecaoQuandoDesfazerEReportarFalhaDoDesfazer', async () => {
    vi.mocked(overrideApi.excluirCapacidadeOverride).mockResolvedValue(undefined as never)
    vi.mocked(overrideApi.restaurarCapacidadeOverride)
      .mockRejectedValueOnce(new ApiError(409, 'Não restaurou', 'x'))
    const { u } = await carregada()

    await u.click(voltar())
    await u.click(await screen.findByRole('button', { name: 'Desfazer' }))

    expect(await screen.findByText('Não restaurou')).toBeInTheDocument()
    expect(quarta().getByText('Padrão')).toBeInTheDocument()
  })

  it('deveRecolocarExcecaoQuandoDesfazerFunciona', async () => {
    vi.mocked(overrideApi.excluirCapacidadeOverride).mockResolvedValue(undefined as never)
    vi.mocked(overrideApi.restaurarCapacidadeOverride).mockResolvedValue(overrideQuarta)
    const { u } = await carregada()

    await u.click(voltar())
    await u.click(await screen.findByRole('button', { name: 'Desfazer' }))

    expect(await screen.findByText('Efetivas: 1h')).toBeInTheDocument()
    expect(overrideApi.restaurarCapacidadeOverride).toHaveBeenCalledWith('o-1')
    expect(quarta().getByText('Exceção')).toBeInTheDocument()
  })
})
