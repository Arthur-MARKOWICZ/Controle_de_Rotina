import {
  CheckIcon,
  DotsThreeIcon,
  PauseIcon,
  PencilSimpleIcon,
  PlayIcon,
  TrashIcon,
} from '@phosphor-icons/react'
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'

import { ConclusaoEfeitos } from '../conclusao/ConclusaoEfeitos'
import { classesConclusao, useConclusaoAnimada } from '../conclusao/useConclusaoAnimada'
import { abortarExecucao, concluirExecucao } from '../execucao/api/execucaoApi'
import { useSessaoAtiva } from '../execucao/SessaoAtivaContext'
import { Popover } from '../feedback/Popover'
import { useToast } from '../feedback/ToastProvider'
import { diaSemanaDeDataIso } from '../home/explicacaoReservas'
import { dataHojeIso, formatarCapacidadeMinutos } from '../planner/data'
import { TagChipList } from '../tag/TagChip'
import { mensagensFeedbackXp } from '../xp/feedbackXp'
import type { XpConclusao } from '../xp/types'
import { useXpProgress } from '../xp/XpProgressContext'
import {
  concluirHabitoDireto,
  iniciarHabitoAvulso,
  type HabitoDoDia,
  type HabitoResponse,
  type MetricaDia,
  type StatusHabito,
} from './api/habitoApi'
import type { HabitoDrawerState } from './HabitoDrawer'
import { HabitoMetricaControle } from './HabitoMetricaControle'
import { rotuloEstadoMetrica } from './metrica'
import type { EfeitoMetrica } from './useHabitoMetrica'
import {
  seloConclusaoHabito,
  type ResultadoConclusaoHabito,
} from './resultadoConclusaoHabito'
import { useMinutosHabito } from './useMinutosHabito'
import { rotuloDiasSemana } from './validation/habitoForm'

const DRAWER_STATE: HabitoDrawerState = { daLista: true }

const STATUS_LABEL: Record<StatusHabito, string> = {
  ATIVO: 'Ativo',
  PAUSADO: 'Pausado',
}

type Props = {
  habito: HabitoResponse
  feitoHoje?: boolean
  /** Após concluir pelo card: recarrega o selo da lista. */
  onConcluido?: () => void
  acaoId: string | null
  onPausar: (id: string) => void
  onReativar: (id: string) => void
  onExcluir: (id: string, titulo: string) => void
  onRestaurar: (id: string) => void
  arrasteHandle?: ReactNode
  itemRef?: (el: HTMLLIElement | null) => void
  arrastando?: boolean
  /** Item do `/habitos/do-dia` quando o hábito `METRICA` é elegível hoje. */
  metricaDoDia?: HabitoDoDia | null
  /** `do-dia` falhou: contador bloqueado "—/N", sem valor 0. */
  metricaBloqueada?: boolean
  /** Ativo e ausente do `do-dia` (consulta ok). */
  foraDoDia?: boolean
  dataDoDia?: string
  onMetricaAtualizada?: (resposta: MetricaDia) => void
}

export function podeSessaoHabito(habito: HabitoResponse, hojeIso = dataHojeIso()): boolean {
  return (
    !habito.deletada &&
    habito.status === 'ATIVO' &&
    habito.diasSemana.includes(diaSemanaDeDataIso(hojeIso))
  )
}

export function HabitoCard({
  habito,
  feitoHoje = false,
  onConcluido,
  acaoId,
  onPausar,
  onReativar,
  onExcluir,
  onRestaurar,
  arrasteHandle,
  itemRef,
  arrastando = false,
  metricaDoDia = null,
  metricaBloqueada = false,
  foraDoDia = false,
  dataDoDia,
  onMetricaAtualizada,
}: Props) {
  const { pedirMinutos, dialog: minutosDialog } = useMinutosHabito()
  const toast = useToast()
  const { progresso, aplicarProgresso } = useXpProgress()
  const { registrarInicio, refrescarDoDia, sessao, limpar } = useSessaoAtiva()
  const [ocupado, setOcupado] = useState(false)
  const [efeito, setEfeito] = useState<{ xp: number | null; selo: ResultadoConclusaoHabito | null }>({
    xp: null,
    selo: null,
  })
  // O card continua na lista de hábitos: a animação não recolhe, e o refetch só sincroniza a sessão.
  const { estado, reduzido, concluir } = useConclusaoAnimada({
    onSaiu: () => {
      onConcluido?.()
      return refrescarDoDia()
    },
  })
  const animando = estado !== 'ocioso'
  const dias = rotuloDiasSemana(habito.diasSemana)
  const metrica = habito.tipo === 'METRICA'
  const podeSessao = podeSessaoHabito(habito) && !metrica
  const dataMetrica = dataDoDia ?? dataHojeIso()
  const ativo = !habito.deletada && habito.status === 'ATIVO'
  const mostraContador = Boolean(metrica && ativo && (metricaDoDia || metricaBloqueada))
  const metricaElegivel = Boolean(metrica && ativo && metricaDoDia && !metricaBloqueada)
  const [valorMetrica, setValorMetrica] = useState(metricaDoDia?.valor ?? 0)
  const [streakMetrica, setStreakMetrica] = useState(
    metricaDoDia?.streakAtual ?? habito.streakAtual,
  )
  const [efeitoMetrica, setEfeitoMetrica] = useState<EfeitoMetrica>(null)
  const aoValorMetrica = useCallback((valor: number) => {
    setValorMetrica(valor)
  }, [])
  const aoEfeitoMetrica = useCallback((efeito: EfeitoMetrica) => {
    setEfeitoMetrica(efeito)
  }, [])
  const aoMetricaAtualizada = useCallback(
    (resposta: MetricaDia) => {
      setStreakMetrica(resposta.streakAtual)
      onMetricaAtualizada?.(resposta)
    },
    [onMetricaAtualizada],
  )
  const seloMetrica =
    metricaElegivel && valorMetrica > 0
      ? rotuloEstadoMetrica(valorMetrica, metricaDoDia?.metaDiaria ?? habito.metaDiaria ?? 1)
      : ''
  const estadoSelo = valorMetrica >= (metricaDoDia?.metaDiaria ?? habito.metaDiaria ?? 1)
    ? 'completo'
    : 'parcial'
  const feitoHojeTempo = feitoHoje && !metrica
  const streakExibido = metricaElegivel ? streakMetrica : habito.streakAtual
  useEffect(() => {
    if (!metricaDoDia) {
      return
    }
    setValorMetrica(metricaDoDia.valor ?? 0)
    setStreakMetrica(metricaDoDia.streakAtual)
  }, [metricaDoDia])
  const fonteMetrica = metricaDoDia ?? {
    id: habito.id,
    titulo: habito.titulo,
    unidade: habito.unidade,
    metaDiaria: habito.metaDiaria,
    valor: 0,
    xpDoDia: 0,
    streakAtual: habito.streakAtual,
  }
  // Fonte única: a sessão ativa do contexto, reconstruída do servidor (sobrevive ao F5).
  const execucaoId = sessao?.habitoId === habito.id ? sessao.execucaoId : null
  const emAndamento = execucaoId != null
  const pendente = ocupado || animando || acaoId === habito.id
  const destino = `/habitos/${habito.id}`

  function creditarXp(xp: XpConclusao) {
    const nivelAnterior = progresso?.nivel ?? null
    for (const mensagem of mensagensFeedbackXp(xp, nivelAnterior)) {
      toast.success(mensagem)
    }
    aplicarProgresso(xp.progresso)
  }

  async function handleAcao(acao: 'iniciar' | 'concluir') {
    let minutos: number | null = null
    if (acao === 'concluir') {
      minutos = await pedirMinutos(habito.titulo, habito.duracaoMinutos ?? 0)
      if (minutos === null) {
        return
      }
    }
    setOcupado(true)
    try {
      const hoje = dataHojeIso()
      if (acao === 'iniciar') {
        const execucao = await iniciarHabitoAvulso(habito.id, hoje)
        registrarInicio(habito.titulo, habito.duracaoMinutos ?? 0, execucao, { habitoId: habito.id })
        toast.success('Sessão iniciada')
      } else {
        await concluir(async () => {
          const execucao = await concluirHabitoDireto(habito.id, hoje, minutos ?? undefined)
          if (execucao.xp) {
            creditarXp(execucao.xp)
          } else {
            toast.success('Hábito concluído')
          }
          setEfeito({
            xp: execucao.xp?.ganhoNesteRequest ?? null,
            selo: minutos === null ? null : seloConclusaoHabito(minutos, habito.duracaoMinutos ?? 0),
          })
          return execucao
        })
        return
      }
      await refrescarDoDia()
    } catch (error) {
      toast.error(
        error instanceof Error
          ? error.message
          : acao === 'iniciar'
            ? 'Não foi possível iniciar o hábito.'
            : 'Não foi possível concluir o hábito.',
      )
    } finally {
      setOcupado(false)
    }
  }

  async function handleFinalizar() {
    if (!execucaoId) {
      toast.error('Execução não encontrada para finalizar.')
      return
    }
    setOcupado(true)
    try {
      await concluir(async () => {
        const execucao = await concluirExecucao(execucaoId)
        if (execucao.xp) {
          creditarXp(execucao.xp)
        } else {
          toast.success('Sessão concluída')
        }
        // Finalizar pelo timer: a resposta não traz os minutos dedicados, então sem selo.
        setEfeito({ xp: execucao.xp?.ganhoNesteRequest ?? null, selo: null })
        limpar()
        return execucao
      })
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Não foi possível finalizar o hábito.')
    } finally {
      setOcupado(false)
    }
  }

  async function handlePausarSessao() {
    if (!execucaoId) {
      toast.error('Execução não encontrada para pausar.')
      return
    }
    setOcupado(true)
    try {
      await abortarExecucao(execucaoId)
      toast.success('Sessão pausada')
      limpar()
      await refrescarDoDia()
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Não foi possível pausar a sessão.')
    } finally {
      setOcupado(false)
    }
  }

  return (
    <li
      ref={itemRef}
      className={[
        habito.status === 'PAUSADO' || habito.deletada
          ? 'habito-card habito-card--pausado'
          : 'habito-card',
        feitoHojeTempo ? 'habito-card--feito' : '',
        mostraContador ? 'habito-card--com-metrica' : '',
        arrastando ? 'lista-arraste__item--arrastando' : '',
        classesConclusao(estado, {
          parcial: efeito.selo?.tipo === 'PARCIAL',
          reduzido,
          recolhe: false,
        }),
        efeitoMetrica
          ? efeitoMetrica.celebra
            ? classesConclusao('animando', { reduzido: efeitoMetrica.reduzido, recolhe: false })
            : 'conclusao--xp-solto conclusao--movimento'
          : '',
      ]
        .filter(Boolean)
        .join(' ')}
    >
      {animando ? (
        <ConclusaoEfeitos xp={efeito.xp} selo={efeito.selo} reduzido={reduzido} />
      ) : null}
      {efeitoMetrica?.celebra ? (
        <ConclusaoEfeitos xp={efeitoMetrica.xp} reduzido={efeitoMetrica.reduzido} />
      ) : efeitoMetrica ? (
        <span className="conclusao__xp" aria-hidden="true">{`+${efeitoMetrica.xp} XP`}</span>
      ) : null}
      {arrasteHandle}
      <div className="habito-card__principal">
        <Link to={destino} state={DRAWER_STATE} className="habito-card__titulo">
          {habito.titulo}
        </Link>
        <div className="habito-card__meta">
          {feitoHojeTempo ? <span className="habito-card__feito">✓ Feito hoje</span> : null}
          {seloMetrica ? (
            <span className={`habito-metrica__estado habito-metrica__estado--${estadoSelo}`}>
              {seloMetrica}
            </span>
          ) : null}
          {foraDoDia && !habito.deletada && habito.status === 'ATIVO' ? (
            <span className="habito-card__fora-do-dia">Não agendado para hoje</span>
          ) : null}
          <span
            className={
              habito.deletada
                ? 'badge status-deletada'
                : `badge status-${habito.status.toLowerCase()}`
            }
          >
            {habito.deletada ? 'Excluído' : STATUS_LABEL[habito.status]}
          </span>
          {dias ? (
            <span className="habito-card__dias" aria-label={`Dias: ${dias}`}>
              {dias}
            </span>
          ) : null}
          <span className={metrica ? 'habito-card__meta-medida' : undefined}>
            {metrica
              ? `Meta ${habito.metaDiaria ?? 0} ${habito.unidade ?? ''}/dia`
              : formatarCapacidadeMinutos(habito.duracaoMinutos ?? 0)}
          </span>
          {habito.horarioPreferencial ? (
            <span aria-label="Horário preferencial">
              Pref. {habito.horarioPreferencial.slice(0, 5)}
            </span>
          ) : null}
          {!habito.deletada ? (
            <span className="habito-card__streak" aria-label={`Sequência atual ${streakExibido}`}>
              Sequência {streakExibido}
            </span>
          ) : null}
          <TagChipList tags={habito.tags} />
        </div>
      </div>
      <div className="habito-card__acoes">
        {podeSessao && emAndamento ? (
          <>
            <button
              type="button"
              className="btn btn--primary btn--sm"
              disabled={pendente}
              onClick={() => void handleFinalizar()}
              aria-label={`Finalizar ${habito.titulo}`}
            >
              <CheckIcon aria-hidden />
              Finalizar
            </button>
            <button
              type="button"
              className="btn btn--secondary btn--sm btn--icon"
              disabled={pendente}
              onClick={() => void handlePausarSessao()}
              aria-label={`Pausar sessão de ${habito.titulo}`}
              title={`Pausar sessão de ${habito.titulo}`}
            >
              <PauseIcon aria-hidden />
            </button>
          </>
        ) : null}
        {podeSessao && !emAndamento && !feitoHoje ? (
          <>
            <button
              type="button"
              className="btn btn--primary btn--sm"
              disabled={pendente}
              onClick={() => void handleAcao('iniciar')}
              aria-label={`Iniciar ${habito.titulo}`}
            >
              <PlayIcon aria-hidden />
              Iniciar
            </button>
            <button
              type="button"
              className="btn btn--secondary btn--sm btn--icon"
              disabled={pendente}
              onClick={() => void handleAcao('concluir')}
              aria-label={`Concluir ${habito.titulo}`}
              title={`Concluir ${habito.titulo}`}
            >
              <CheckIcon aria-hidden />
            </button>
          </>
        ) : null}
        {/* Editar fica fora do menu só sem ação de sessão; pausado/excluído têm Reativar/Restaurar no lugar. */}
        {!(podeSessao && !feitoHojeTempo) &&
        !metricaElegivel &&
        !habito.deletada &&
        habito.status !== 'PAUSADO' ? (
          <Link to={destino} state={DRAWER_STATE} className="btn btn--ghost btn--sm">
            <PencilSimpleIcon aria-hidden />
            Editar
          </Link>
        ) : null}
        {habito.deletada ? (
          <button
            type="button"
            className="btn btn--ghost btn--sm"
            disabled={pendente}
            onClick={() => onRestaurar(habito.id)}
          >
            {acaoId === habito.id ? 'Restaurando…' : 'Restaurar'}
          </button>
        ) : habito.status === 'PAUSADO' ? (
          <button
            type="button"
            className="btn btn--ghost btn--sm"
            disabled={pendente}
            onClick={() => onReativar(habito.id)}
          >
            {acaoId === habito.id ? 'Reativando…' : 'Reativar'}
          </button>
        ) : null}
        <Popover
          label={<DotsThreeIcon aria-hidden />}
          ariaLabel={`Mais ações de ${habito.titulo}`}
          triggerClassName="btn btn--ghost btn--sm btn--icon"
          align="end"
          fecharAoEscolher
        >
          <div className="menu-acoes" role="group" aria-label={`Ações de ${habito.titulo}`}>
            <Link to={destino} state={DRAWER_STATE} className="menu-acoes__item">
              <PencilSimpleIcon aria-hidden />
              {habito.deletada ? 'Ver' : 'Editar'}
            </Link>
            {!habito.deletada && habito.status === 'ATIVO' ? (
              <button
                type="button"
                className="menu-acoes__item"
                disabled={pendente || emAndamento}
                title={emAndamento ? 'Indisponível com sessão ativa' : undefined}
                onClick={() => onPausar(habito.id)}
              >
                <PauseIcon aria-hidden />
                {acaoId === habito.id ? 'Pausando…' : 'Pausar'}
              </button>
            ) : null}
            {!habito.deletada ? (
              <button
                type="button"
                className="menu-acoes__item menu-acoes__item--perigo"
                disabled={pendente}
                onClick={() => onExcluir(habito.id, habito.titulo)}
              >
                <TrashIcon aria-hidden />
                Excluir
              </button>
            ) : null}
          </div>
        </Popover>
      </div>
      {mostraContador ? (
        <div
          className={[
            'habito-card__metrica',
            metricaBloqueada ? 'habito-card__metrica--bloqueado' : '',
          ]
            .filter(Boolean)
            .join(' ')}
        >
          <HabitoMetricaControle
            habito={{
              id: fonteMetrica.id,
              titulo: habito.titulo,
              unidade: fonteMetrica.unidade ?? habito.unidade,
              metaDiaria: fonteMetrica.metaDiaria ?? habito.metaDiaria,
              valor: metricaBloqueada ? null : (fonteMetrica.valor ?? 0),
              xpDoDia: metricaBloqueada ? 0 : fonteMetrica.xpDoDia,
              streakAtual: fonteMetrica.streakAtual,
            }}
            data={dataMetrica}
            bloqueado={metricaBloqueada}
            onAtualizado={aoMetricaAtualizada}
            onValorAlterado={aoValorMetrica}
            onEfeito={aoEfeitoMetrica}
          />
        </div>
      ) : null}
      {minutosDialog}
    </li>
  )
}
