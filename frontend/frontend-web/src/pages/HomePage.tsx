import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'

import { tituloDoItemExecucao } from '../execucao/api/execucaoApi'
import { useSessaoAtiva } from '../execucao/SessaoAtivaContext'
import { InlineAlert } from '../feedback/InlineAlert'
import { useToast } from '../feedback/ToastProvider'
import { Skeleton } from '../feedback/Skeleton'
import { HabitoDoDiaLista } from '../habito/HabitoDoDiaLista'
import {
  listarHabitosDoDia,
  type HabitoDoDia,
} from '../habito/api/habitoApi'
import { useMinutosHabito } from '../habito/useMinutosHabito'
import { AdicionarTarefaForm } from '../home/AdicionarTarefaForm'
import { AjustarCapacidadeHoje } from '../home/AjustarCapacidadeHoje'
import { AvisoJanelas } from '../home/AvisoJanelas'
import { AvisoOcupacao } from '../home/AvisoOcupacao'
import { BlocoCard } from '../home/BlocoCard'
import { BlocoExecucaoItem } from '../home/BlocoExecucaoItem'
import { CapacidadeInicialDialog } from '../home/CapacidadeInicialDialog'
import { CapacidadeBar } from '../home/CapacidadeBar'
import { ConflitoBanner } from '../home/ConflitoBanner'
import { DiaConcluido } from '../home/DiaConcluido'
import { EmptyStatePlano } from '../home/EmptyStatePlano'
import { formatarDataIsoPorExtenso, formatarDiaCurto } from '../home/formatacao'
import { labelStatusPlano } from '../home/labels'
import { OnboardingChecklist } from '../home/OnboardingChecklist'
import { ResumoPlano } from '../home/ResumoPlano'
import { usePlanoDoDia } from '../home/usePlanoDoDia'
import { PageHeader } from '../layout/PageHeader'
import {
  chaveOrigemBloco,
  ehBlocoHabito,
  origemDoBloco,
  tituloDoBloco,
} from '../planner/blocoOrigem'
import { formatarCapacidadeMinutos, minutosDisponiveis, minutosUsados } from '../planner/data'

type VisaoHome = 'plano' | 'habitos'

function resumoBarra(totalBlocos: number, usadosMinutos: number): string {
  const blocos = `${totalBlocos} bloco${totalBlocos === 1 ? '' : 's'}`
  return `${blocos} · ${formatarCapacidadeMinutos(usadosMinutos)}`
}

function descricaoCabecalho(visao: VisaoHome, dataSelecionada: string, dataHoje: string): string {
  if (visao === 'habitos') {
    return dataSelecionada === dataHoje ? 'Hábitos de hoje' : 'Hábitos do dia'
  }
  return dataSelecionada === dataHoje ? 'Sugestão para hoje' : 'Dia da proposta'
}

export function HomePage() {
  const { pedirMinutos, dialog: minutosDialog } = useMinutosHabito()
  const { refrescarDoDia, registrarInicio } = useSessaoAtiva()
  const home = usePlanoDoDia()
  const adicionarRef = useRef<HTMLDivElement>(null)
  const [conflitoAberto, setConflitoAberto] = useState(false)
  const [removidosDispensados, setRemovidosDispensados] = useState<string[]>([])
  const {
    plano,
    capacidade,
    itensExecucao,
    carregando,
    erro,
    ehRascunho,
    propostaPendente,
    podeGerar,
    dataHoje,
    dataSelecionada,
    datasProposta,
    pendentes,
  } = home

  useEffect(() => {
    function onSessaoAtualizada(event: Event) {
      const detail = (event as CustomEvent<{ xp?: { ganhoNesteRequest?: number } | null }>).detail
      const ganho = detail?.xp?.ganhoNesteRequest ?? 0
      if (ganho > 0) {
        home.somarXpGanhoSessao(ganho)
      }
      void home.recarregarExecucoes()
      void refrescarDoDia()
    }
    window.addEventListener('sessao-ativa:atualizada', onSessaoAtualizada)
    return () => window.removeEventListener('sessao-ativa:atualizada', onSessaoAtualizada)
  }, [home.recarregarExecucoes, home.somarXpGanhoSessao, refrescarDoDia])

  useEffect(() => {
    const ativo = itensExecucao.find((item) => item.execucao.status === 'EM_ANDAMENTO')
    if (!ativo) {
      return
    }
    registrarInicio(tituloDoItemExecucao(ativo), ativo.bloco.duracaoMinutos, {
      ...ativo.execucao,
      blocoPlanoId: ativo.bloco.id,
    })
  }, [itensExecucao, registrarInicio])

  const [visao, setVisao] = useState<VisaoHome>('plano')
  const toast = useToast()
  const location = useLocation()
  const navigate = useNavigate()
  const geracaoTratada = useRef<string | null>(null)
  const pedirGeracao = (location.state as { gerar?: boolean } | null)?.gerar === true

  // "Gerar plano de hoje" da paleta: mesma geração do botão, uma vez por pedido.
  useEffect(() => {
    if (!pedirGeracao || carregando || geracaoTratada.current === location.key) {
      return
    }
    geracaoTratada.current = location.key
    navigate(location, { replace: true, state: null })
    setVisao('plano')
    if (erro) {
      return
    }
    if (podeGerar) {
      void home.handleGerar()
    } else {
      toast.info(
        propostaPendente
          ? 'Há uma proposta pendente: aceite ou descarte antes de gerar outra.'
          : 'Já existe um plano aprovado para hoje.',
      )
    }
  }, [pedirGeracao, carregando, location.key])

  const [habitosDoDia, setHabitosDoDia] = useState<HabitoDoDia[]>([])
  const [erroHabitos, setErroHabitos] = useState<string | null>(null)
  const [carregandoHabitos, setCarregandoHabitos] = useState(true)

  useEffect(() => {
    let ativo = true
    setErroHabitos(null)
    setCarregandoHabitos(true)
    listarHabitosDoDia(dataSelecionada)
      .then((lista) => {
        if (ativo) {
          setHabitosDoDia(lista)
        }
      })
      .catch((error) => {
        if (!ativo) {
          return
        }
        setHabitosDoDia([])
        setErroHabitos(
          error instanceof Error ? error.message : 'Não foi possível carregar os hábitos do dia.',
        )
      })
      .finally(() => {
        if (ativo) {
          setCarregandoHabitos(false)
        }
      })
    return () => {
      ativo = false
    }
  }, [dataSelecionada])

  // Sessão iniciada ou encerrada fora da lista (paleta, barra do bloco ativo): atualiza os hábitos.
  const dataDosHabitos = useRef(dataSelecionada)
  dataDosHabitos.current = dataSelecionada
  useEffect(() => {
    function onSessaoAtualizada() {
      const dia = dataDosHabitos.current
      listarHabitosDoDia(dia).then(
        (lista) => {
          if (dataDosHabitos.current === dia) {
            setHabitosDoDia(lista)
          }
        },
        () => {},
      )
    }
    window.addEventListener('sessao-ativa:atualizada', onSessaoAtualizada)
    return () => window.removeEventListener('sessao-ativa:atualizada', onSessaoAtualizada)
  }, [])

  const ehAprovado = plano?.status === 'APROVADO'
  const usados = plano ? minutosUsados(plano.blocos) : 0
  const declarados = minutosDisponiveis(capacidade?.horas, capacidade?.origem)
  const ocupados = declarados > 0 ? (capacidade?.minutosOcupados ?? 0) : 0
  const foraDasJanelas = declarados > 0 ? (capacidade?.minutosForaDasJanelas ?? 0) : 0
  const disponiveis = Math.max(0, declarados - ocupados - foraDasJanelas)
  const concluidos = itensExecucao.filter((item) => item.execucao.status === 'CONCLUIDO').length
  const diaCompleto = ehAprovado && itensExecucao.length > 0 && concluidos === itensExecucao.length
  const mostrarBannerConflito =
    Boolean(plano?.mensagem) && !(plano?.temConflito && home.conflitoDismissed)
  const conteudoOcupado = home.gerando || home.trocandoDia
  const carregandoDatas = datasProposta === null && Boolean(plano?.propostaId)
  const removidosVisiveis = home.titulosRemovidosDiff.filter((t) => !removidosDispensados.includes(t))

  function irParaAdicionarTarefa() {
    const bloco = adicionarRef.current
    bloco?.scrollIntoView?.({ block: 'center' })
    bloco?.querySelector<HTMLElement>('input, select, button')?.focus()
  }

  const ajustarCapacidade = (
    <AjustarCapacidadeHoje
      aberto={home.ajustarCapacidadeAberto}
      horasIniciais={capacidade?.horas ?? 0}
      salvando={home.salvandoCapacidadeHoje}
      mostrarCtaGerar={home.ctaGerarAposCapacidade && podeGerar}
      gerando={home.gerando}
      mostrarGatilho={plano != null}
      onAbrir={() => home.setAjustarCapacidadeAberto(true)}
      onFechar={() => home.setAjustarCapacidadeAberto(false)}
      onSalvar={(horas) => void home.handleSalvarCapacidadeHoje(horas)}
      onGerarVersao={() => void home.handleGerar()}
    />
  )

  return (
    <main className="home-page">
      {home.confirmDialog}
      {minutosDialog}
      <CapacidadeInicialDialog
        aberto={home.capacidadeInicialAberta}
        salvando={home.salvandoCapacidadeInicial}
        erro={home.erroCapacidadeInicial}
        onUsarDiasUteis={() => void home.handleUsarDiasUteis()}
        onSoHoje={(horas) => void home.handleCapacidadeSoHoje(horas)}
        onFechar={home.fecharCapacidadeInicial}
      />
      <PageHeader
        ajudaSecao="plano"
        title={formatarDataIsoPorExtenso(dataSelecionada)}
        description={descricaoCabecalho(visao, dataSelecionada, dataHoje)}
        actions={
          <>
            {plano && visao === 'plano' ? (
              <span className={`badge status-plano-${plano.status.toLowerCase()}`}>
                {labelStatusPlano(plano.status)}
              </span>
            ) : null}
            <Link to="/revisao" className="btn btn--ghost">
              Revisão da semana
            </Link>
          </>
        }
      />
      <OnboardingChecklist
        temPlano={plano != null}
        onGerarPlano={podeGerar ? () => void home.handleGerar() : undefined}
      />

      <div className="home-visao plano-abas" role="group" aria-label="Visão do dia">
        <button
          type="button"
          className={visao === 'plano' ? 'plano-abas__aba plano-abas__aba--ativa' : 'plano-abas__aba'}
          aria-pressed={visao === 'plano'}
          onClick={() => setVisao('plano')}
        >
          Plano
        </button>
        <button
          type="button"
          className={
            visao === 'habitos'
              ? 'plano-abas__aba plano-abas__aba--habitos plano-abas__aba--ativa'
              : 'plano-abas__aba plano-abas__aba--habitos'
          }
          aria-pressed={visao === 'habitos'}
          onClick={() => setVisao('habitos')}
        >
          {habitosDoDia.length > 0 ? `Hábitos (${habitosDoDia.length})` : 'Hábitos'}
        </button>
      </div>

      {visao === 'habitos' ? (
        <section className="plano-dia card home-habitos" aria-label="Hábitos do dia">
          {carregandoHabitos ? <Skeleton variant="plano-blocos" /> : null}
          {!carregandoHabitos && erroHabitos ? <InlineAlert>{erroHabitos}</InlineAlert> : null}
          {!carregandoHabitos ? (
            <HabitoDoDiaLista
              habitos={habitosDoDia}
              data={dataSelecionada}
              onAtualizado={setHabitosDoDia}
              tituloSecao="Para executar hoje"
            />
          ) : null}
        </section>
      ) : (
        <section className="plano-dia card" aria-label="Plano do dia">
          {carregandoDatas ? (
            <div className="proposta-dias proposta-dias--carregando" aria-hidden="true" />
          ) : datasProposta && datasProposta.length > 1 ? (
            <nav className="proposta-dias" aria-label="Dias da proposta">
              <p className="proposta-dias__hint">Proposta multi-dia — escolha o dia para revisar</p>
              <div className="dia-chips" role="group" aria-label="Dia da proposta">
                {datasProposta.map((data) => (
                  <button
                    key={data}
                    type="button"
                    className={data === dataSelecionada ? 'dia-chip dia-chip--ativo' : 'dia-chip'}
                    aria-current={data === dataSelecionada ? 'date' : undefined}
                    onClick={() => void home.handleSelecionarDiaProposta(data)}
                  >
                    {data === dataHoje ? 'Hoje' : formatarDiaCurto(data)}
                  </button>
                ))}
              </div>
            </nav>
          ) : null}

          {carregando ? <Skeleton variant="plano-blocos" /> : null}

          {erro ? <InlineAlert>{erro}</InlineAlert> : null}

          {!carregando && !erro && ocupados > 0 ? <AvisoOcupacao minutos={ocupados} /> : null}
          {!carregando && !erro && foraDasJanelas > 0 ? (
            <AvisoJanelas minutos={foraDasJanelas} />
          ) : null}

          {!carregando && !erro && !plano ? (
            <>
              {ajustarCapacidade}
              <EmptyStatePlano
                gerando={home.gerando}
                onGerar={() => void home.handleGerar()}
                onAjustarCapacidade={() => home.setAjustarCapacidadeAberto(true)}
              />
            </>
          ) : null}

          {!carregando && !erro && plano ? (
            <div
              className={
                conteudoOcupado
                  ? 'plano-dia-conteudo plano-dia-conteudo--ocupado'
                  : 'plano-dia-conteudo'
              }
              aria-busy={conteudoOcupado}
            >
              {diaCompleto ? <DiaConcluido xpGanho={home.xpGanhoSessao} /> : null}

              <ResumoPlano
                barra={
                  <CapacidadeBar
                    usadosMinutos={usados}
                    disponiveisMinutos={disponiveis}
                    sobrecarga={plano.temConflito}
                    versao={plano.versao}
                    blocos={
                      ehAprovado
                        ? { total: itensExecucao.length, concluidos }
                        : { total: plano.blocos.length }
                    }
                  />
                }
                reservas={home.explicacaoReservas}
                naoCouberam={plano.itensNaoAlocados?.length ?? 0}
                conflito={
                  mostrarBannerConflito && plano.temConflito
                    ? { aberto: conflitoAberto, onAlternar: () => setConflitoAberto((v) => !v) }
                    : null
                }
                removidos={removidosVisiveis}
                onDispensarRemovido={(titulo) => setRemovidosDispensados((atual) => [...atual, titulo])}
              />

              {ajustarCapacidade}

              {mostrarBannerConflito && plano.mensagem && (!plano.temConflito || conflitoAberto) ? (
                <ConflitoBanner
                  mensagem={plano.mensagem}
                  temConflito={plano.temConflito}
                  itensNaoAlocados={plano.itensNaoAlocados}
                  onRemoverMenorPrioridade={
                    plano.temConflito && ehRascunho
                      ? () => void home.handleRemoverMenorPrioridade()
                      : undefined
                  }
                  onAumentarCapacidade={
                    plano.temConflito ? () => home.setAjustarCapacidadeAberto(true) : undefined
                  }
                  onManterAssim={
                    plano.temConflito
                      ? () => {
                          setConflitoAberto(false)
                          home.dispensarConflito()
                        }
                      : undefined
                  }
                  onAdicionarOmitido={
                    plano.temConflito && ehRascunho
                      ? (item) => void home.handleAdicionarOmitido(item)
                      : undefined
                  }
                  adicionandoId={home.tarefaEmAdicao?.id ?? null}
                  removendo={pendentes.size > 0}
                />
              ) : null}

              {home.erroAprovar ? <InlineAlert>{home.erroAprovar}</InlineAlert> : null}

              {ehAprovado ? (
                itensExecucao.length === 0 ? (
                  <p className="plano-dia-vazio" role="status">
                    Nenhum bloco neste plano.
                  </p>
                ) : (
                  <ol className="plano-blocos">
                    {itensExecucao.map((item) => (
                      <BlocoExecucaoItem
                        key={item.bloco.id}
                        item={item}
                        pendente={pendentes.has(item.bloco.id)}
                        home={home}
                        dataSelecionada={dataSelecionada}
                        pedirMinutos={pedirMinutos}
                        registrarInicio={registrarInicio}
                        refrescarDoDia={refrescarDoDia}
                        onHabitosDoDia={setHabitosDoDia}
                      />
                    ))}
                  </ol>
                )
              ) : plano.blocos.length === 0 && !home.tarefaEmAdicao ? (
                propostaPendente ? (
                  <p className="plano-dia-vazio" role="status">
                    Nenhum bloco neste plano.
                  </p>
                ) : (
                  <div className="plano-dia-vazio-bloco" role="status">
                    <p className="plano-dia-vazio">
                      Nenhum bloco coube. Ajuste a capacidade ou adicione tarefas.
                    </p>
                    <div className="plano-dia-acoes">
                      <button
                        type="button"
                        className="btn btn--primary"
                        onClick={() => home.setAjustarCapacidadeAberto(true)}
                      >
                        Ajustar capacidade
                      </button>
                      <button type="button" className="btn btn--secondary" onClick={irParaAdicionarTarefa}>
                        Adicionar tarefa
                      </button>
                    </div>
                  </div>
                )
              ) : (
                <ol className="plano-blocos">
                  {plano.blocos.map((bloco) => {
                    const origem = origemDoBloco(bloco)
                    const ehNovo =
                      home.snapshotAnterior != null &&
                      !home.snapshotAnterior.origemIds.has(chaveOrigemBloco(bloco))
                    return (
                      <BlocoCard
                        key={bloco.id}
                        ordem={bloco.ordem}
                        titulo={tituloDoBloco(bloco)}
                        origem={origem}
                        tarefaId={bloco.tarefaId ?? bloco.tarefa?.id}
                        habitoId={bloco.habitoId ?? bloco.habito?.id}
                        duracaoMinutos={bloco.duracaoMinutos}
                        prioridade={bloco.tarefa?.prioridade}
                        prazo={bloco.tarefa?.prazo}
                        projetoNome={bloco.tarefa?.projetoNome}
                        horarioPreferencial={bloco.habito?.horarioPreferencial}
                        horaInicio={bloco.horaInicio}
                        foraDaJanela={bloco.foraDaJanela}
                        pendente={pendentes.has(bloco.id)}
                        onDividir={
                          ehRascunho && bloco.podeDividir
                            ? () => void home.handleDividir(bloco.id)
                            : undefined
                        }
                        motivoRecorrencia={
                          ehBlocoHabito(bloco) ? 'Recorrente · dias do hábito' : null
                        }
                        mostrarJustificativa={ehRascunho}
                        diff={ehNovo ? 'novo' : null}
                        onRemover={ehRascunho ? () => void home.handleRemover(bloco.id) : undefined}
                      />
                    )
                  })}
                  {home.tarefaEmAdicao ? (
                    <li className="plano-bloco plano-bloco--pendente" aria-busy="true">
                      <span className="plano-bloco-ordem">+</span>
                      <div className="plano-bloco-corpo">
                        <p className="plano-bloco-titulo">{home.tarefaEmAdicao.titulo}</p>
                        <p className="plano-bloco-meta">Adicionando…</p>
                      </div>
                    </li>
                  ) : null}
                </ol>
              )}

              {ehRascunho ? (
                <div ref={adicionarRef}>
                <AdicionarTarefaForm
                  elegiveis={home.elegiveis}
                  tarefaSelecionadaId={home.tarefaSelecionadaId}
                  carregandoElegiveis={home.carregandoElegiveis}
                  adicionando={home.tarefaEmAdicao != null}
                  onSelecionar={home.setTarefaSelecionadaId}
                  onSubmit={(event) => void home.handleAdicionar(event)}
                />
                </div>
              ) : null}

              {ehRascunho ? (
                <div className="plano-barra-fixa" role="region" aria-label="Ações do plano">
                  <p className="plano-barra-fixa__resumo">{resumoBarra(plano.blocos.length, usados)}</p>
                  <div className="plano-barra-fixa__acoes">
                    {podeGerar ? (
                      <button
                        type="button"
                        className="btn btn--secondary"
                        onClick={() => void home.handleGerar()}
                        disabled={home.gerando || home.aprovando || home.resolvendoProposta}
                        aria-busy={home.gerando}
                      >
                        {home.gerando ? 'Gerando…' : 'Gerar nova versão'}
                      </button>
                    ) : null}
                    {propostaPendente ? (
                      <>
                        <button
                          type="button"
                          className="btn btn--secondary"
                          onClick={() => void home.handleDescartarProposta()}
                          disabled={home.resolvendoProposta || home.gerando}
                        >
                          Descartar
                        </button>
                        <button
                          type="button"
                          className="btn btn--primary"
                          onClick={() => void home.handleAceitarProposta()}
                          disabled={home.resolvendoProposta || home.gerando}
                          aria-busy={home.resolvendoProposta}
                        >
                          {home.resolvendoProposta ? 'Aceitando…' : 'Aceitar proposta'}
                        </button>
                      </>
                    ) : plano.blocos.length > 0 ? (
                      <button
                        type="button"
                        className="btn btn--primary"
                        onClick={() => void home.handleAprovar()}
                        disabled={home.aprovando || home.gerando}
                        aria-busy={home.aprovando}
                      >
                        {home.aprovando ? 'Aprovando…' : 'Aprovar plano'}
                      </button>
                    ) : null}
                  </div>
                </div>
              ) : null}
            </div>
          ) : null}
        </section>
      )}
    </main>
  )
}
