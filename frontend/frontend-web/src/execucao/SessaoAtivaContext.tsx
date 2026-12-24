import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react'

import { ConclusaoEfeitos } from '../conclusao/ConclusaoEfeitos'
import { classesConclusao, useConclusaoAnimada } from '../conclusao/useConclusaoAnimada'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import { useToast } from '../feedback/ToastProvider'
import { BlocoAtivo } from '../home/BlocoAtivo'
import type { FasePomodoro } from '../home/PomodoroControles'
import { mensagensFeedbackXp } from '../xp/feedbackXp'
import type { XpConclusao } from '../xp/types'
import { useXpProgress } from '../xp/XpProgressContext'
import {
  abortarExecucao,
  buscarSessaoAtiva,
  concluirExecucao,
  pausarExecucao,
  retomarExecucao,
  tituloDoItemExecucao,
  type ExecucaoResponse,
  type ItemExecucaoResponse,
} from './api/execucaoApi'
import { segundosFocoDecorridos } from './data'
import {
  derivarCicloDoFoco,
  lerCicloPomodoro,
  lerPreferenciaPomodoro,
  preferenciaPomodoroValida,
  salvarCicloPomodoro,
  salvarPreferenciaPomodoro,
  type PreferenciaPomodoro,
} from './pomodoroPreference'
import { tocarSinalPomodoro } from './pomodoroSom'

export type SessaoAtiva = {
  execucaoId: string | null
  blocoId: string
  titulo: string
  duracaoMinutos: number
  iniciadoEm: string | null
  habitoId?: string | null
  pausaAtiva?: boolean
  pausaIniciadaEm?: string | null
  segundosPausaAcumulados?: number
}

type OrigemSessao = {
  habitoId?: string
}

type SessaoAtivaContextValue = {
  sessao: SessaoAtiva | null
  ocupado: boolean
  definirSessao: (sessao: SessaoAtiva) => void
  registrarInicio: (
    titulo: string,
    duracaoMinutos: number,
    execucao: ExecucaoResponse,
    origem?: OrigemSessao,
  ) => void
  refrescarDoDia: () => Promise<void>
  limpar: () => void
}

const SessaoAtivaContext = createContext<SessaoAtivaContextValue | null>(null)

function pausaDaExecucao(execucao: ExecucaoResponse): Pick<
  SessaoAtiva,
  'pausaAtiva' | 'pausaIniciadaEm' | 'segundosPausaAcumulados'
> {
  return {
    pausaAtiva: execucao.pausaAtiva === true,
    pausaIniciadaEm: execucao.pausaIniciadaEm ?? null,
    segundosPausaAcumulados: execucao.segundosPausaAcumulados ?? 0,
  }
}

function itemParaSessao(item: ItemExecucaoResponse): SessaoAtiva | null {
  if (!item.execucao.id) {
    return null
  }
  return {
    execucaoId: item.execucao.id,
    blocoId: item.bloco.id,
    titulo: tituloDoItemExecucao(item),
    duracaoMinutos: item.bloco.duracaoMinutos,
    iniciadoEm: item.execucao.iniciadoEm,
    habitoId: item.habitoResumo?.id ?? null,
    ...pausaDaExecucao(item.execucao),
  }
}

function sessaoDaExecucao(
  atual: SessaoAtiva,
  execucao: ExecucaoResponse,
): SessaoAtiva {
  return {
    ...atual,
    iniciadoEm: execucao.iniciadoEm ?? atual.iniciadoEm,
    ...pausaDaExecucao(execucao),
  }
}

export function SessaoAtivaProvider({ children }: { children: ReactNode }) {
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()
  const { progresso, aplicarProgresso } = useXpProgress()
  const [sessao, setSessao] = useState<SessaoAtiva | null>(null)
  const [ocupado, setOcupado] = useState(false)
  const [ganhoXp, setGanhoXp] = useState<number | null>(null)
  const [preferencia, setPreferencia] = useState<PreferenciaPomodoro>(() => lerPreferenciaPomodoro())
  const [ciclosFocoFeitos, setCiclosFocoFeitos] = useState(0)
  const [focoSegundosInicioCiclo, setFocoSegundosInicioCiclo] = useState(0)
  const [pularOferta, setPularOferta] = useState(false)
  const [agoraTick, setAgoraTick] = useState(() => Date.now())
  const sinalTocadoRef = useRef(false)
  const xpFinalizadoRef = useRef<XpConclusao | null>(null)
  const versaoRef = useRef(0)

  const aplicarLocal = useCallback((proxima: SessaoAtiva | null) => {
    versaoRef.current += 1
    setSessao(proxima)
  }, [])

  const { estado, reduzido, concluir } = useConclusaoAnimada({
    onSaiu: () => {
      aplicarLocal(null)
      window.dispatchEvent(
        new CustomEvent('sessao-ativa:atualizada', {
          detail: { xp: xpFinalizadoRef.current },
        }),
      )
      xpFinalizadoRef.current = null
    },
  })
  const animando = estado !== 'ocioso'

  const refrescarDoDia = useCallback(async () => {
    const versao = ++versaoRef.current
    try {
      const ativo = await buscarSessaoAtiva()
      if (versao !== versaoRef.current) {
        return
      }
      setSessao(ativo ? itemParaSessao(ativo) : null)
    } catch {
      // Mantém a sessão já exibida se a consulta falhar (rede, 5xx, HTML do proxy).
    }
  }, [])

  useEffect(() => {
    void refrescarDoDia()
  }, [refrescarDoDia])

  useEffect(() => {
    if (!sessao?.execucaoId) {
      return
    }
    const salvo = lerCicloPomodoro(sessao.execucaoId)
    if (salvo) {
      setCiclosFocoFeitos(salvo.ciclosFocoFeitos)
      setFocoSegundosInicioCiclo(salvo.focoSegundosInicioCiclo)
    } else if (sessao.iniciadoEm) {
      const derivado = derivarCicloDoFoco(
        segundosFocoDecorridos(sessao.iniciadoEm, new Date(), {
          pausaAtiva: sessao.pausaAtiva,
          pausaIniciadaEm: sessao.pausaIniciadaEm,
          segundosPausaAcumulados: sessao.segundosPausaAcumulados,
        }),
        preferencia.focoMin,
      )
      setCiclosFocoFeitos(derivado.ciclosFocoFeitos)
      setFocoSegundosInicioCiclo(derivado.focoSegundosInicioCiclo)
    } else {
      setCiclosFocoFeitos(0)
      setFocoSegundosInicioCiclo(0)
    }
    setPularOferta(false)
    sinalTocadoRef.current = false
    // Só recarrega o ciclo ao trocar de execução; pausa/preferência não devem resetar o progresso.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sessao?.execucaoId])

  useEffect(() => {
    if (!sessao?.iniciadoEm || !(preferencia.ligado || sessao.pausaAtiva)) {
      return
    }
    const id = window.setInterval(() => setAgoraTick(Date.now()), 1000)
    return () => window.clearInterval(id)
  }, [preferencia.ligado, sessao?.iniciadoEm, sessao?.pausaAtiva])

  const segundosFoco = sessao?.iniciadoEm
    ? segundosFocoDecorridos(sessao.iniciadoEm, new Date(agoraTick), {
        pausaAtiva: sessao.pausaAtiva,
        pausaIniciadaEm: sessao.pausaIniciadaEm,
        segundosPausaAcumulados: sessao.segundosPausaAcumulados,
      })
    : 0
  const segundosFocoNoCiclo = Math.max(0, segundosFoco - focoSegundosInicioCiclo)

  useEffect(() => {
    if (segundosFocoNoCiclo < preferencia.focoMin * 60) {
      setPularOferta(false)
    }
  }, [preferencia.focoMin, segundosFocoNoCiclo])
  const segundosPausaDecorridos =
    sessao?.pausaAtiva && sessao.pausaIniciadaEm
      ? Math.max(0, Math.floor((agoraTick - Date.parse(sessao.pausaIniciadaEm)) / 1000))
      : 0

  const fase: FasePomodoro = sessao?.pausaAtiva
    ? 'pausa'
    : preferencia.ligado &&
        !pularOferta &&
        segundosFocoNoCiclo >= preferencia.focoMin * 60
      ? 'oferecer-pausa'
      : 'foco'

  useEffect(() => {
    if (fase === 'oferecer-pausa' && !sinalTocadoRef.current) {
      sinalTocadoRef.current = true
      tocarSinalPomodoro()
    }
    if (fase !== 'oferecer-pausa') {
      sinalTocadoRef.current = false
    }
  }, [fase])

  const persistirCiclo = useCallback(
    (execucaoId: string, ciclos: number, inicio: number) => {
      setCiclosFocoFeitos(ciclos)
      setFocoSegundosInicioCiclo(inicio)
      salvarCicloPomodoro({
        execucaoId,
        ciclosFocoFeitos: ciclos,
        focoSegundosInicioCiclo: inicio,
      })
    },
    [],
  )

  const definirSessao = useCallback(
    (proxima: SessaoAtiva) => {
      aplicarLocal(proxima)
    },
    [aplicarLocal],
  )

  const limpar = useCallback(() => {
    aplicarLocal(null)
  }, [aplicarLocal])

  const registrarInicio = useCallback(
    (
      titulo: string,
      duracaoMinutos: number,
      execucao: ExecucaoResponse,
      origem?: OrigemSessao,
    ) => {
      if (!execucao.blocoPlanoId) {
        return
      }
      aplicarLocal({
        execucaoId: execucao.id,
        blocoId: execucao.blocoPlanoId,
        titulo,
        duracaoMinutos,
        iniciadoEm: execucao.iniciadoEm,
        habitoId: origem?.habitoId ?? null,
        ...pausaDaExecucao(execucao),
      })
    },
    [aplicarLocal],
  )

  const handleConcluir = useCallback(async () => {
    if (!sessao?.execucaoId) {
      return
    }
    setOcupado(true)
    try {
      await concluir(async () => {
        const resultado = await concluirExecucao(sessao.execucaoId!)
        const xp = resultado.xp
        if (xp) {
          const nivelAnterior = progresso?.nivel ?? null
          for (const mensagem of mensagensFeedbackXp(xp, nivelAnterior)) {
            toast.success(mensagem)
          }
          aplicarProgresso(xp.progresso)
        } else {
          toast.success('Sessão concluída')
        }
        xpFinalizadoRef.current = xp ?? null
        setGanhoXp(xp?.ganhoNesteRequest ?? null)
        return resultado
      })
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Não foi possível concluir a sessão.')
    } finally {
      setOcupado(false)
    }
  }, [aplicarProgresso, concluir, progresso?.nivel, sessao, toast])

  const handleAbortar = useCallback(async () => {
    if (!sessao?.execucaoId) {
      return
    }
    const confirmado = await confirm({
      title: 'Abortar execução?',
      message: 'Abortar interrompe o bloco em andamento. Esta ação não pode ser desfeita na UI.',
      confirmLabel: 'Abortar',
    })
    if (!confirmado) {
      return
    }
    setOcupado(true)
    try {
      await abortarExecucao(sessao.execucaoId)
      toast.success('Sessão abortada')
      aplicarLocal(null)
      window.dispatchEvent(new CustomEvent('sessao-ativa:atualizada', { detail: {} }))
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Não foi possível abortar a sessão.')
    } finally {
      setOcupado(false)
    }
  }, [aplicarLocal, confirm, sessao, toast])

  const handleAlternarPomodoro = useCallback((ligado: boolean) => {
    setPreferencia((atual) => {
      const proxima = { ...atual, ligado }
      salvarPreferenciaPomodoro(proxima)
      return proxima
    })
  }, [])

  const handleSalvarPreferencia = useCallback((proxima: PreferenciaPomodoro) => {
    if (!preferenciaPomodoroValida(proxima)) {
      return false
    }
    if (!salvarPreferenciaPomodoro(proxima)) {
      toast.error('Não foi possível salvar a configuração do Pomodoro.')
      return false
    }
    setPreferencia(proxima)
    return true
  }, [toast])

  const handleIniciarPausa = useCallback(async () => {
    if (!sessao?.execucaoId) {
      return
    }
    setOcupado(true)
    try {
      const resultado = await pausarExecucao(sessao.execucaoId)
      aplicarLocal(sessaoDaExecucao(sessao, resultado))
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Não foi possível iniciar a pausa Pomodoro.')
    } finally {
      setOcupado(false)
    }
  }, [aplicarLocal, sessao, toast])

  const handlePularPausa = useCallback(() => {
    if (!sessao?.execucaoId) {
      return
    }
    const ciclos = ciclosFocoFeitos + 1
    persistirCiclo(sessao.execucaoId, ciclos, segundosFoco)
    setPularOferta(true)
  }, [ciclosFocoFeitos, persistirCiclo, segundosFoco, sessao])

  const handleRetomarFoco = useCallback(async () => {
    if (!sessao?.execucaoId) {
      return
    }
    setOcupado(true)
    try {
      const resultado = await retomarExecucao(sessao.execucaoId)
      aplicarLocal(sessaoDaExecucao(sessao, resultado))
      const ciclos = ciclosFocoFeitos + 1
      persistirCiclo(sessao.execucaoId, ciclos, segundosFoco)
      setPularOferta(false)
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Não foi possível retomar o foco Pomodoro.')
    } finally {
      setOcupado(false)
    }
  }, [aplicarLocal, ciclosFocoFeitos, persistirCiclo, segundosFoco, sessao, toast])

  const value = useMemo(
    () => ({
      sessao,
      ocupado,
      definirSessao,
      registrarInicio,
      refrescarDoDia,
      limpar,
    }),
    [definirSessao, limpar, ocupado, refrescarDoDia, registrarInicio, sessao],
  )

  return (
    <SessaoAtivaContext.Provider value={value}>
      {confirmDialog}
      {children}
      {sessao ? (
        <div className="app-shell__sessao-ativa">
          <BlocoAtivo
            titulo={sessao.titulo}
            duracaoMinutos={sessao.duracaoMinutos}
            iniciadoEm={sessao.iniciadoEm}
            ocupado={ocupado || animando || sessao.execucaoId == null}
            classeConclusao={classesConclusao(estado, { reduzido, recolhe: false })}
            efeitosConclusao={
              animando ? <ConclusaoEfeitos xp={ganhoXp} reduzido={reduzido} /> : null
            }
            pausa={{
              pausaAtiva: sessao.pausaAtiva,
              pausaIniciadaEm: sessao.pausaIniciadaEm,
              segundosPausaAcumulados: sessao.segundosPausaAcumulados,
            }}
            pomodoro={{
              preferencia,
              fase,
              ciclosFocoFeitos,
              segundosFocoNoCiclo,
              segundosPausaDecorridos,
              onAlternar: handleAlternarPomodoro,
              onSalvarPreferencia: handleSalvarPreferencia,
              onIniciarPausa: () => void handleIniciarPausa(),
              onPularPausa: handlePularPausa,
              onRetomarFoco: () => void handleRetomarFoco(),
            }}
            onConcluir={() => void handleConcluir()}
            onAbortar={() => void handleAbortar()}
          />
        </div>
      ) : null}
    </SessaoAtivaContext.Provider>
  )
}

export function useSessaoAtiva(): SessaoAtivaContextValue {
  const ctx = useContext(SessaoAtivaContext)
  if (!ctx) {
    throw new Error('useSessaoAtiva deve ser usado dentro de SessaoAtivaProvider')
  }
  return ctx
}
