import { Navigate, useLocation } from 'react-router-dom'
import type { ReactNode } from 'react'

import { useAuth } from '../session/AuthContext'
import { houveSaidaExplicita } from '../session/tokenStore'

export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { isAuthenticated } = useAuth()
  const { pathname, search } = useLocation()

  if (!isAuthenticated) {
    // logout explícito não deve devolver o usuário à rota de onde saiu; sessão expirada, sim
    return <Navigate to="/login" replace state={houveSaidaExplicita() ? undefined : { from: `${pathname}${search}` }} />
  }

  return children
}
