import { useState, type Dispatch, type SetStateAction } from 'react'

import {
  abortarExecucao,
  concluirExecucao,
  iniciarExecucao,
  listarExecucoes,
  type ExecucaoResponse,
  type ItemExecucaoResponse,
} from '../execucao/api/execucaoApi'
import { useToast } from '../feedback/ToastProvider'
import type { useConfirmDialog } from '../feedback/useConfirmDialog'
import type { PlanoResponse } from '../planner/api/planoApi'
import { mensagensFeedbackXp } from '../xp/feedbackXp'
import { useXpProgress } from '../xp/XpProgressContext'
import { aplicarAbortar, aplicarConcluir, aplicarIniciar, mesclarExecucao, restaurarItem } from './otimista'
import { mensagemErro } from './planoComum'

type Opcoes = {
  plano: PlanoResponse | null
  itensExecucao: ItemExecucaoResponse[]
  setItensExecucao: Dispatch<SetStateAction<ItemExecucaoResponse[]>>
  dataSelecionada: string
  confirm: ReturnType<typeof useConfirmDialog>['confirm']
  marcarPendente: (id: string, pendente: boolean) => void
  erroComRetry: (mensagem: string, tentarDeNovo: () => void) => void
}

/** Itens de execução do dia (iniciar, concluir, abortar) e o XP ganho na sessão. */
export function useExecucoesDoDia({
  plano,
  itensExecucao,
  setItensExecucao,
  dataSelecionada,
  confirm,
  marcarPendente,
  erroComRetry,
}: Opcoes) {
  const toast = useToast()
  const { progresso, aplicarProgresso } = useXpProgress()
  const [xpGanhoSessao, setXpGanhoSessao] = useState(0)

  /**
   * Execução otimista: aplica `otimista` já, chama a API, mescla a resposta;
   * em erro restaura o item e oferece “Tentar de novo”.
   */
  async function executarOtimista(
    item: ItemExecucaoResponse,
    otimista: (itens: ItemExecucaoResponse[]) => ItemExecucaoResponse[],
    chamada: () => Promise<ExecucaoResponse>,
    mensagemFalha: string,
    tentarDeNovo: () => void,
  ): Promise<ExecucaoResponse | null> {
    const blocoId = item.bloco.id
    marcarPendente(blocoId, true)
    setItensExecucao(otimista)
    try {
      const resposta = await chamada()
      setItensExecucao((atual) => mesclarExecucao(atual, blocoId, resposta))
      return resposta
    } catch (error) {
      setItensExecucao((atual) => restaurarItem(atual, item))
      erroComRetry(mensagemErro(error, mensagemFalha), tentarDeNovo)
      return null
    } finally {
      marcarPendente(blocoId, false)
    }
  }

  async function recarregarExecucoes() {
    if (plano?.status !== 'APROVADO') {
      return
    }
    const execucoes = await listarExecucoes(dataSelecionada)
    setItensExecucao(execucoes.itens)
  }

  async function handleIniciar(item: ItemExecucaoResponse): Promise<ExecucaoResponse | null> {
    const blocoId = item.bloco.id
    return executarOtimista(
      item,
      (itens) => aplicarIniciar(itens, blocoId, new Date()),
      () => iniciarExecucao(blocoId),
      'Não foi possível iniciar a execução.',
      () => void handleIniciar(item),
    )
  }

  async function handleConcluir(item: ItemExecucaoResponse) {
    const execucaoId = item.execucao.id
    if (!execucaoId) {
      return
    }
    const resultado = await executarOtimista(
      item,
      (itens) => aplicarConcluir(itens, item.bloco.id, new Date()),
      () => concluirExecucao(execucaoId),
      'Não foi possível concluir a execução.',
      () => void handleConcluir(item),
    )
    const xp = resultado?.xp
    if (!xp) {
      return
    }
    const nivelAnterior = progresso?.nivel ?? null
    for (const mensagem of mensagensFeedbackXp(xp, nivelAnterior)) {
      toast.success(mensagem)
    }
    if (xp.ganhoNesteRequest > 0) {
      setXpGanhoSessao((atual) => atual + xp.ganhoNesteRequest)
    }
    aplicarProgresso(xp.progresso)
  }

  async function handleAbortar(item: ItemExecucaoResponse) {
    const execucaoId = item.execucao.id
    if (!execucaoId) {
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
    await executarOtimista(
      item,
      (itens) => aplicarAbortar(itens, item.bloco.id, new Date()),
      () => abortarExecucao(execucaoId),
      'Não foi possível abortar a execução.',
      () => void handleAbortar(item),
    )
  }

  return {
    itensExecucao,
    xpGanhoSessao,
    somarXpGanhoSessao: (ganho: number) => {
      if (ganho > 0) {
        setXpGanhoSessao((atual) => atual + ganho)
      }
    },
    handleIniciar,
    handleConcluir,
    handleAbortar,
    recarregarExecucoes,
  }
}
