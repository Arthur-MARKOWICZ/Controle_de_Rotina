import { createContext } from 'react'

/** Quem escuta (o `AppShell`) é avisado quando uma página termina de montar, para focar o título. */
export const AvisoMontagemContext = createContext<() => void>(() => undefined)
