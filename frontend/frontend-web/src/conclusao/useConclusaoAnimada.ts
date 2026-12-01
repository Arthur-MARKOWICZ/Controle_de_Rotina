import { useCallback, useEffect, useRef, useState } from 'react'

export type EstadoConclusao = 'ocioso' | 'animando' | 'saindo'

/** Soma das etapas em `styles/conclusao.css` (varredura, check, pop, "+N XP" e recolher). */
const DURACAO_PADRAO_MS = 1300
/** Com movimento reduzido o estado final fica parado só o bastante para ser lido. */
const DURACAO_REDUZIDA_MS = 900

let duracaoPadraoMs: number | null = null

/** Troca a duração padrão (ms) das conclusões; `null` volta ao valor de produção. Uso em testes. */
export function definirDuracaoConclusaoPadrao(ms: number | null): void {
  duracaoPadraoMs = ms
}

/** Duração (ms) do efeito de conclusão; respeita a troca de duração padrão dos testes. */
export function duracaoConclusaoMs(reduzido: boolean): number {
  return duracaoPadraoMs ?? (reduzido ? DURACAO_REDUZIDA_MS : DURACAO_PADRAO_MS)
}

export function movimentoReduzido(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  )
}

type Opcoes = {
  /** Roda uma vez, depois da animação, normalmente para o refetch que tira o item da lista. */
  onSaiu?: () => void | Promise<void>
  /** Duração total em ms; `0` pula direto para `saindo`. */
  duracao?: number
}

type ClassesConclusao = {
  parcial?: boolean
  reduzido?: boolean
  /** `false` quando o card continua na tela depois (ex.: lista de hábitos): sem recolher. */
  recolhe?: boolean
}

/** Classes do card enquanto a conclusão anima; string vazia quando ocioso. */
export function classesConclusao(
  estado: EstadoConclusao,
  { parcial = false, reduzido = false, recolhe = true }: ClassesConclusao = {},
): string {
  if (estado === 'ocioso') {
    return ''
  }
  return [
    'conclusao',
    'conclusao--ativa',
    parcial ? 'conclusao--parcial' : 'conclusao--meta',
    reduzido ? 'conclusao--reduzido' : 'conclusao--movimento',
    recolhe ? 'conclusao--recolhe' : null,
  ]
    .filter(Boolean)
    .join(' ')
}

/**
 * Orquestra o feedback de conclusão: só anima depois da promessa resolver (2xx), segura o item
 * durante a animação e só então chama `onSaiu`. Falha da promessa relança e não anima.
 */
export function useConclusaoAnimada({ onSaiu, duracao }: Opcoes = {}) {
  const [estado, setEstado] = useState<EstadoConclusao>('ocioso')
  const [reduzido, setReduzido] = useState(false)
  const ocupadoRef = useRef(false)
  const montadoRef = useRef(true)
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const onSaiuRef = useRef(onSaiu)
  const duracaoRef = useRef(duracao)

  useEffect(() => {
    onSaiuRef.current = onSaiu
    duracaoRef.current = duracao
  })

  useEffect(() => {
    montadoRef.current = true
    return () => {
      montadoRef.current = false
      if (timerRef.current) {
        clearTimeout(timerRef.current)
        timerRef.current = null
      }
    }
  }, [])

  const sair = useCallback(async () => {
    if (!montadoRef.current) {
      return
    }
    setEstado('saindo')
    try {
      await onSaiuRef.current?.()
    } finally {
      ocupadoRef.current = false
      if (montadoRef.current) {
        setEstado('ocioso')
      }
    }
  }, [])

  const concluir = useCallback(
    async <T>(acao: () => Promise<T>): Promise<T | undefined> => {
      if (ocupadoRef.current) {
        return undefined
      }
      ocupadoRef.current = true
      let resultado: T
      try {
        resultado = await acao()
      } catch (erro) {
        ocupadoRef.current = false
        throw erro
      }
      if (!montadoRef.current) {
        ocupadoRef.current = false
        return resultado
      }
      const reduz = movimentoReduzido()
      const ms =
        duracaoRef.current ?? duracaoPadraoMs ?? (reduz ? DURACAO_REDUZIDA_MS : DURACAO_PADRAO_MS)
      setReduzido(reduz)
      if (ms <= 0) {
        void sair()
        return resultado
      }
      setEstado('animando')
      timerRef.current = setTimeout(() => {
        timerRef.current = null
        void sair()
      }, ms)
      return resultado
    },
    [sair],
  )

  return { estado, reduzido, concluir }
}
