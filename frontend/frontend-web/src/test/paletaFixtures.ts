import type { HabitoResponse } from '../habito/api/habitoApi'
import type { ProjetoResponse } from '../projeto/api/projetoApi'

export function habito(parcial: Partial<HabitoResponse> & { id: string }): HabitoResponse {
  return {
    titulo: `Hábito ${parcial.id}`,
    descricao: null,
    tipo: 'TEMPO',
    duracaoMinutos: 30,
    diasSemana: ['TERCA'],
    horarioPreferencial: null,
    status: 'ATIVO',
    streakAtual: 0,
    melhorStreak: 0,
    createdAt: '2026-10-01T00:00:00Z',
    updatedAt: '2026-10-01T00:00:00Z',
    deletedAt: null,
    deletada: false,
    ...parcial,
  } as HabitoResponse
}

export function projeto(parcial: Partial<ProjetoResponse> & { id: string }): ProjetoResponse {
  return {
    nome: `Projeto ${parcial.id}`,
    descricao: null,
    status: 'ATIVO',
    createdAt: '2026-10-01T00:00:00Z',
    updatedAt: '2026-10-01T00:00:00Z',
    ...parcial,
  }
}

export function pagina<T>(content: T[], totalPages = 1, number = 0) {
  return { content, page: { size: 100, number, totalElements: content.length, totalPages } }
}
