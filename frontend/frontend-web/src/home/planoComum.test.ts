import { describe, expect, it } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import type { CapacidadeResolvidaResponse } from '../capacidade/api/capacidadeResolvidaApi'
import { capacidadeDoDia, mensagemErro } from './planoComum'

const lista: CapacidadeResolvidaResponse[] = [
  { data: '2026-12-31', horas: 4, origem: 'SEMANAL', minutosOcupados: 0 },
  { data: '2027-01-01', horas: 0, origem: 'OVERRIDE', minutosOcupados: 0 },
]

describe('planoComum', () => {
  it('deveDevolverACapacidadeDaDataPedida', () => {
    expect(capacidadeDoDia(lista, '2027-01-01')).toBe(lista[1])
  })

  it('deveDevolverUndefinedQuandoListaVazia', () => {
    expect(capacidadeDoDia([], '2027-01-01')).toBeUndefined()
  })

  it('deveDevolverUndefinedSemAlterarAListaQuandoDataAusente', () => {
    const antes = structuredClone(lista)
    expect(capacidadeDoDia(lista, '2027-01-02')).toBeUndefined()
    expect(lista).toEqual(antes)
  })

  it('deveUsarAMensagemDoProblemDetailQuandoApiError', () => {
    expect(mensagemErro(new ApiError(409, 'Plano vazio'), 'falhou')).toBe('Plano vazio')
  })

  it('deveUsarOFallbackQuandoApiErrorSemMensagem', () => {
    expect(mensagemErro(new ApiError(500, ''), 'falhou')).toBe('falhou')
  })

  it('deveUsarAMensagemOuOFallbackQuandoErroComum', () => {
    expect(mensagemErro(new Error('rede'), 'falhou')).toBe('rede')
    expect(mensagemErro(new Error(), 'falhou')).toBe('falhou')
  })

  it('deveUsarOFallbackQuandoNaoEUmError', () => {
    expect(mensagemErro('texto solto', 'falhou')).toBe('falhou')
    expect(mensagemErro(undefined, 'falhou')).toBe('falhou')
  })
})
