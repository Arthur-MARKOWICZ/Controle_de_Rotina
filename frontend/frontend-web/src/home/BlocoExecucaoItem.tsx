import { CheckIcon, PlayIcon } from '@phosphor-icons/react'
import { useState } from 'react'

import { ConclusaoEfeitos } from '../conclusao/ConclusaoEfeitos'
import { classesConclusao, useConclusaoAnimada } from '../conclusao/useConclusaoAnimada'
import { tituloDoItemExecucao, type ItemExecucaoResponse } from '../execucao/api/execucaoApi'
import type { useSessaoAtiva } from '../execucao/SessaoAtivaContext'
import { useToast } from '../feedback/ToastProvider'
import {
  concluirHabitoDireto,
  listarHabitosDoDia,
  type HabitoDoDia,
} from '../habito/api/habitoApi'
import {
  seloConclusaoHabito,
  type ResultadoConclusaoHabito,
} from '../habito/resultadoConclusaoHabito'
import { rotuloEspera } from '../pendencia/api/espera'
import type { MotivoBlocoResponse } from '../planner/api/planoApi'
import { concluirTarefaDireto } from '../tarefa/api/tarefaApi'
import { BlocoCard } from './BlocoCard'
import type { usePlanoDoDia } from './usePlanoDoDia'

type Props = {
  item: ItemExecucaoResponse
  /** Vem de `plano.blocos`: a execução não repete o motivo. */
  motivo?: MotivoBlocoResponse | null
  dataPlano: string
  pendente: boolean
  home: ReturnType<typeof usePlanoDoDia>
  dataSelecionada: string
  pedirMinutos: (titulo: string, duracaoMinutos: number) => Promise<number | null>
  registrarInicio: ReturnType<typeof useSessaoAtiva>['registrarInicio']
  refrescarDoDia: () => Promise<void>
  onHabitosDoDia: (habitos: HabitoDoDia[]) => void
}

/** Bloco do plano aprovado, com Iniciar e Concluir direto (animado) de tarefa ou hábito. */
export function BlocoExecucaoItem({
  item,
  motivo,
  dataPlano,
  pendente,
  home,
  dataSelecionada,
  pedirMinutos,
  registrarInicio,
  refrescarDoDia,
  onHabitosDoDia,
}: Props) {
  const toast = useToast()
  const [efeito, setEfeito] = useState<{ xp: number | null; selo: ResultadoConclusaoHabito | null }>({
    xp: null,
    selo: null,
  })
  // O bloco continua no plano (vira "Concluído"): a animação não recolhe, e o refetch vem depois.
  const { estado, reduzido, concluir } = useConclusaoAnimada({
    onSaiu: async () => {
      try {
        await atualizar()
      } catch (error) {
        toast.error(error instanceof Error ? error.message : 'Não foi possível atualizar o plano.')
      }
    },
  })
  const animando = estado !== 'ocioso'

  const status = item.execucao.status
  const titulo = tituloDoItemExecucao(item)
  const origem = item.habitoResumo ? 'HABITO' : 'TAREFA'
  const habitoId = item.habitoResumo?.id
  const bloqueada = origem === 'TAREFA' && (item.tarefaResumo?.bloqueada ?? false)
  const espera = bloqueada
    ? (rotuloEspera(item.tarefaResumo?.esperas) ?? 'Bloqueada por espera')
    : null
  const podeIniciar = (status === 'NAO_INICIADO' || status === 'ABORTADO') && !bloqueada

  async function atualizar() {
    await home.recarregarExecucoes()
    if (origem === 'HABITO') {
      onHabitosDoDia(await listarHabitosDoDia(dataSelecionada))
    } else {
      await refrescarDoDia()
    }
  }

  async function concluirHabito() {
    if (!habitoId) {
      return
    }
    const minutos = await pedirMinutos(titulo, item.bloco.duracaoMinutos)
    if (minutos === null) {
      return
    }
    try {
      await concluir(async () => {
        const execucao = await concluirHabitoDireto(habitoId, dataSelecionada, minutos)
        const xp = execucao.xp?.ganhoNesteRequest ?? 0
        toast.success(xp > 0 ? `+${xp} XP` : 'Hábito concluído')
        setEfeito({ xp, selo: seloConclusaoHabito(minutos, item.bloco.duracaoMinutos) })
        return execucao
      })
    } catch (error) {
      toast.error(
        error instanceof Error ? error.message : 'Não foi possível concluir o hábito.',
      )
    }
  }

  async function concluirTarefa() {
    const tarefaId = item.tarefaResumo?.id
    if (!tarefaId) {
      return
    }
    try {
      await concluir(async () => {
        const execucao = await concluirTarefaDireto(tarefaId, {
          data: dataSelecionada,
          blocoId: item.bloco.id,
        })
        const xp = execucao.xp?.ganhoNesteRequest ?? 0
        toast.success(xp > 0 ? `+${xp} XP` : 'Sessão concluída')
        setEfeito({ xp, selo: null })
        return execucao
      })
    } catch (error) {
      toast.error(
        error instanceof Error ? error.message : 'Não foi possível concluir a tarefa.',
      )
    }
  }

  async function iniciar() {
    registrarInicio(titulo, item.bloco.duracaoMinutos, {
      id: null,
      blocoPlanoId: item.bloco.id,
      status: 'EM_ANDAMENTO',
      iniciadoEm: new Date().toISOString(),
      concluidoEm: null,
      abortadoEm: null,
    })
    const resposta = await home.handleIniciar(item)
    if (resposta) {
      registrarInicio(titulo, item.bloco.duracaoMinutos, resposta)
    } else {
      await refrescarDoDia()
    }
  }

  const bloqueado = pendente || animando

  return (
    <BlocoCard
      ordem={item.bloco.ordem}
      titulo={titulo}
      origem={origem}
      tarefaId={item.tarefaResumo?.id}
      habitoId={habitoId}
      duracaoMinutos={item.bloco.duracaoMinutos}
      prioridade={item.tarefaResumo?.prioridade}
      projetoNome={item.tarefaResumo?.projetoNome}
      horarioPreferencial={item.habitoResumo?.horarioPreferencial}
      motivo={motivo}
      dataPlano={dataPlano}
      horaInicio={item.bloco.horaInicio}
      foraDaJanela={item.bloco.foraDaJanela}
      statusExecucao={status}
      pendente={pendente}
      espera={espera}
      classeConclusao={classesConclusao(estado, {
        parcial: efeito.selo?.tipo === 'PARCIAL',
        reduzido,
        recolhe: false,
      })}
      efeitosConclusao={
        animando ? (
          <ConclusaoEfeitos xp={efeito.xp} selo={efeito.selo} reduzido={reduzido} />
        ) : null
      }
      acoes={
        podeIniciar ? (
          <>
            <button
              type="button"
              className="btn btn--primary btn--sm"
              onClick={() => void iniciar()}
              disabled={bloqueado}
              aria-label={`Iniciar ${titulo}`}
            >
              <PlayIcon aria-hidden />
              <span className="plano-bloco-acao-rotulo">Iniciar</span>
            </button>
            {origem === 'HABITO' && habitoId ? (
              <button
                type="button"
                className="btn btn--secondary btn--sm"
                disabled={bloqueado}
                onClick={() => void concluirHabito()}
                aria-label={`Concluir direto ${titulo}`}
              >
                <CheckIcon aria-hidden />
                <span className="plano-bloco-acao-rotulo">Concluir</span>
              </button>
            ) : null}
            {origem === 'TAREFA' && item.tarefaResumo?.id ? (
              <button
                type="button"
                className="btn btn--secondary btn--sm"
                disabled={bloqueado}
                onClick={() => void concluirTarefa()}
                aria-label={`Concluir direto ${titulo}`}
              >
                <CheckIcon aria-hidden />
                <span className="plano-bloco-acao-rotulo">Concluir</span>
              </button>
            ) : null}
          </>
        ) : null
      }
    />
  )
}
