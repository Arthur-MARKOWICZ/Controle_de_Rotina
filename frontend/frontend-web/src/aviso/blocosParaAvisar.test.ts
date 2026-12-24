import { describe, expect, it } from 'vitest'

import { itemAviso } from '../test/avisoFixtures'
import { blocosParaAvisar } from './blocosParaAvisar'

/** Horário de parede em São Paulo (UTC-3) no dia 2026-12-24. */
const as = (hora: string) => new Date(`2026-12-24T${hora}-03:00`)
const ids = (agora: Date, itens = [itemAviso()], avisados = new Set<string>()) =>
  blocosParaAvisar(itens, agora, avisados).map((i) => i.bloco.id)

describe('blocosParaAvisar', () => {
  it('deveAvisarQuandoBlocoNaoIniciadoChegaAoHorario', () => {
    expect(ids(as('14:00:00'))).toEqual(['b-1'])
  })

  it('deveAvisarQuandoPassaram4MinutosE59Segundos', () => {
    expect(ids(as('14:04:00'))).toEqual(['b-1'])
    expect(ids(as('14:04:59'))).toEqual(['b-1'])
  })

  it('naoDeveAvisarQuandoFaltaUmSegundoParaOInicio', () => {
    expect(ids(as('13:59:59'))).toEqual([])
  })

  it('naoDeveAvisarQuandoPassaram5MinutosOuMais', () => {
    expect(ids(as('14:05:00'))).toEqual([])
    expect(ids(as('18:00:00'))).toEqual([])
  })

  it('deveAvisarBlocoDaMeiaNoiteEmBrt', () => {
    expect(ids(new Date('2026-12-24T03:00:00Z'), [itemAviso('b-1', '00:00')])).toEqual(['b-1'])
  })

  it('naoDeveAvisarBlocoDas2358DepoisDaViradaDoDia', () => {
    expect(ids(as('00:01:00'), [itemAviso('b-1', '23:58')])).toEqual([])
  })

  it('deveAceitarHoraInicioComSegundos', () => {
    expect(ids(as('14:00:00'), [itemAviso('b-1', '14:00:00')])).toEqual(['b-1'])
  })

  it('naoDeveAvisarBlocoSemHoraInicio', () => {
    const semCampo = itemAviso('b-2')
    delete semCampo.bloco.horaInicio
    expect(ids(as('14:00:00'), [itemAviso('b-1', null), semCampo])).toEqual([])
  })

  it.each(['EM_ANDAMENTO', 'CONCLUIDO', 'ABORTADO'] as const)(
    'naoDeveAvisarBlocoComStatus %s',
    (status) => {
      expect(ids(as('14:00:00'), [itemAviso('b-1', '14:00', status)])).toEqual([])
    },
  )

  it.each(['FINALIZADA', 'CANCELADA'] as const)('naoDeveAvisarBlocoDeTarefa %s', (status) => {
    const item = itemAviso()
    item.tarefaResumo!.status = status
    expect(ids(as('14:00:00'), [item])).toEqual([])
  })

  it('naoDeveAvisarBlocoJaAvisadoMasDeveAvisarOsOutros', () => {
    const itens = [itemAviso('b-1'), itemAviso('b-2')]
    expect(ids(as('14:00:00'), itens, new Set(['b-1']))).toEqual(['b-2'])
  })

  it('deveDevolverVazioQuandoNaoHaItens', () => {
    expect(ids(as('14:00:00'), [])).toEqual([])
  })
})
