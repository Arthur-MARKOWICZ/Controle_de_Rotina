import { describe, expect, it } from 'vitest'

import type { HabitoResponse } from './api/habitoApi'
import { resumoAgenda, resumoComoMedir, resumoDias, resumoLembretes } from './habitoResumo'

const base: HabitoResponse = {
  id: 'h',
  titulo: 'H',
  descricao: null,
  duracaoMinutos: 45,
  diasSemana: ['SEGUNDA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 0,
  melhorStreak: 0,
  createdAt: '',
  updatedAt: '',
  deletedAt: null,
  deletada: false,
}

describe('habitoResumo', () => {
  it('resume dias consecutivos como intervalo', () => {
    expect(resumoDias(['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA', 'SEXTA'])).toBe('seg a sex')
  })

  it('resume os sete dias como "todos os dias"', () => {
    expect(resumoDias(['DOMINGO', 'SABADO', 'SEXTA', 'QUINTA', 'QUARTA', 'TERCA', 'SEGUNDA'])).toBe(
      'todos os dias',
    )
  })

  it('lista dias não consecutivos e dois dias seguidos', () => {
    expect(resumoDias(['SEXTA', 'SEGUNDA', 'QUARTA'])).toBe('seg, qua, sex')
    expect(resumoDias(['SABADO', 'DOMINGO'])).toBe('sáb, dom')
  })

  it('sem dias não quebra', () => {
    expect(resumoDias([])).toBe('sem dias')
  })

  it('agenda com e sem horário', () => {
    expect(resumoAgenda({ ...base, horarioPreferencial: '07:30:00' })).toBe('seg · 07:30')
    expect(resumoAgenda(base)).toBe('seg · sem horário')
  })

  it('como medir por tempo e por quantidade', () => {
    expect(resumoComoMedir(base)).toBe('Por tempo · 45 min')
    expect(
      resumoComoMedir({ ...base, tipo: 'METRICA', duracaoMinutos: null, unidade: 'copos', metaDiaria: 8 }),
    ).toBe('Por quantidade · 8 copos')
  })

  it('lembretes: vazios com e sem horário, e lista ordenada pelo rótulo', () => {
    expect(resumoLembretes({ ...base, horarioPreferencial: '07:00:00' })).toBe('Sem lembretes')
    expect(resumoLembretes(base)).toContain('defina um horário')
    expect(resumoLembretes({ ...base, horarioPreferencial: '07:00:00', lembretesMinutosAntes: [10, 0] })).toBe(
      'na hora, 10 min antes',
    )
  })
})
