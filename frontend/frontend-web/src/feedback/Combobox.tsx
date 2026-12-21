import { useEffect, useId, useMemo, useRef, useState, type ReactNode } from 'react'

export type ItemCombobox = {
  id: string
  rotulo: string
  /** Mostrado ao lado de um item desabilitado (ex.: nome do projeto que já usa o repo). */
  motivoDesabilitado?: string
  desabilitado?: boolean
}

type Props = {
  rotulo: string
  itens: ItemCombobox[]
  /** Id do item escolhido (mostrado no campo quando fechado). */
  valor: string | null
  onEscolher: (id: string) => void
  placeholder?: string
  textoVazio?: string
  /** Ajuda fixa no fim da lista (ex.: "Liberar no GitHub", "Atualizar"). */
  rodape?: ReactNode
  disabled?: boolean
}

function normalizar(texto: string): string {
  return texto.toLowerCase()
}

/** Seleção com busca (ARIA combobox/listbox): setas, Enter, Esc; itens desabilitados não são escolhíveis. */
export function Combobox({
  rotulo,
  itens,
  valor,
  onEscolher,
  placeholder = 'Buscar…',
  textoVazio = 'Nenhum item encontrado',
  rodape,
  disabled = false,
}: Props) {
  const [aberto, setAberto] = useState(false)
  const [busca, setBusca] = useState('')
  const [ativo, setAtivo] = useState(0)
  const raizRef = useRef<HTMLDivElement>(null)
  const listaId = useId()

  const filtrados = useMemo(() => {
    const termo = normalizar(busca.trim())
    return termo ? itens.filter((item) => normalizar(item.rotulo).includes(termo)) : itens
  }, [itens, busca])

  useEffect(() => {
    if (!aberto) {
      return
    }
    function aoClicarFora(event: PointerEvent) {
      if (!raizRef.current?.contains(event.target as Node)) {
        setAberto(false)
        setBusca('')
      }
    }
    document.addEventListener('pointerdown', aoClicarFora)
    return () => document.removeEventListener('pointerdown', aoClicarFora)
  }, [aberto])

  // `itens` pode encolher com o painel aberto: o índice ativo nunca passa do fim da lista filtrada.
  const indiceAtivo = Math.min(ativo, Math.max(filtrados.length - 1, 0))
  const escolhido = itens.find((item) => item.id === valor)
  const idDaOpcao = (indice: number) => `${listaId}-op-${indice}`

  function escolher(item: ItemCombobox) {
    if (item.desabilitado) {
      return
    }
    onEscolher(item.id)
    setAberto(false)
    setBusca('')
  }

  function mover(passo: number) {
    if (filtrados.length === 0) {
      return
    }
    setAtivo((indiceAtivo + passo + filtrados.length) % filtrados.length)
  }

  function aoTeclar(event: React.KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      if (!aberto) {
        setAberto(true)
      } else {
        mover(1)
      }
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      mover(-1)
    } else if (event.key === 'Enter' && aberto) {
      event.preventDefault()
      const item = filtrados[indiceAtivo]
      if (item) {
        escolher(item)
      }
    } else if (event.key === 'Escape' && aberto) {
      event.preventDefault()
      setAberto(false)
      setBusca('')
    }
  }

  return (
    <div
      className="combobox"
      ref={raizRef}
      onBlur={(event) => {
        // Tab ou clique fora: fecha quando o foco sai do combobox (campo + painel).
        if (aberto && !event.currentTarget.contains(event.relatedTarget as Node | null)) {
          setAberto(false)
          setBusca('')
        }
      }}
    >
      <input
        type="text"
        role="combobox"
        className="combobox__campo"
        aria-label={rotulo}
        aria-expanded={aberto}
        aria-controls={aberto ? listaId : undefined}
        aria-autocomplete="list"
        aria-activedescendant={aberto && filtrados[indiceAtivo] ? idDaOpcao(indiceAtivo) : undefined}
        autoComplete="off"
        disabled={disabled}
        placeholder={aberto ? placeholder : (escolhido?.rotulo ?? placeholder)}
        value={busca}
        onFocus={() => setAberto(true)}
        onClick={() => setAberto(true)}
        onChange={(event) => {
          setBusca(event.target.value)
          setAtivo(0)
          setAberto(true)
        }}
        onKeyDown={aoTeclar}
      />
      {aberto ? (
        <div className="combobox__painel" onPointerDown={(event) => event.preventDefault()}>
          <ul id={listaId} role="listbox" aria-label={rotulo} className="combobox__lista">
            {filtrados.map((item, indice) => (
              <li
                key={item.id}
                id={idDaOpcao(indice)}
                role="option"
                aria-selected={item.id === valor}
                aria-disabled={item.desabilitado ? 'true' : undefined}
                className={`combobox__opcao${indice === indiceAtivo ? ' combobox__opcao--ativa' : ''}`}
                onPointerDown={(event) => event.preventDefault()}
                onClick={() => escolher(item)}
              >
                <span>{item.rotulo}</span>
                {item.desabilitado && item.motivoDesabilitado ? (
                  <span className="combobox__motivo">{item.motivoDesabilitado}</span>
                ) : null}
              </li>
            ))}
          </ul>
          {filtrados.length === 0 ? <p className="combobox__vazio">{textoVazio}</p> : null}
          {rodape ? <div className="combobox__rodape">{rodape}</div> : null}
        </div>
      ) : null}
    </div>
  )
}
