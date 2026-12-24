import { useEffect, useState } from 'react'

/** `true` quando a viewport é estritamente menor que `maxPx`. Sem `matchMedia`, assume desktop. */
export function useViewportEstreita(maxPx: number): boolean {
  const consulta = `(max-width: ${maxPx - 0.02}px)`

  const [estreita, setEstreita] = useState(() => {
    if (typeof window.matchMedia !== 'function') {
      return false
    }
    return window.matchMedia(consulta).matches
  })

  useEffect(() => {
    if (typeof window.matchMedia !== 'function') {
      return
    }
    const media = window.matchMedia(consulta)
    function atualizar() {
      setEstreita(media.matches)
    }
    atualizar()
    media.addEventListener('change', atualizar)
    return () => media.removeEventListener('change', atualizar)
  }, [consulta])

  return estreita
}
