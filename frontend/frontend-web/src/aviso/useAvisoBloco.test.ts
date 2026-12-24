import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { encerrarSessaoContaExcluida, marcarSaidaExplicita } from '../auth/session/tokenStore'
import * as execucaoApi from '../execucao/api/execucaoApi'
import { diaAprovado, instalarNotificacao, itemAviso, removerNotificacao } from '../test/avisoFixtures'
import { gravarAvisoLigado, lerAvisoLigado } from './preferenciaAviso'
import { useAvisoBloco } from './useAvisoBloco'

vi.mock('../execucao/api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../execucao/api/execucaoApi')>()),
  listarExecucoes: vi.fn(),
}))

const listar = () => vi.mocked(execucaoApi.listarExecucoes)
const avancar = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

function visibilidade(estado: DocumentVisibilityState) {
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => estado })
  document.dispatchEvent(new Event('visibilitychange'))
}

async function montar() {
  const hook = renderHook(() => useAvisoBloco())
  await avancar(0)
  return hook
}

let notificacao: ReturnType<typeof instalarNotificacao>

beforeEach(() => {
  vi.useFakeTimers()
  vi.setSystemTime(new Date('2026-12-24T14:00:00-03:00'))
  localStorage.clear()
  notificacao = instalarNotificacao()
  gravarAvisoLigado(true)
  listar().mockReset().mockResolvedValue(diaAprovado(itemAviso()))
})

afterEach(() => {
  vi.useRealTimers()
  removerNotificacao()
  Reflect.deleteProperty(document, 'visibilityState')
})

describe('useAvisoBloco', () => {
  it('deveNotificarComHorarioTituloEDuracaoQuandoBlocoChegaAoHorario', async () => {
    await montar()

    expect(listar()).toHaveBeenCalledWith('2026-12-24')
    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
    const [titulo, opcoes] = notificacao.registration.showNotification.mock.calls[0]
    const texto = `${titulo} ${opcoes.body}`
    expect(texto).toContain('14:00')
    expect(texto).toContain('Estudar Kotlin')
    expect(texto).toMatch(/30\s?min/)
    expect(opcoes).toMatchObject({ tag: 'b-1', data: { url: '/plano' } })
  })

  it('deveNotificarEmAteUmMinutoQuandoOHorarioChegaComOAppAberto', async () => {
    vi.setSystemTime(new Date('2026-12-24T13:59:30-03:00'))
    await montar()
    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()

    await avancar(60_000)

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('deveConsultarQuandoAAbaVoltaAFicarVisivel', async () => {
    listar().mockResolvedValue(diaAprovado())
    await montar()
    listar().mockClear()

    await act(async () => visibilidade('visible'))
    await avancar(0)

    expect(listar()).toHaveBeenCalledTimes(1)
  })

  it('naoDeveRepetirNasProximasChecagensNemDepoisDeRecarregar', async () => {
    const primeiro = await montar()
    await avancar(120_000)
    primeiro.unmount()

    await montar()

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('naoDeveNotificarDuasVezesComDuasAbas', async () => {
    renderHook(() => useAvisoBloco())
    await montar()
    await avancar(60_000)

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('deveZerarOsAvisadosQuandoODiaMuda', async () => {
    await montar()

    vi.setSystemTime(new Date('2026-12-25T13:59:00-03:00'))
    await avancar(60_000)

    expect(listar()).toHaveBeenLastCalledWith('2026-12-25')
    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(2)
  })

  it('naoDeveConsultarQuandoOAvisoEstaDesligado', async () => {
    gravarAvisoLigado(false)
    await montar()
    await avancar(180_000)
    await act(async () => visibilidade('visible'))

    expect(listar()).not.toHaveBeenCalled()
    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
  })

  it('deveComecarAConsultarQuandoOAvisoELigadoComOAppAberto', async () => {
    gravarAvisoLigado(false)
    await montar()

    gravarAvisoLigado(true)
    await avancar(60_000)

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it.each(['default', 'denied'] as const)('naoDeveNotificarComPermissao %s', async (permissao) => {
    notificacao.notification.permission = permissao
    await montar()
    await avancar(60_000)

    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
    expect(notificacao.notification.requestPermission).not.toHaveBeenCalled()
  })

  it('naoDeveNotificarNemQuebrarSemSuporteANotificacao', async () => {
    removerNotificacao()
    await montar()
    await avancar(60_000)

    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
  })

  it('naoDeveNotificarQuandoNaoHaPlanoAprovado', async () => {
    listar().mockResolvedValue({ planoAprovado: null, itens: [] })
    await montar()

    expect(listar()).toHaveBeenCalled()
    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
  })

  it.each([
    ['rede', new TypeError('Failed to fetch')],
    ['401 (sessão expirada)', new ApiError(401, 'Não autenticado.')],
    ['500', new ApiError(500, 'Erro interno.')],
    ['HTML do proxy', new ApiError(200, 'Resposta HTML da SPA em vez de JSON.')],
  ])('deveSilenciarETentarDeNovoQuandoAConsultaFalha: %s', async (_nome, erro) => {
    listar().mockRejectedValueOnce(erro)
    await montar()
    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()

    await avancar(60_000)

    expect(listar()).toHaveBeenCalledTimes(2)
    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('deveSilenciarRespostaMalformada', async () => {
    listar().mockResolvedValueOnce({} as never)
    await montar()

    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
  })

  it.each([
    ['sair', marcarSaidaExplicita],
    ['excluir a conta', encerrarSessaoContaExcluida],
  ])('devePararDeAvisarQuandoOutraAbaFaz: %s', async (_nome, saida) => {
    listar().mockResolvedValue(diaAprovado())
    await montar()
    listar().mockClear().mockResolvedValue(diaAprovado(itemAviso()))

    saida()
    await avancar(120_000)

    expect(listar()).not.toHaveBeenCalled()
    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
    expect(lerAvisoLigado()).toBe(true)
  })

  it('naoDeveNotificarQuandoASaidaAconteceDuranteAConsulta', async () => {
    let responder!: (dia: ReturnType<typeof diaAprovado>) => void
    listar().mockReturnValue(new Promise((ok) => (responder = ok)))
    await montar()

    marcarSaidaExplicita()
    await act(async () => responder(diaAprovado(itemAviso())))
    await avancar(0)

    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
  })

  it('deveVoltarAAvisarEmSessaoNovaDepoisDeSair', async () => {
    marcarSaidaExplicita()
    await montar()

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('deveUsarOMesmoInstanteParaADataEAHoraQuandoARespostaDemora', async () => {
    vi.setSystemTime(new Date('2026-12-24T23:58:00-03:00'))
    let responder!: (dia: ReturnType<typeof diaAprovado>) => void
    listar().mockReturnValueOnce(new Promise((ok) => (responder = ok)))
    await montar()

    vi.setSystemTime(new Date('2026-12-25T00:00:10-03:00'))
    await act(async () => responder(diaAprovado(itemAviso('b-1', '23:58'))))
    await avancar(0)

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('deveTentarDeNovoSoOQueNaoFoiExibidoQuandoShowNotificationRejeita', async () => {
    listar().mockResolvedValue(diaAprovado(itemAviso('b-1'), itemAviso('b-2')))
    notificacao.registration.showNotification
      .mockResolvedValueOnce(undefined)
      .mockRejectedValueOnce(new TypeError('sem service worker ativo'))

    await montar()
    await avancar(60_000)
    await avancar(60_000)

    const tags = notificacao.registration.showNotification.mock.calls.map(([, opcoes]) => opcoes.tag)
    expect(tags).toEqual(['b-1', 'b-2', 'b-2'])
  })

  it('deveAvisarMesmoComOsAvisadosCorrompidosNoAparelho', async () => {
    localStorage.setItem('aviso-bloco-avisados', '{quebrado')
    await montar()
    await avancar(60_000)

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('devePararOsDemaisAvisosQuandoASaidaAconteceEntreDoisBlocos', async () => {
    listar().mockResolvedValue(diaAprovado(itemAviso('b-1'), itemAviso('b-2')))
    notificacao.registration.showNotification.mockImplementationOnce(async () => marcarSaidaExplicita())

    await montar()
    await avancar(60_000)

    expect(notificacao.registration.showNotification).toHaveBeenCalledTimes(1)
  })

  it('devePararOTimerEFecharNotificacoesAoDesmontar', async () => {
    const hook = await montar()
    listar().mockClear()

    hook.unmount()
    await avancar(180_000)
    await act(async () => visibilidade('visible'))

    expect(listar()).not.toHaveBeenCalled()
    for (const n of notificacao.visiveis) expect(n.close).toHaveBeenCalled()
  })

  it('naoDeveNotificarQuandoARespostaChegaDepoisDeDesmontar', async () => {
    let responder!: (dia: ReturnType<typeof diaAprovado>) => void
    listar().mockReturnValue(new Promise((ok) => (responder = ok)))
    const hook = await montar()

    hook.unmount()
    await act(async () => responder(diaAprovado(itemAviso())))
    await avancar(0)

    expect(notificacao.registration.showNotification).not.toHaveBeenCalled()
  })
})
