import { DotsThreeIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useId, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'

export type ItemMenuAcoes = {
  rotulo: string
  /** Link: externo (`<a>`, nova aba) ou, sem `externo`, rota interna do app (`Link` do router, sem recarregar). */
  href?: string
  externo?: boolean
  onSelecionar?: () => void
  perigo?: boolean
  desabilitado?: boolean
  icone?: ReactNode
}

type Props = {
  /** Nome acessível do gatilho ⋯. */
  rotulo: string
  itens: ItemMenuAcoes[]
}

/** Menu ⋯ de ações secundárias: role=menu, setas/Home/End, Esc devolve o foco ao gatilho. */
export function MenuAcoes({ rotulo, itens }: Props) {
  const [aberto, setAberto] = useState(false)
  const raizRef = useRef<HTMLDivElement>(null)
  const gatilhoRef = useRef<HTMLButtonElement>(null)
  const painelRef = useRef<HTMLDivElement>(null)
  const painelId = useId()

  const fechar = useCallback((devolverFoco: boolean) => {
    setAberto(false)
    if (devolverFoco) {
      gatilhoRef.current?.focus()
    }
  }, [])

  function itensHabilitados(): HTMLElement[] {
    return Array.from(painelRef.current?.querySelectorAll<HTMLElement>('[role="menuitem"]:not([aria-disabled="true"])') ?? [])
  }

  useEffect(() => {
    if (aberto) {
      itensHabilitados()[0]?.focus()
    }
  }, [aberto])

  useEffect(() => {
    if (!aberto) {
      return
    }
    function aoClicarFora(event: PointerEvent) {
      if (!raizRef.current?.contains(event.target as Node)) {
        setAberto(false)
      }
    }
    document.addEventListener('pointerdown', aoClicarFora)
    return () => document.removeEventListener('pointerdown', aoClicarFora)
  }, [aberto])

  function aoTeclar(event: React.KeyboardEvent) {
    if (event.key === 'Escape') {
      event.preventDefault()
      fechar(true)
      return
    }
    if (event.key === 'Tab') {
      setAberto(false)
      return
    }
    const lista = itensHabilitados()
    if (lista.length === 0) {
      return
    }
    const atual = lista.indexOf(document.activeElement as HTMLElement)
    let proximo = -1
    if (event.key === 'ArrowDown') {
      proximo = (atual + 1) % lista.length
    } else if (event.key === 'ArrowUp') {
      proximo = (atual - 1 + lista.length) % lista.length
    } else if (event.key === 'Home') {
      proximo = 0
    } else if (event.key === 'End') {
      proximo = lista.length - 1
    }
    if (proximo >= 0) {
      event.preventDefault()
      lista[proximo].focus()
    }
  }

  return (
    <div className="menu-acoes" ref={raizRef} onKeyDown={aberto ? aoTeclar : undefined}>
      <button
        ref={gatilhoRef}
        type="button"
        className="btn btn--secondary btn--sm menu-acoes__gatilho"
        aria-label={rotulo}
        aria-haspopup="menu"
        aria-expanded={aberto}
        aria-controls={aberto ? painelId : undefined}
        onClick={() => setAberto((atual) => !atual)}
        onKeyDown={(event) => {
          if (event.key === 'ArrowDown' && !aberto) {
            event.preventDefault()
            setAberto(true)
          }
        }}
      >
        <DotsThreeIcon aria-hidden weight="bold" />
      </button>
      {aberto ? (
        <div id={painelId} ref={painelRef} role="menu" aria-label={rotulo} className="menu-acoes__painel">
          {itens.map((item) => {
            const classe = `menu-acoes__item${item.perigo ? ' menu-acoes__item--perigo' : ''}`
            if (item.href && !item.desabilitado) {
              const aoSelecionar = () => {
                item.onSelecionar?.()
                fechar(false)
              }
              if (!item.externo) {
                return (
                  <Link key={item.rotulo} role="menuitem" className={classe} to={item.href} onClick={aoSelecionar}>
                    {item.icone}
                    {item.rotulo}
                  </Link>
                )
              }
              return (
                <a
                  key={item.rotulo}
                  role="menuitem"
                  className={classe}
                  href={item.href}
                  target="_blank"
                  rel="noopener noreferrer"
                  onClick={aoSelecionar}
                >
                  {item.icone}
                  {item.rotulo}
                </a>
              )
            }
            return (
              <button
                key={item.rotulo}
                type="button"
                role="menuitem"
                className={classe}
                aria-disabled={item.desabilitado ? 'true' : undefined}
                onClick={() => {
                  if (item.desabilitado) {
                    return
                  }
                  fechar(true)
                  item.onSelecionar?.()
                }}
              >
                {item.icone}
                {item.rotulo}
              </button>
            )
          })}
        </div>
      ) : null}
    </div>
  )
}
