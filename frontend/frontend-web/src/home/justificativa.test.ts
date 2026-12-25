import { describe, expect, it } from 'vitest'

import {
  escolherBlocoMenorPrioridade,
  formatarMotivoBloco,
  formatarPrazoRelativo,
} from './justificativa'
import type { MotivoBlocoResponse } from '../planner/api/planoApi'

describe('justificativa', () => {
  const ref = new Date('2026-10-20T15:00:00-03:00')

  it('formata prazo relativo em PT', () => {
    expect(formatarPrazoRelativo('2026-10-20T12:00:00Z', ref)).toBe('Prazo hoje')
    expect(formatarPrazoRelativo('2026-10-21T12:00:00Z', ref)).toBe('Prazo amanhã')
    expect(formatarPrazoRelativo('2026-10-22T12:00:00Z', ref)).toBe('Prazo em 2 dias')
    expect(formatarPrazoRelativo('2026-10-19T12:00:00Z', ref)).toBe('Atrasada há 1 dia')
  })

  it('trata prazo ausente da API (null)', () => {
    expect(formatarPrazoRelativo(null)).toBe('Sem prazo')
  })

  it('escolhe bloco de menor prioridade', () => {
    const escolhido = escolherBlocoMenorPrioridade([
      { id: 'a', ordem: 1, tarefa: { prioridade: 'ALTA' as const } },
      { id: 'b', ordem: 2, tarefa: { prioridade: 'BAIXA' as const } },
      { id: 'c', ordem: 3, tarefa: { prioridade: 'MEDIA' as const } },
    ])
    expect(escolhido?.id).toBe('b')
  })

  it('atraso de vários dias usa plural', () => {
    expect(formatarPrazoRelativo('2026-10-18T12:00:00Z', ref)).toBe('Atrasada há 2 dias')
  })

  it('lista vazia ou só hábitos não escolhe bloco', () => {
    expect(escolherBlocoMenorPrioridade([])).toBeNull()
    expect(escolherBlocoMenorPrioridade([{ id: 'h', ordem: 1, tarefa: null }])).toBeNull()
  })

  it('empate de prioridade escolhe a maior ordem', () => {
    const escolhido = escolherBlocoMenorPrioridade([
      { id: 'a', ordem: 1, tarefa: { prioridade: 'BAIXA' as const } },
      { id: 'b', ordem: 3, tarefa: { prioridade: 'BAIXA' as const } },
    ])
    expect(escolhido?.id).toBe('b')
  })
})

describe('formatarMotivoBloco', () => {
  const base: MotivoBlocoResponse = {
    origem: 'PRIORIDADE',
    prioridade: 'ALTA',
    prazo: '2026-03-12',
    atrasada: false,
    saldoMinutos: 120,
  }
  const semDados = { prioridade: null, prazo: null, atrasada: null, saldoMinutos: null }

  it('descreve o prazo em relação à data do plano', () => {
    expect(formatarMotivoBloco(base, '2026-03-10')).toBe(
      'Prazo 2 dias depois deste dia · prioridade alta · restavam 2h a planejar',
    )
  })

  it.each([
    ['2026-03-12', /prazo neste dia/i],
    ['2026-03-11', /prazo 1 dia depois deste dia/i],
    ['2026-03-13', /prazo 1 dia antes deste dia/i],
    ['2026-03-15', /prazo 3 dias antes deste dia/i],
  ])('plano de %s', (dataPlano, esperado) => {
    expect(formatarMotivoBloco(base, dataPlano)).toMatch(esperado)
  })

  it('conta dias na virada de ano', () => {
    expect(formatarMotivoBloco({ ...base, prazo: '2027-01-01' }, '2026-12-31')).toMatch(
      /prazo 1 dia depois deste dia/i,
    )
  })

  it('diz que estava atrasada', () => {
    expect(formatarMotivoBloco({ ...base, atrasada: true }, '2026-03-13')).toMatch(/estava atrasada/i)
  })

  it('tarefa sem prazo', () => {
    expect(formatarMotivoBloco({ ...base, prazo: null }, '2026-03-10')).toMatch(/sem prazo/i)
  })

  it('reserva começa pelo nome do projeto', () => {
    expect(
      formatarMotivoBloco({ ...base, origem: 'RESERVA_PROJETO' }, '2026-03-10', 'TCC'),
    ).toMatch(/^Reserva do projeto TCC/)
  })

  it('reserva sem nome de projeto não escreve null', () => {
    const texto = formatarMotivoBloco({ ...base, origem: 'RESERVA_PROJETO' }, '2026-03-10', null)
    expect(texto).toMatch(/^Reserva do projeto/)
    expect(texto).not.toMatch(/null|undefined/)
  })

  it('hábito cita o dia da semana do plano', () => {
    expect(formatarMotivoBloco({ ...semDados, origem: 'HABITO' }, '2026-03-10')).toMatch(
      /^Hábito de terça(-feira)?$/,
    )
  })

  it.each([
    ['MANUAL', 'Adicionado por você'],
    ['AVULSO', 'Iniciado fora do plano'],
  ] as const)('origem %s', (origem, texto) => {
    expect(formatarMotivoBloco({ ...semDados, origem }, '2026-03-10')).toBe(texto)
  })

  it.each([null, undefined])('motivo %s não inventa texto', (motivo) => {
    expect(formatarMotivoBloco(motivo, '2026-03-10')).toBe('Motivo não registrado')
  })
})
