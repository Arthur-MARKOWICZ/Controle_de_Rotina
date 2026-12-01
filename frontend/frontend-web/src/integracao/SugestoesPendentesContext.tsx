import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useState,
  type ReactNode,
} from 'react'

import { listarSugestoesGithub } from './integracaoGithubApi'

type SugestoesPendentesApi = {
  /** `null` até a primeira contagem bem-sucedida. */
  pendentesCount: number | null
  definirContagem: (n: number) => void
  /** Lista sem filtro e usa `length` — sem endpoint de count e sem polling. */
  atualizarContagem: () => Promise<void>
}

const SugestoesPendentesContext = createContext<SugestoesPendentesApi | null>(null)

export function SugestoesPendentesProvider({ children }: { children: ReactNode }) {
  const [pendentesCount, setPendentesCount] = useState<number | null>(null)

  const definirContagem = useCallback((n: number) => {
    setPendentesCount(n)
  }, [])

  const atualizarContagem = useCallback(async () => {
    try {
      const lista = await listarSugestoesGithub()
      setPendentesCount(lista.length)
    } catch {
      /* badge fica como estava se a listagem falhar */
    }
  }, [])

  const value = useMemo(
    () => ({ pendentesCount, definirContagem, atualizarContagem }),
    [pendentesCount, definirContagem, atualizarContagem],
  )

  return (
    <SugestoesPendentesContext.Provider value={value}>{children}</SugestoesPendentesContext.Provider>
  )
}

export function useSugestoesPendentes(): SugestoesPendentesApi {
  const ctx = useContext(SugestoesPendentesContext)
  if (!ctx) {
    throw new Error('useSugestoesPendentes deve ser usado dentro de SugestoesPendentesProvider')
  }
  return ctx
}
