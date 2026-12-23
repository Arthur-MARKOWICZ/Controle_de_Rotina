import { describe, expect, it } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import type { CapacidadeSemanalResponse, DiaSemana } from './api/capacidadeSemanalApi'
import {
  diasAlterados,
  mapaPorDia,
  mensagemErro,
  mesclarSemanaisSalvas,
  rascunhoDeCapacidades,
  totalHoras,
} from './rascunhoSemana'

const item = (id: string, diaSemana: DiaSemana, horas: number, ativo = true) =>
  ({ id, diaSemana, horas, ativo }) as CapacidadeSemanalResponse

describe('rascunhoSemana', () => {
  it('deveMontarRascunhoETotalQuandoHaCapacidadesAtivas', () => {
    const rascunho = rascunhoDeCapacidades([item('1', 'SEGUNDA', 4), item('2', 'SABADO', 2)])
    expect(rascunho.SEGUNDA).toBe(4)
    expect(totalHoras(rascunho)).toBe(6)
  })

  it('deveZerarTodosOsDiasQuandoListaVazia', () => {
    expect(totalHoras(rascunhoDeCapacidades([]))).toBe(0)
  })

  it('deveIgnorarRegistroInativoSemAlterarALista', () => {
    const lista = [item('1', 'SEGUNDA', 4, false)]
    expect(rascunhoDeCapacidades(lista).SEGUNDA).toBe(0)
    expect(mapaPorDia(lista)).toEqual({})
    expect(lista).toEqual([item('1', 'SEGUNDA', 4, false)])
  })

  it('deveSubstituirAtivoDoMesmoDiaSemMutarOriginal', () => {
    const atuais = [item('1', 'SEGUNDA', 4)]
    expect(mesclarSemanaisSalvas(atuais, [item('2', 'SEGUNDA', 6)])).toEqual([item('2', 'SEGUNDA', 6)])
    expect(atuais).toEqual([item('1', 'SEGUNDA', 4)])
  })

  it('deveMarcarSomenteDiasQueDiferemDoSalvo', () => {
    const porDia = mapaPorDia([item('1', 'SEGUNDA', 4)])
    const rascunho = { ...rascunhoDeCapacidades([]), SEGUNDA: 4, TERCA: 1 }
    expect(diasAlterados(rascunho, porDia)).toEqual(['TERCA'])
  })

  it('deveUsarMensagemDoApiErrorQuandoErroDaApi', () => {
    expect(mensagemErro(new ApiError(409, 'Conflito', 'detalhe'), 'x')).toBe(
      new ApiError(409, 'Conflito', 'detalhe').message,
    )
  })

  it('deveUsarMensagemDoErrorQuandoErroComum', () => {
    expect(mensagemErro(new Error('rede'), 'x')).toBe('rede')
  })

  it('deveUsarFallbackQuandoErroNaoEInstanciaDeError', () => {
    expect(mensagemErro('texto', 'x')).toBe('x')
    expect(mensagemErro(null, 'x')).toBe('x')
  })
})
