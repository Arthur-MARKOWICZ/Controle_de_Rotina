import { CheckIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, Outlet, useLocation, useSearchParams } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { useConfirmDialog } from '../../feedback/useConfirmDialog'
import { useToast } from '../../feedback/ToastProvider'
import { ArrasteHandle } from '../../lista/ArrasteHandle'
import { compararOrdem } from '../../lista/listaOrdem'
import { useListaArrastavel } from '../../lista/useListaArrastavel'
import {
  excluirHabito,
  listarHabitos,
  listarHabitosDoDia,
  pausarHabito,
  reativarHabito,
  restaurarHabito,
  reordenarHabitos,
  type HabitoDoDia,
  type HabitoResponse,
  type MetricaDia,
  type PageHabito,
} from '../api/habitoApi'
import { HabitoCard } from '../HabitoCard'
import type { HabitoDrawerState, HabitosOutletContext } from '../HabitoDrawer'
import { TagFiltroPopover } from '../../tag/TagFiltroPopover'
import { lerTagIdsDaUrl, escreverTagIdsNaUrl } from '../../tag/listaTagUrl'
import { ordenarPorTagMatch } from '../../tag/tagMatch'
import { PageHeader } from '../../layout/PageHeader'
import { dataHojeIso } from '../../planner/data'
import { diaSemanaDeDataIso } from '../../home/explicacaoReservas'

const DRAWER_STATE: HabitoDrawerState = { daLista: true }

type Visao = 'ATIVO' | 'PAUSADO' | 'EXCLUIDOS'

const VISOES: { id: Visao; label: string }[] = [
  { id: 'ATIVO', label: 'Ativos' },
  { id: 'PAUSADO', label: 'Pausados' },
  { id: 'EXCLUIDOS', label: 'Excluídos' },
]

function lerVisaoDaUrl(params: URLSearchParams): Visao {
  const status = params.get('status')
  if (params.get('somenteDeletadas') === 'true' || status === 'EXCLUIDOS') {
    return 'EXCLUIDOS'
  }
  return status === 'PAUSADO' ? 'PAUSADO' : 'ATIVO'
}

function lerPageDaUrl(params: URLSearchParams): number {
  return Math.max(0, Number(params.get('page') ?? 0) || 0)
}

function HabitosLista({
  habitos,
  tagIds,
  visao,
  acaoId,
  feitosHoje,
  doDiaPorId,
  doDiaFalhou,
  dataDoDia,
  onMetricaAtualizada,
  onConcluido,
  onPausar,
  onReativar,
  onExcluir,
  onRestaurar,
  onReordenar,
}: {
  habitos: HabitoResponse[]
  tagIds: string[]
  visao: Visao
  acaoId: string | null
  feitosHoje: Set<string>
  doDiaPorId: Map<string, HabitoDoDia>
  doDiaFalhou: boolean
  dataDoDia: string
  onMetricaAtualizada: (resposta: MetricaDia) => void
  onConcluido: () => void
  onPausar: (id: string) => void
  onReativar: (id: string) => void
  onExcluir: (id: string, titulo: string) => void
  onRestaurar: (id: string) => void
  onReordenar: (ids: string[]) => void | Promise<void>
}) {
  const podeArrastar = visao !== 'EXCLUIDOS' && tagIds.length < 2
  const ordenados = useMemo(
    () =>
      podeArrastar ? [...habitos].sort(compararOrdem) : ordenarPorTagMatch(habitos, tagIds),
    [habitos, tagIds, podeArrastar],
  )
  const ids = useMemo(() => ordenados.map((habito) => habito.id), [ordenados])
  const { idsVisiveis, arrastandoId, registrarItem, handleProps } = useListaArrastavel({
    ids,
    onReordenar,
    disabled: !podeArrastar,
  })
  const porId = useMemo(
    () => new Map(ordenados.map((habito) => [habito.id, habito])),
    [ordenados],
  )

  return (
    <ul className="habito-cards">
      {idsVisiveis.map((id) => {
        const habito = porId.get(id)
        if (!habito) {
          return null
        }
        const doDia = doDiaPorId.get(habito.id) ?? null
        const metrica = habito.tipo === 'METRICA'
        const ativoHoje =
          visao === 'ATIVO' &&
          !habito.deletada &&
          habito.status === 'ATIVO' &&
          habito.diasSemana.includes(diaSemanaDeDataIso(dataDoDia))
        const metricaElegivel = Boolean(metrica && doDia && !doDiaFalhou && visao === 'ATIVO')
        const metricaBloqueada = Boolean(metrica && doDiaFalhou && ativoHoje)
        const foraDoDia = Boolean(
          visao === 'ATIVO' &&
            !habito.deletada &&
            habito.status === 'ATIVO' &&
            !doDiaFalhou &&
            !doDia,
        )
        return (
          <HabitoCard
            key={habito.id}
            habito={
              metricaElegivel && doDia
                ? { ...habito, streakAtual: doDia.streakAtual }
                : habito
            }
            feitoHoje={feitosHoje.has(habito.id)}
            metricaDoDia={metricaElegivel ? doDia : null}
            metricaBloqueada={metricaBloqueada}
            foraDoDia={foraDoDia}
            dataDoDia={dataDoDia}
            onMetricaAtualizada={onMetricaAtualizada}
            onConcluido={onConcluido}
            acaoId={acaoId}
            onPausar={onPausar}
            onReativar={onReativar}
            onExcluir={onExcluir}
            onRestaurar={onRestaurar}
            arrastando={arrastandoId === habito.id}
            itemRef={(el) => registrarItem(habito.id, el)}
            arrasteHandle={
              <ArrasteHandle
                label={`Reordenar ${habito.titulo}`}
                disabled={!podeArrastar}
                {...handleProps(habito.id)}
              />
            }
          />
        )
      })}
    </ul>
  )
}

export function HabitosPage() {
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()
  const location = useLocation()
  const [searchParams, setSearchParams] = useSearchParams()
  const visao = lerVisaoDaUrl(searchParams)
  const page = lerPageDaUrl(searchParams)
  const tagIds = useMemo(() => lerTagIdsDaUrl(searchParams), [searchParams])

  const [resultado, setResultado] = useState<PageHabito | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)
  const [acaoId, setAcaoId] = useState<string | null>(null)
  const [recarregarEm, setRecarregarEm] = useState(0)
  const [feitosHoje, setFeitosHoje] = useState<Set<string>>(new Set())
  const [doDiaPorId, setDoDiaPorId] = useState<Map<string, HabitoDoDia>>(new Map())
  const [doDiaFalhou, setDoDiaFalhou] = useState(false)
  const [dataDoDia, setDataDoDia] = useState(() => dataHojeIso())
  const [tentandoDoDia, setTentandoDoDia] = useState(false)
  const [anuncioDoDia, setAnuncioDoDia] = useState('')
  const cargaSeqRef = useRef(0)
  const versaoMetricaRef = useRef<Map<string, number>>(new Map())
  const avisoDoDiaRef = useRef<HTMLDivElement>(null)
  const recuperadoRef = useRef<HTMLParagraphElement>(null)

  function escreverUrl(proximo: { visao: Visao; page: number; tagIds: string[] }) {
    let params = new URLSearchParams()
    if (proximo.visao === 'PAUSADO') {
      params.set('status', 'PAUSADO')
    } else if (proximo.visao === 'EXCLUIDOS') {
      params.set('somenteDeletadas', 'true')
    }
    if (proximo.page > 0) {
      params.set('page', String(proximo.page))
    }
    params = escreverTagIdsNaUrl(params, proximo.tagIds)
    setSearchParams(params, { replace: true })
  }

  function aplicarVisao(proximo: Visao) {
    escreverUrl({ visao: proximo, page: 0, tagIds })
  }

  function irParaPagina(proximo: number) {
    escreverUrl({ visao, page: Math.max(0, proximo), tagIds })
  }

  function aplicarFiltroTags(proximos: string[]) {
    escreverUrl({ visao, page: 0, tagIds: proximos })
  }

  function aplicarDoDia(itens: HabitoDoDia[], data: string, seqInicio: number) {
    const mapa = new Map(itens.map((item) => [item.id, item]))
    setDoDiaPorId((atual) => {
      const proximo = new Map(mapa)
      for (const [id, versao] of versaoMetricaRef.current) {
        if (versao > seqInicio && atual.has(id)) {
          proximo.set(id, atual.get(id) as HabitoDoDia)
        }
      }
      setFeitosHoje(
        new Set(
          [...proximo.values()].filter((h) => h.cumprido).map((h) => h.id),
        ),
      )
      return proximo
    })
    setDoDiaFalhou(false)
    setDataDoDia(data)
  }

  useEffect(() => {
    let ativo = true
    const seqInicio = cargaSeqRef.current + 1
    cargaSeqRef.current = seqInicio

    async function carregar() {
      const primeiraCarga = resultado == null
      if (primeiraCarga) {
        setCarregando(true)
      }
      setErro(null)
      const data = dataHojeIso()
      const doDia = listarHabitosDoDia(data)
        .then((itens) => ({ ok: true as const, itens }))
        .catch(() => ({ ok: false as const, itens: [] as HabitoDoDia[] }))
      try {
        const paginaHabitos = await listarHabitos(
          visao === 'EXCLUIDOS'
            ? { somenteDeletadas: true, page, size: 20, tagIds: tagIds.length ? tagIds : undefined }
            : {
                status: visao,
                page,
                size: 20,
                tagIds: tagIds.length ? tagIds : undefined,
              },
        )
        const dia = await doDia
        if (ativo) {
          setResultado(paginaHabitos)
          setDataDoDia(data)
          if (dia.ok) {
            aplicarDoDia(dia.itens, data, seqInicio)
            setAnuncioDoDia('')
          } else {
            setDoDiaFalhou(true)
            setDoDiaPorId(new Map())
            setFeitosHoje(new Set())
          }
        }
      } catch {
        if (ativo) {
          setErro('Não foi possível carregar os hábitos.')
          setResultado(null)
        }
      } finally {
        if (ativo) {
          setCarregando(false)
        }
      }
    }

    void carregar()
    return () => {
      ativo = false
    }
  }, [visao, page, tagIds, recarregarEm])

  const aoMetricaAtualizada = useCallback((resposta: MetricaDia) => {
    const versao = cargaSeqRef.current + 1
    versaoMetricaRef.current.set(resposta.habitoId, versao)
    setDoDiaPorId((atual) => {
      const item = atual.get(resposta.habitoId)
      if (!item) {
        return atual
      }
      const proximo = new Map(atual)
      proximo.set(resposta.habitoId, {
        ...item,
        valor: resposta.valor,
        metaDiaria: resposta.metaDia,
        estado: resposta.estado,
        superou: resposta.superou,
        xpDoDia: resposta.xpDoDia,
        streakAtual: resposta.streakAtual,
        cumprido: resposta.valor > 0,
      })
      return proximo
    })
    setFeitosHoje((atual) => {
      const proximo = new Set(atual)
      if (resposta.valor > 0) {
        proximo.add(resposta.habitoId)
      } else {
        proximo.delete(resposta.habitoId)
      }
      return proximo
    })
  }, [])

  async function tentarDoDiaDeNovo() {
    setTentandoDoDia(true)
    const data = dataDoDia || dataHojeIso()
    const seqInicio = cargaSeqRef.current
    try {
      const itens = await listarHabitosDoDia(data)
      aplicarDoDia(itens, data, seqInicio)
      setAnuncioDoDia('Progresso de hoje carregado.')
      queueMicrotask(() => recuperadoRef.current?.focus())
    } catch {
      setDoDiaFalhou(true)
      queueMicrotask(() => avisoDoDiaRef.current?.querySelector('button')?.focus())
    } finally {
      setTentandoDoDia(false)
    }
  }

  const aoCriar = useCallback((_habito: HabitoResponse) => {
    setRecarregarEm((n) => n + 1)
  }, [])

  const outletContext: HabitosOutletContext = { aoCriar }

  async function handlePausar(id: string) {
    setErro(null)
    setAcaoId(id)
    try {
      await pausarHabito(id)
      setRecarregarEm((n) => n + 1)
      toast.success('Hábito pausado')
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : 'Não foi possível pausar o hábito.')
    } finally {
      setAcaoId(null)
    }
  }

  async function handleReativar(id: string) {
    setErro(null)
    setAcaoId(id)
    try {
      await reativarHabito(id)
      setRecarregarEm((n) => n + 1)
      toast.success('Hábito reativado')
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : 'Não foi possível reativar o hábito.')
    } finally {
      setAcaoId(null)
    }
  }

  async function handleExcluir(id: string, titulo: string) {
    const confirmado = await confirm({
      title: 'Excluir hábito?',
      message: `“${titulo}” deixará de entrar no plano. Você pode restaurá-lo na visão Excluídos.`,
      confirmLabel: 'Excluir',
    })
    if (!confirmado) {
      return
    }
    setErro(null)
    setAcaoId(id)
    try {
      await excluirHabito(id)
      setRecarregarEm((n) => n + 1)
      toast.success('Hábito excluído')
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : 'Não foi possível excluir o hábito.')
    } finally {
      setAcaoId(null)
    }
  }

  async function handleRestaurar(id: string) {
    setErro(null)
    setAcaoId(id)
    try {
      await restaurarHabito(id)
      setRecarregarEm((n) => n + 1)
      toast.success('Hábito restaurado')
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : 'Não foi possível restaurar o hábito.')
    } finally {
      setAcaoId(null)
    }
  }

  const listaVazia = !carregando && resultado != null && resultado.content.length === 0
  const emptyPrimeira = listaVazia && visao === 'ATIVO'
  const totalPages = resultado?.page.totalPages ?? 0
  const novoHabito = { pathname: '/habitos/nova', search: location.search }

  return (
    <main className="habitos-page">
      {confirmDialog}
      <PageHeader
        ajudaSecao="habitos"
        title="Hábitos"
        description="Recorrências do dia a dia que disputam capacidade com as tarefas."
        actions={
          <>
            <Link to="/habitos/historico" className="btn btn--secondary">
              Histórico
            </Link>
            <Link to={novoHabito} state={DRAWER_STATE} className="btn btn--primary">
              Novo hábito
            </Link>
          </>
        }
      />

      <div className="visao-chips" role="group" aria-label="Visão da lista">
        {VISOES.map((item) => (
          <button
            key={item.id}
            type="button"
            className={visao === item.id ? 'visao-chip visao-chip--ativo' : 'visao-chip'}
            aria-pressed={visao === item.id}
            onClick={() => aplicarVisao(item.id)}
          >
            {visao === item.id ? <CheckIcon aria-hidden /> : null}
            {item.label}
          </button>
        ))}
      </div>

      <div className="habitos-filtros">
        <TagFiltroPopover tagIds={tagIds} onAplicar={aplicarFiltroTags} />
      </div>

      {erro ? <InlineAlert>{erro}</InlineAlert> : null}

      {doDiaFalhou && !carregando ? (
        <div className="habitos-aviso-dia" ref={avisoDoDiaRef}>
          <InlineAlert>Não foi possível carregar o progresso de hoje dos hábitos.</InlineAlert>
          <button
            type="button"
            className="btn btn--secondary btn--sm"
            onClick={() => void tentarDoDiaDeNovo()}
            disabled={tentandoDoDia}
            aria-busy={tentandoDoDia ? true : undefined}
          >
            Tentar de novo
          </button>
        </div>
      ) : null}
      <p className="visually-hidden" aria-live="polite" tabIndex={-1} ref={recuperadoRef}>
        {anuncioDoDia}
      </p>

      {carregando ? <Skeleton variant="tarefas-lista" /> : null}

      {!carregando && resultado ? (
        <>
          <p className="habitos-meta">
            {resultado.page.totalElements} hábito{resultado.page.totalElements === 1 ? '' : 's'}
          </p>

          {listaVazia ? (
            <div className="habitos-empty" role="status">
              {emptyPrimeira ? (
                <>
                  <p>Nenhum hábito ainda.</p>
                  <Link to={novoHabito} state={DRAWER_STATE} className="btn btn--primary">
                    Criar primeiro hábito
                  </Link>
                </>
              ) : visao === 'PAUSADO' ? (
                <>
                  <p>Nenhum hábito pausado.</p>
                  <button
                    type="button"
                    className="btn btn--secondary"
                    onClick={() => aplicarVisao('ATIVO')}
                  >
                    Ver ativos
                  </button>
                </>
              ) : (
                <>
                  <p>Nenhum hábito excluído.</p>
                  <button
                    type="button"
                    className="btn btn--secondary"
                    onClick={() => aplicarVisao('ATIVO')}
                  >
                    Ver ativos
                  </button>
                </>
              )}
            </div>
          ) : (
            <HabitosLista
              habitos={resultado.content}
              tagIds={tagIds}
              visao={visao}
              acaoId={acaoId}
              feitosHoje={feitosHoje}
              doDiaPorId={doDiaPorId}
              doDiaFalhou={doDiaFalhou}
              dataDoDia={dataDoDia}
              onMetricaAtualizada={aoMetricaAtualizada}
              onConcluido={() => setRecarregarEm((n) => n + 1)}
              onPausar={(id) => void handlePausar(id)}
              onReativar={(id) => void handleReativar(id)}
              onExcluir={(id, titulo) => void handleExcluir(id, titulo)}
              onRestaurar={(id) => void handleRestaurar(id)}
              onReordenar={async (ids) => {
                try {
                  await reordenarHabitos(ids)
                } catch (error) {
                  setErro(
                    error instanceof ApiError
                      ? error.message
                      : 'Não foi possível reordenar os hábitos.',
                  )
                  setRecarregarEm((n) => n + 1)
                  throw error
                }
              }}
            />
          )}

          {totalPages > 1 ? (
            <div className="habitos-paginacao">
              <button
                type="button"
                className="btn btn--primary"
                disabled={page <= 0}
                onClick={() => irParaPagina(page - 1)}
              >
                Anterior
              </button>
              <span>
                Página {page + 1} de {totalPages}
              </span>
              <button
                type="button"
                className="btn btn--primary"
                disabled={page >= totalPages - 1}
                onClick={() => irParaPagina(page + 1)}
              >
                Próxima
              </button>
            </div>
          ) : null}
        </>
      ) : null}

      <Outlet context={outletContext} />
    </main>
  )
}
