import { vi } from 'vitest'

import type { ExecucaoResponse } from '../execucao/api/execucaoApi'

export function simularMovimentoReduzido(reduz: boolean) {
  vi.stubGlobal(
    'matchMedia',
    vi.fn().mockImplementation((query: string) => ({
      matches: reduz && query.includes('reduce'),
      media: query,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })),
  )
}

export function execucaoConcluida(ganho: number | null): ExecucaoResponse {
  return {
    id: 'e-1',
    blocoPlanoId: 'b-1',
    status: 'CONCLUIDO',
    iniciadoEm: null,
    concluidoEm: '2026-11-11T15:20:00Z',
    abortadoEm: null,
    xp:
      ganho === null
        ? null
        : {
            ganhoNesteRequest: ganho,
            eventos: [],
            progresso: { xpTotal: 100, nivel: 1, xpNoNivel: 5, xpParaProximoNivel: 10 },
          },
  }
}
