import { useEffect, useRef, useState } from 'react'

import { ApiError } from '../auth/api/authApi'
import {
  consultarCapacidadeResolvida,
  type CapacidadeResolvidaResponse,
} from '../capacidade/api/capacidadeResolvidaApi'
import type { DiaSemana } from '../capacidade/api/capacidadeSemanalApi'
import { listarExecucoes, type ItemExecucaoResponse } from '../execucao/api/execucaoApi'
import { useToast } from '../feedback/ToastProvider'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import { useQuickAdd } from '../layout/QuickAddContext'
import {
  aceitarProposta,
  aprovarPlano,
  buscarPlano,
  descartarProposta,
  gerarPlano,
  listarDatasDaProposta,
  type BlocoPlanoResponse,
  type PlanoResponse,
} from '../planner/api/planoApi'
import { chaveOrigemBloco, tituloDoBloco } from '../planner/blocoOrigem'
import { dataHojeIso } from '../planner/data'
import { listarProjetos } from '../projeto/api/projetoApi'
import { listarReservas, type ReservaProjetoResponse } from '../projeto/api/reservaProjetoApi'
import { diaSemanaDeDataIso, formatarExplicacaoReservas } from './explicacaoReservas'
import { capacidadeDoDia, mensagemErro } from './planoComum'
import { useBlocosDoPlano } from './useBlocosDoPlano'
import { useCapacidadeDoDia } from './useCapacidadeDoDia'
import { useExecucoesDoDia } from './useExecucoesDoDia'

export type { TarefaEmAdicao } from './useBlocosDoPlano'

type SnapshotBlocos = {
  /** Chaves de origem (`T:` / `H:`) — bloco.id muda a cada versão. */
  origemIds: Set<string>
  titulosPorOrigem: Map<string, string>
}

const TITULO_PLANO_VAZIO = 'Plano vazio'

function ehErroPlanoVazio(error: unknown): error is ApiError {
  return error instanceof ApiError && error.status === 409 && error.title === TITULO_PLANO_VAZIO
}

function snapshotDeBlocos(blocos: BlocoPlanoResponse[]): SnapshotBlocos {
  return {
    origemIds: new Set(blocos.map((bloco) => chaveOrigemBloco(bloco))),
    titulosPorOrigem: new Map(blocos.map((bloco) => [chaveOrigemBloco(bloco), tituloDoBloco(bloco)])),
  }
}

function titulosRemovidos(anterior: SnapshotBlocos, novo: PlanoResponse): string[] {
  const origemIdsNovos = new Set(novo.blocos.map((bloco) => chaveOrigemBloco(bloco)))
  const removidos: string[] = []
  for (const origemId of anterior.origemIds) {
    if (!origemIdsNovos.has(origemId)) {
      removidos.push(anterior.titulosPorOrigem.get(origemId) ?? 'Item removido')
    }
  }
  return removidos
}

/** Estado e ações da Home (plano do dia). Sem cache: tudo vive enquanto a tela está montada. */
export function usePlanoDoDia() {
  const { confirm, dialog: confirmDialog } = useConfirmDialog()
  const toast = useToast()
  const { abrir: abrirQuickAdd, assinarCriada } = useQuickAdd()
  const dataHoje = dataHojeIso()

  const [plano, setPlano] = useState<PlanoResponse | null>(null)
  const [capacidade, setCapacidade] = useState<CapacidadeResolvidaResponse | undefined>()
  const [itensExecucao, setItensExecucao] = useState<ItemExecucaoResponse[]>([])
  const [carregando, setCarregando] = useState(true)
  const [trocandoDia, setTrocandoDia] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [aprovando, setAprovando] = useState(false)
  const [resolvendoProposta, setResolvendoProposta] = useState(false)
  const [gerando, setGerando] = useState(false)
  const [pendentes, setPendentes] = useState<ReadonlySet<string>>(() => new Set())
  const [elegiveisTick, setElegiveisTick] = useState(0)
  const [conflitoDismissed, setConflitoDismissed] = useState(false)
  const [snapshotAnterior, setSnapshotAnterior] = useState<SnapshotBlocos | null>(null)
  const [titulosRemovidosDiff, setTitulosRemovidosDiff] = useState<string[]>([])
  const [ctaGerarAposCapacidade, setCtaGerarAposCapacidade] = useState(false)
  const [dataSelecionada, setDataSelecionada] = useState(dataHoje)
  /** `null` enquanto as datas da proposta carregam. */
  const [datasProposta, setDatasProposta] = useState<string[] | null>([])
  /** `undefined` enquanto a explicação de reservas não chegou. */
  const [explicacaoReservas, setExplicacaoReservas] = useState<string | null | undefined>()
  /** Erro de aprovação exibido inline no plano (ex.: `409 Plano vazio`). */
  const [erroAprovar, setErroAprovar] = useState<string | null>(null)

  /** Id da última leitura/mutação do plano; respostas de ids antigos são descartadas. */
  const requisicaoPlano = useRef(0)
  const datasCarregadasDe = useRef<string | null>(null)
  const ehRascunho = plano?.status === 'RASCUNHO'
  const propostaPendente = Boolean(plano?.propostaPendente && plano.propostaId)
  const podeGerar = !plano || (ehRascunho && !propostaPendente)

  function novaRequisicao(): () => boolean {
    requisicaoPlano.current += 1
    const id = requisicaoPlano.current
    return () => id === requisicaoPlano.current
  }

  function marcarPendente(id: string, pendente: boolean) {
    setPendentes((atual) => {
      const proximo = new Set(atual)
      if (pendente) {
        proximo.add(id)
      } else {
        proximo.delete(id)
      }
      return proximo
    })
  }

  function erroComRetry(mensagem: string, tentarDeNovo: () => void) {
    toast.error(mensagem, { action: { label: 'Tentar de novo', onClick: tentarDeNovo } })
  }

  async function carregarExplicacaoReservas(data: string, atual: () => boolean) {
    try {
      const dia: DiaSemana = diaSemanaDeDataIso(data)
      const [reservas, projetosPage] = await Promise.all([
        listarReservas({ diaSemana: dia }),
        listarProjetos({ status: 'ATIVO', page: 0, size: 100 }),
      ])
      if (!atual()) {
        return
      }
      const nomes: Record<string, string> = {}
      for (const projeto of projetosPage.content) {
        nomes[projeto.id] = projeto.nome
      }
      const doDia: ReservaProjetoResponse[] = reservas.filter((r) => r.diaSemana === dia)
      setExplicacaoReservas(formatarExplicacaoReservas(doDia, nomes))
    } catch {
      if (atual()) {
        setExplicacaoReservas(null)
      }
    }
  }

  /** Datas da proposta não bloqueiam a renderização; só recarrega quando a proposta muda. */
  async function carregarDatasProposta(planoDia: PlanoResponse | null) {
    const propostaId = planoDia?.propostaId ?? null
    if (propostaId === datasCarregadasDe.current) {
      return
    }
    datasCarregadasDe.current = propostaId
    if (!propostaId) {
      setDatasProposta([])
      return
    }
    setDatasProposta(null)
    try {
      const datas = await listarDatasDaProposta(dataHoje, propostaId)
      if (datasCarregadasDe.current === propostaId) {
        setDatasProposta(datas)
      }
    } catch {
      if (datasCarregadasDe.current === propostaId) {
        datasCarregadasDe.current = null
        setDatasProposta([])
      }
    }
  }

  /**
   * Rodada 1 (paralela): plano + capacidade; reservas em segundo plano.
   * Rodada 2: execuções (se aprovado); datas da proposta sem bloquear.
   * Retorna `false` quando a resposta foi descartada por uma requisição mais nova.
   */
  async function carregarDia(data: string): Promise<boolean> {
    const atual = novaRequisicao()
    void carregarExplicacaoReservas(data, atual)
    try {
      const [planoDia, resolvidas] = await Promise.all([
        buscarPlano({ data }),
        consultarCapacidadeResolvida({ dataDe: data, dataAte: data }),
      ])
      if (!atual()) {
        return false
      }
      void carregarDatasProposta(planoDia)
      const execucoes =
        planoDia?.status === 'APROVADO' ? (await listarExecucoes(data)).itens : []
      if (!atual()) {
        return false
      }
      setPlano(planoDia)
      setCapacidade(capacidadeDoDia(resolvidas, data))
      setItensExecucao(execucoes)
      setDataSelecionada(data)
      return true
    } catch (error) {
      if (!atual()) {
        return false
      }
      throw error
    }
  }

  function encerrarCargas() {
    setCarregando(false)
    setTrocandoDia(false)
    setErro(null)
  }

  const execucoesDoDia = useExecucoesDoDia({
    plano,
    itensExecucao,
    setItensExecucao,
    dataSelecionada,
    confirm,
    marcarPendente,
    erroComRetry,
  })
  const { faltaCapacidade, abrirCapacidadeInicial, ...capacidadeHoje } = useCapacidadeDoDia({
    capacidade,
    setCapacidade,
    setPlano,
    dataSelecionada,
    setCtaGerarAposCapacidade,
    novaRequisicao,
    carregarDatasProposta,
    erroComRetry,
    gerarAgora,
  })

  useEffect(() => assinarCriada(() => setElegiveisTick((n) => n + 1)), [assinarCriada])

  useEffect(() => {
    async function carregarInicial() {
      try {
        if (await carregarDia(dataHojeIso())) {
          setCarregando(false)
        }
      } catch (error) {
        setErro(mensagemErro(error, 'Não foi possível carregar o plano.'))
        setPlano(null)
        setItensExecucao([])
        setCarregando(false)
      }
    }

    void carregarInicial()
    return () => {
      requisicaoPlano.current += 1
    }
  }, [])

  const blocosDoPlano = useBlocosDoPlano({
    plano,
    setPlano,
    ehRascunho,
    elegiveisTick,
    novaRequisicao,
    marcarPendente,
    erroComRetry,
  })

  useEffect(() => {
    setConflitoDismissed(false)
  }, [plano?.id, plano?.versao, plano?.mensagem, plano?.temConflito])

  useEffect(() => {
    setErroAprovar(null)
  }, [plano?.id, plano?.versao, plano?.status])

  async function handleGerar() {
    if (!podeGerar || gerando) {
      return
    }
    if (await faltaCapacidade()) {
      abrirCapacidadeInicial()
      return
    }
    await gerarAgora()
  }

  async function gerarAgora() {
    const anterior = plano ? snapshotDeBlocos(plano.blocos) : null
    const atual = novaRequisicao()
    setGerando(true)
    try {
      const gerado = await gerarPlano(dataHoje)
      const resolvidas = gerado.propostaId
        ? await consultarCapacidadeResolvida({ dataDe: gerado.data, dataAte: gerado.data })
        : null
      if (!atual()) {
        return
      }
      setSnapshotAnterior(anterior)
      setTitulosRemovidosDiff(anterior ? titulosRemovidos(anterior, gerado) : [])
      setPlano(gerado)
      setDataSelecionada(gerado.data)
      setItensExecucao([])
      setCtaGerarAposCapacidade(false)
      if (resolvidas) {
        setCapacidade(capacidadeDoDia(resolvidas, gerado.data))
      }
      encerrarCargas()
      datasCarregadasDe.current = null
      void carregarDatasProposta(gerado)
    } catch (error) {
      erroComRetry(mensagemErro(error, 'Não foi possível gerar o plano.'), () => void gerarAgora())
    } finally {
      setGerando(false)
    }
  }

  async function handleSelecionarDiaProposta(data: string) {
    if (data === dataSelecionada) {
      return
    }
    setTrocandoDia(true)
    try {
      if (await carregarDia(data)) {
        setTrocandoDia(false)
      }
    } catch (error) {
      setTrocandoDia(false)
      erroComRetry(
        mensagemErro(error, 'Não foi possível carregar o dia da proposta.'),
        () => void handleSelecionarDiaProposta(data),
      )
    }
  }

  /** Aplica um plano aprovado junto com suas execuções (evita piscar a lista vazia). */
  async function aplicarPlanoAprovado(aprovado: PlanoResponse, atual: () => boolean) {
    const execucoes = await listarExecucoes(aprovado.data).catch(() => null)
    if (!atual()) {
      return
    }
    setPlano(aprovado)
    setItensExecucao(execucoes?.itens ?? [])
    setSnapshotAnterior(null)
    setTitulosRemovidosDiff([])
    void carregarDatasProposta(aprovado)
    if (!execucoes) {
      erroComRetry(
        'Não foi possível carregar os blocos do plano aprovado.',
        () => void carregarDia(aprovado.data),
      )
    }
  }

  async function handleAceitarProposta() {
    if (!plano?.propostaId || !propostaPendente) {
      return
    }
    const confirmado = await confirm({
      title: 'Aceitar proposta?',
      message:
        'O plano aprovado vigente será substituído pela proposta. Blocos já concluídos permanecem.',
      confirmLabel: 'Aceitar',
    })
    if (!confirmado) {
      return
    }
    const atual = novaRequisicao()
    setResolvendoProposta(true)
    try {
      await aplicarPlanoAprovado(await aceitarProposta(plano.propostaId), atual)
    } catch (error) {
      erroComRetry(
        mensagemErro(error, 'Não foi possível aceitar a proposta.'),
        () => void handleAceitarProposta(),
      )
    } finally {
      setResolvendoProposta(false)
    }
  }

  async function handleDescartarProposta() {
    if (!plano?.propostaId || !propostaPendente) {
      return
    }
    const confirmado = await confirm({
      title: 'Descartar proposta?',
      message: 'O plano aprovado vigente permanece como está. A proposta será descartada.',
      confirmLabel: 'Descartar',
    })
    if (!confirmado) {
      return
    }
    setResolvendoProposta(true)
    try {
      await descartarProposta(plano.propostaId)
      await carregarDia(plano.data)
      setSnapshotAnterior(null)
      setTitulosRemovidosDiff([])
    } catch (error) {
      erroComRetry(
        mensagemErro(error, 'Não foi possível descartar a proposta.'),
        () => void handleDescartarProposta(),
      )
    } finally {
      setResolvendoProposta(false)
    }
  }

  async function handleAprovar() {
    if (!plano || !ehRascunho || propostaPendente || plano.blocos.length === 0) {
      return
    }
    const atual = novaRequisicao()
    setAprovando(true)
    setErroAprovar(null)
    try {
      await aplicarPlanoAprovado(await aprovarPlano(plano.id), atual)
    } catch (error) {
      if (ehErroPlanoVazio(error)) {
        setErroAprovar(error.message || 'Não há blocos para aprovar.')
        return
      }
      erroComRetry(mensagemErro(error, 'Não foi possível aprovar o plano.'), () => void handleAprovar())
    } finally {
      setAprovando(false)
    }
  }

  return {
    confirmDialog,
    abrirQuickAdd,
    dataHoje,
    plano,
    capacidade,
    carregando,
    trocandoDia,
    erro,
    aprovando,
    resolvendoProposta,
    gerando,
    pendentes,
    conflitoDismissed,
    dispensarConflito: () => setConflitoDismissed(true),
    snapshotAnterior,
    titulosRemovidosDiff,
    ctaGerarAposCapacidade,
    dataSelecionada,
    datasProposta,
    explicacaoReservas,
    erroAprovar,
    ehRascunho,
    propostaPendente,
    podeGerar,
    handleGerar,
    handleSelecionarDiaProposta,
    handleAceitarProposta,
    handleDescartarProposta,
    handleAprovar,
    ...blocosDoPlano,
    ...capacidadeHoje,
    itensExecucao: execucoesDoDia.itensExecucao,
    xpGanhoSessao: execucoesDoDia.xpGanhoSessao,
    somarXpGanhoSessao: execucoesDoDia.somarXpGanhoSessao,
    handleIniciar: execucoesDoDia.handleIniciar,
    handleConcluir: execucoesDoDia.handleConcluir,
    handleAbortar: execucoesDoDia.handleAbortar,
    recarregarExecucoes: execucoesDoDia.recarregarExecucoes,
  }
}
