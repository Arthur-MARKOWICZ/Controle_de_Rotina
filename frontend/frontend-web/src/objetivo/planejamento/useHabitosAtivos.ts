import { useCallback, useEffect, useState } from 'react'

import { ApiError } from '../../auth/api/authApi'
import { listarHabitos } from '../../habito/api/habitoApi'

export type OpcaoHabito = { id: string; titulo: string; unidade: string | null }

export type HabitosAtivos = {
  opcoes: OpcaoHabito[] | null
  erro: string | null
  recarregar: () => void
}

async function listarTodos(): Promise<OpcaoHabito[]> {
  const opcoes: OpcaoHabito[] = []
  let pagina = 0
  let totalPaginas = 1
  while (pagina < totalPaginas) {
    const resposta = await listarHabitos({ status: 'ATIVO', page: pagina, size: 100 })
    for (const habito of resposta.content) {
      opcoes.push({
        id: habito.id,
        titulo: habito.titulo,
        unidade: habito.tipo === 'METRICA' ? (habito.unidade ?? '') : null,
      })
    }
    totalPaginas = resposta.page.totalPages
    pagina += 1
  }
  return opcoes
}

/** Carrega os hábitos ativos na primeira vez em que `ativo` fica verdadeiro. */
export function useHabitosAtivos(ativo: boolean): HabitosAtivos {
  const [opcoes, setOpcoes] = useState<OpcaoHabito[] | null>(null)
  const [erro, setErro] = useState<string | null>(null)

  const recarregar = useCallback(() => {
    setErro(null)
    listarTodos().then(setOpcoes, (falha: unknown) => {
      setErro(falha instanceof ApiError ? falha.message : 'Não foi possível carregar os hábitos.')
    })
  }, [])

  const pendente = ativo && opcoes == null
  useEffect(() => {
    if (pendente) {
      recarregar()
    }
  }, [pendente, recarregar])

  return { opcoes, erro, recarregar }
}
