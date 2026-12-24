import { useEffect, useRef, useState, type FormEvent } from 'react'

import { useToast } from '../feedback/ToastProvider'
import {
  adicionarBloco,
  adicionarBlocoHabito,
  buscarPlano,
  dividirBloco,
  removerBloco,
  type ItemNaoAlocadoResponse,
  type PlanoResponse,
} from '../planner/api/planoApi'
import { ehBlocoHabito, tarefaIdsNoPlano, tituloDoBloco } from '../planner/blocoOrigem'
import { filtrarElegiveisForaDoPlano, statusElegiveisParaPlano } from '../planner/data'
import { listarTarefas, type TarefaResponse } from '../tarefa/api/tarefaApi'
import { escolherBlocoMenorPrioridade } from './justificativa'
import { aplicarRemoverBloco, encontrarBloco, restaurarBloco } from './otimista'
import { mensagemErro } from './planoComum'

export type TarefaEmAdicao = { id: string; titulo: string }

type Opcoes = {
  plano: PlanoResponse | null
  setPlano: (proximo: PlanoResponse | null | ((atual: PlanoResponse | null) => PlanoResponse | null)) => void
  ehRascunho: boolean
  elegiveisTick: number
  novaRequisicao: () => () => boolean
  marcarPendente: (id: string, pendente: boolean) => void
  erroComRetry: (mensagem: string, tentarDeNovo: () => void) => void
}

/** Blocos do plano em rascunho: elegíveis, adicionar e remover. */
export function useBlocosDoPlano({
  plano,
  setPlano,
  ehRascunho,
  elegiveisTick,
  novaRequisicao,
  marcarPendente,
  erroComRetry,
}: Opcoes) {
  const toast = useToast()
  const [elegiveis, setElegiveis] = useState<TarefaResponse[]>([])
  const [tarefaSelecionadaId, setTarefaSelecionadaId] = useState('')
  const [tarefaEmAdicao, setTarefaEmAdicao] = useState<TarefaEmAdicao | null>(null)
  const [carregandoElegiveis, setCarregandoElegiveis] = useState(false)
  const remocoesEmVoo = useRef(0)

  useEffect(() => {
    if (!ehRascunho || !plano) {
      setElegiveis([])
      setTarefaSelecionadaId('')
      return
    }

    let cancelado = false
    const idsNoPlano = tarefaIdsNoPlano(plano.blocos)

    async function carregarElegiveis() {
      setCarregandoElegiveis(true)
      try {
        const page = await listarTarefas({
          status: statusElegiveisParaPlano(),
          page: 0,
          size: 100,
          sort: 'prazo',
          direction: 'asc',
        })
        if (cancelado) {
          return
        }
        const disponiveis = filtrarElegiveisForaDoPlano(page.content, idsNoPlano)
        setElegiveis(disponiveis)
        setTarefaSelecionadaId((atual) =>
          disponiveis.some((tarefa) => tarefa.id === atual) ? atual : '',
        )
      } catch {
        if (!cancelado) {
          setElegiveis([])
        }
      } finally {
        if (!cancelado) {
          setCarregandoElegiveis(false)
        }
      }
    }

    void carregarElegiveis()
    return () => {
      cancelado = true
    }
  }, [ehRascunho, plano, elegiveisTick])

  /** Leitura silenciosa (sem skeleton) para reconciliar depois de um `DELETE` sem corpo. */
  async function reconciliarPlano(data: string) {
    const atual = novaRequisicao()
    try {
      const atualizado = await buscarPlano({ data })
      if (atual()) {
        setPlano(atualizado)
      }
    } catch {
      // A lista otimista continua válida; a próxima carga corrige divergências.
    }
  }

  async function adicionarTarefaAoPlano(planoId: string, tarefa: TarefaEmAdicao): Promise<boolean> {
    const atual = novaRequisicao()
    setTarefaEmAdicao(tarefa)
    try {
      const atualizado = await adicionarBloco(planoId, tarefa.id)
      if (atual()) {
        setPlano(atualizado)
      }
      return true
    } catch (error) {
      erroComRetry(
        mensagemErro(error, 'Não foi possível adicionar a tarefa ao plano.'),
        () => void adicionarTarefaAoPlano(planoId, tarefa),
      )
      return false
    } finally {
      setTarefaEmAdicao(null)
    }
  }

  async function adicionarHabitoAoPlano(
    planoId: string,
    habito: { id: string; titulo: string },
  ): Promise<boolean> {
    const atual = novaRequisicao()
    setTarefaEmAdicao(habito)
    try {
      const atualizado = await adicionarBlocoHabito(planoId, habito.id)
      if (atual()) {
        setPlano(atualizado)
      }
      return true
    } catch (error) {
      erroComRetry(
        mensagemErro(error, 'Não foi possível adicionar o hábito ao plano.'),
        () => void adicionarHabitoAoPlano(planoId, habito),
      )
      return false
    } finally {
      setTarefaEmAdicao(null)
    }
  }

  async function handleDividir(blocoId: string) {
    if (!plano || !ehRascunho) {
      return
    }
    const atual = novaRequisicao()
    marcarPendente(blocoId, true)
    try {
      const atualizado = await dividirBloco(plano.id, blocoId)
      if (atual()) {
        setPlano(atualizado)
      }
    } catch (error) {
      erroComRetry(
        mensagemErro(error, 'Não foi possível dividir o bloco.'),
        () => void handleDividir(blocoId),
      )
    } finally {
      marcarPendente(blocoId, false)
    }
  }

  async function handleRemover(blocoId: string) {
    if (!plano || !ehRascunho) {
      return
    }
    const { id: planoId, data } = plano
    const bloco = encontrarBloco(plano, blocoId)
    if (!bloco) {
      return
    }
    const titulo = tituloDoBloco(bloco)
    remocoesEmVoo.current += 1
    marcarPendente(blocoId, true)
    setPlano((atual) =>
      atual && atual.id === planoId ? aplicarRemoverBloco(atual, blocoId) : atual,
    )
    try {
      await removerBloco(planoId, blocoId)
      toast.success(`Removido: ${titulo}`, {
        action: {
          label: 'Desfazer',
          onClick: () => {
            if (ehBlocoHabito(bloco)) {
              const habitoId = bloco.habitoId ?? bloco.habito?.id
              if (habitoId) {
                void adicionarHabitoAoPlano(planoId, { id: habitoId, titulo })
              }
              return
            }
            const tarefaId = bloco.tarefaId ?? bloco.tarefa?.id
            if (tarefaId) {
              void adicionarTarefaAoPlano(planoId, { id: tarefaId, titulo })
            }
          },
        },
      })
      remocoesEmVoo.current -= 1
      if (remocoesEmVoo.current === 0) {
        await reconciliarPlano(data)
      }
    } catch (error) {
      remocoesEmVoo.current -= 1
      setPlano((atual) => (atual && atual.id === planoId ? restaurarBloco(atual, bloco) : atual))
      erroComRetry(
        mensagemErro(error, 'Não foi possível remover o bloco.'),
        () => void handleRemover(blocoId),
      )
    } finally {
      marcarPendente(blocoId, false)
    }
  }

  async function handleAdicionarOmitido(item: ItemNaoAlocadoResponse) {
    if (!plano || !ehRascunho) {
      return
    }
    if (item.tipo === 'HABITO') {
      await adicionarHabitoAoPlano(plano.id, { id: item.id, titulo: item.titulo })
      return
    }
    await adicionarTarefaAoPlano(plano.id, { id: item.id, titulo: item.titulo })
  }

  async function handleRemoverMenorPrioridade() {
    if (!plano || !ehRascunho) {
      return
    }
    const alvo = escolherBlocoMenorPrioridade(plano.blocos)
    if (alvo) {
      await handleRemover(alvo.id)
    }
  }

  async function handleAdicionar(event: FormEvent) {
    event.preventDefault()
    const tarefa = elegiveis.find((item) => item.id === tarefaSelecionadaId)
    if (!plano || !ehRascunho || !tarefa) {
      return
    }
    if (await adicionarTarefaAoPlano(plano.id, { id: tarefa.id, titulo: tarefa.titulo })) {
      setTarefaSelecionadaId('')
    }
  }

  return {
    elegiveis,
    tarefaSelecionadaId,
    setTarefaSelecionadaId,
    tarefaEmAdicao,
    carregandoElegiveis,
    handleDividir,
    handleRemover,
    handleRemoverMenorPrioridade,
    handleAdicionar,
    handleAdicionarOmitido,
  }
}
