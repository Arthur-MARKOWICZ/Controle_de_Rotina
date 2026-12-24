import { useEffect, useRef } from 'react'
import { useNavigate } from 'react-router-dom'

import { focoEmCampoEditavel, rotaPorAtalhoGo } from './atalhos'

type Options = {
  onNovaTarefa: () => void
  onAjuda: () => void
  onPaleta?: () => void
  enabled?: boolean
  /** Só o Ctrl/Cmd+K segue tratado (ex.: paleta aberta ou ainda carregando). */
  pausado?: boolean
}

const GO_TIMEOUT_MS = 1200

export function useAtalhosTeclado({ onNovaTarefa, onAjuda, onPaleta, enabled = true, pausado = false }: Options) {
  const navigate = useNavigate()
  const aguardandoGo = useRef(false)
  const goTimer = useRef<ReturnType<typeof setTimeout> | null>(null)
  const onNovaTarefaRef = useRef(onNovaTarefa)
  const onAjudaRef = useRef(onAjuda)
  const onPaletaRef = useRef(onPaleta)
  const pausadoRef = useRef(pausado)

  useEffect(() => {
    onNovaTarefaRef.current = onNovaTarefa
    onAjudaRef.current = onAjuda
    onPaletaRef.current = onPaleta
    pausadoRef.current = pausado
  }, [onNovaTarefa, onAjuda, onPaleta, pausado])

  useEffect(() => {
    if (!enabled) {
      return
    }

    function limparGo() {
      aguardandoGo.current = false
      if (goTimer.current) {
        clearTimeout(goTimer.current)
        goTimer.current = null
      }
    }

    function handleKeyDown(event: KeyboardEvent) {
      if (event.defaultPrevented) {
        return
      }
      // Ctrl/Cmd+K vale também em campo editável; só não empilha sobre outro modal.
      const atalhoPaleta =
        (event.ctrlKey || event.metaKey) &&
        !event.altKey &&
        !event.shiftKey &&
        event.key.toLowerCase() === 'k'
      if (atalhoPaleta && onPaletaRef.current) {
        event.preventDefault()
        if (!document.querySelector('dialog[open]')) {
          onPaletaRef.current()
        }
        return
      }
      if (pausadoRef.current || event.ctrlKey || event.metaKey || event.altKey) {
        return
      }
      if (focoEmCampoEditavel(event.target)) {
        return
      }

      const key = event.key

      if (aguardandoGo.current) {
        limparGo()
        const rota = rotaPorAtalhoGo(key)
        if (rota) {
          event.preventDefault()
          navigate(rota)
        }
        return
      }

      if (key === '?' || (key === '/' && event.shiftKey)) {
        event.preventDefault()
        onAjudaRef.current()
        return
      }

      if (key === 'n' || key === 'N') {
        event.preventDefault()
        onNovaTarefaRef.current()
        return
      }

      if (key === 'g' || key === 'G') {
        event.preventDefault()
        aguardandoGo.current = true
        goTimer.current = setTimeout(limparGo, GO_TIMEOUT_MS)
      }
    }

    window.addEventListener('keydown', handleKeyDown)
    return () => {
      window.removeEventListener('keydown', handleKeyDown)
      limparGo()
    }
  }, [enabled, navigate])
}
