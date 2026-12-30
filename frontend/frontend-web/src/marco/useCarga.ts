import { useEffect, useState } from 'react'

export type Carga<T> =
  /** `repetindo`: nova tentativa depois de um erro, não a primeira carga. */
  | { tipo: 'carregando'; repetindo?: boolean }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; dados: T }

/** Carrega uma vez por montagem e de novo a cada `recarregar`. `carregar` precisa ser estável. */
export function useCarga<T>(carregar: () => Promise<T>, erroPadrao: string) {
  const [carga, setCarga] = useState<Carga<T>>({ tipo: 'carregando' })
  const [tentativa, setTentativa] = useState(0)

  useEffect(() => {
    let ativo = true
    carregar()
      .then((dados) => {
        if (ativo) {
          setCarga({ tipo: 'pronto', dados })
        }
      })
      .catch((error: unknown) => {
        if (ativo) {
          setCarga({ tipo: 'erro', mensagem: (error instanceof Error && error.message) || erroPadrao })
        }
      })
    return () => {
      ativo = false
    }
  }, [carregar, erroPadrao, tentativa])

  function recarregar() {
    setCarga({ tipo: 'carregando', repetindo: true })
    setTentativa((n) => n + 1)
  }

  return { carga, recarregar }
}
