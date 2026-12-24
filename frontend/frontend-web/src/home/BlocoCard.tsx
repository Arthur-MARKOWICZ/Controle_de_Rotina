import { CheckIcon, PlayIcon, XIcon } from '@phosphor-icons/react'
import type { CSSProperties, ReactNode } from 'react'
import { Link } from 'react-router-dom'

import type { StatusExecucao } from '../execucao/api/execucaoApi'
import { formatarCapacidadeMinutos } from '../planner/data'
import { corDaLinha } from '../planner/linhaCor'
import type { Prioridade } from '../tarefa/validation/tarefaForm'
import { PrioridadeIcone } from '../tarefa/PrioridadeIcone'
import { formatarJustificativaBloco } from './justificativa'
import { labelPrioridade, labelStatusExecucao } from './labels'

export type BlocoDiffMarker = 'novo' | 'removido'

type BlocoCardProps = {
  ordem: number
  titulo: string
  origem?: 'TAREFA' | 'HABITO'
  tarefaId?: string | null
  habitoId?: string | null
  duracaoMinutos: number
  prioridade?: Prioridade | null
  /** API: `string | null`. Não use só `string | undefined` — ver README (null vs undefined). */
  prazo?: string | null
  projetoNome?: string | null
  horarioPreferencial?: string | null
  horaInicio?: string | null
  foraDaJanela?: boolean
  /** Só no rascunho, em bloco que não coube e pode ser repartido. */
  onDividir?: () => void
  motivoRecorrencia?: string | null
  mostrarJustificativa?: boolean
  diff?: BlocoDiffMarker | null
  statusExecucao?: StatusExecucao
  tempoRestanteLabel?: string | null
  onRemover?: () => void
  removendo?: boolean
  /** Mutação otimista ainda aguardando a API. */
  pendente?: boolean
  /** Rótulo da espera que bloqueia a tarefa deste bloco. */
  espera?: string | null
  acoes?: ReactNode
  /** Classes da animação de conclusão (`classesConclusao`). */
  classeConclusao?: string
  /** Camadas visuais da conclusão (`ConclusaoEfeitos`). */
  efeitosConclusao?: ReactNode
}

function Marcador({ ordem, status }: { ordem: number; status?: StatusExecucao }) {
  if (status === 'CONCLUIDO') {
    return (
      <span className="plano-bloco-ordem plano-bloco-ordem--concluido">
        <CheckIcon aria-hidden weight="bold" />
      </span>
    )
  }
  if (status === 'EM_ANDAMENTO') {
    return (
      <span className="plano-bloco-ordem plano-bloco-ordem--andamento">
        <PlayIcon aria-hidden weight="fill" />
      </span>
    )
  }
  return <span className="plano-bloco-ordem">{ordem}</span>
}

function linkDoTitulo(
  origem: 'TAREFA' | 'HABITO',
  tarefaId: string | null | undefined,
  habitoId: string | null | undefined,
  titulo: string,
) {
  if (origem === 'HABITO' && habitoId) {
    return <Link to={`/habitos/${habitoId}`}>{titulo}</Link>
  }
  if (tarefaId) {
    return <Link to={`/tarefas/${tarefaId}`}>{titulo}</Link>
  }
  return titulo
}

export function BlocoCard({
  ordem,
  titulo,
  origem = 'TAREFA',
  tarefaId = null,
  habitoId = null,
  duracaoMinutos,
  prioridade = null,
  prazo,
  projetoNome = null,
  horarioPreferencial = null,
  horaInicio = null,
  foraDaJanela = false,
  onDividir,
  motivoRecorrencia = null,
  mostrarJustificativa = false,
  diff = null,
  statusExecucao,
  tempoRestanteLabel,
  onRemover,
  removendo = false,
  pendente = false,
  espera = null,
  acoes,
  classeConclusao = '',
  efeitosConclusao = null,
}: BlocoCardProps) {
  const justificativa =
    mostrarJustificativa && origem === 'TAREFA' && prazo && prioridade
      ? formatarJustificativaBloco(prazo, prioridade)
      : null

  const className = [
    'plano-bloco',
    origem === 'HABITO' ? 'plano-bloco--habito' : null,
    diff === 'novo' ? 'plano-bloco--novo' : null,
    diff === 'removido' ? 'plano-bloco--removido' : null,
    statusExecucao === 'CONCLUIDO' ? 'plano-bloco--concluido' : null,
    statusExecucao === 'EM_ANDAMENTO' ? 'plano-bloco--andamento' : null,
    pendente ? 'plano-bloco--pendente' : null,
    classeConclusao || null,
  ]
    .filter(Boolean)
    .join(' ')

  return (
    <li
      className={className}
      aria-busy={pendente || undefined}
      style={{ '--linha-cor': corDaLinha({ origem, projetoNome }) } as CSSProperties}
    >
      {efeitosConclusao}
      <Marcador ordem={ordem} status={statusExecucao} />
      <div className="plano-bloco-corpo">
        <p className="plano-bloco-titulo">
          {origem === 'HABITO' ? <span className="plano-bloco-origem">Hábito</span> : null}
          {linkDoTitulo(origem, tarefaId, habitoId, titulo)}
          {diff === 'novo' ? (
            <span className="plano-bloco-diff" aria-label="Bloco novo nesta versão">
              Novo
            </span>
          ) : null}
        </p>
        <p className="plano-bloco-meta">
          {horaInicio ? <span aria-label="Horário de início">{horaInicio}</span> : null}
          {foraDaJanela ? <span className="badge status-atrasada">Não coube na janela</span> : null}
          <span className="plano-bloco-duracao">{formatarCapacidadeMinutos(duracaoMinutos)}</span>
          {origem === 'TAREFA' && prioridade ? (
            <span className={`plano-bloco-prioridade plano-bloco-prioridade--${prioridade.toLowerCase()}`}>
              <PrioridadeIcone prioridade={prioridade} />
              {labelPrioridade(prioridade)}
            </span>
          ) : null}
          {projetoNome ? <span className="badge badge--projeto">{projetoNome}</span> : null}
          {horarioPreferencial ? (
            <span aria-label="Horário preferencial">
              Pref. {horarioPreferencial.slice(0, 5)}
            </span>
          ) : null}
          {statusExecucao ? (
            <span className={`status-execucao status-execucao-${statusExecucao.toLowerCase()}`}>
              {labelStatusExecucao(statusExecucao)}
            </span>
          ) : null}
          {tempoRestanteLabel ? (
            <span aria-label="Tempo restante">Restante: {tempoRestanteLabel}</span>
          ) : null}
          {espera ? (
            <span className="badge status-atrasada" title={espera}>
              {espera}
            </span>
          ) : null}
        </p>
        {justificativa ? (
          <p className="plano-bloco-justificativa" title={justificativa}>
            {justificativa}
          </p>
        ) : null}
        {origem === 'HABITO' && motivoRecorrencia ? (
          <p className="plano-bloco-justificativa" title={motivoRecorrencia}>
            {motivoRecorrencia}
          </p>
        ) : null}
      </div>
      {onDividir ? (
        <button
          type="button"
          className="btn btn--secondary btn--sm"
          onClick={onDividir}
          disabled={pendente}
          aria-label={`Dividir ${titulo}`}
        >
          Dividir
        </button>
      ) : null}
      {onRemover ? (
        <button
          type="button"
          className="btn btn--ghost btn--sm plano-bloco-remover"
          onClick={onRemover}
          disabled={removendo}
          aria-busy={removendo}
          aria-label={`Remover ${titulo}`}
        >
          <XIcon aria-hidden />
          <span className="plano-bloco-acao-rotulo">Remover</span>
        </button>
      ) : null}
      {acoes ? <div className="plano-bloco-acoes-execucao">{acoes}</div> : null}
    </li>
  )
}
