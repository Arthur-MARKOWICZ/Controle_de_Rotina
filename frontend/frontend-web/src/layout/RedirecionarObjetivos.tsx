import { Navigate, useLocation } from 'react-router-dom'

/** Links antigos `/objetivos...` (a tela virou `/metas`): troca só o prefixo e mantém query, hash e state. */
export function RedirecionarObjetivos() {
  const { pathname, search, hash, state } = useLocation()
  return <Navigate replace state={state} to={{ pathname: pathname.replace(/^\/objetivos/i, '/metas'), search, hash }} />
}
