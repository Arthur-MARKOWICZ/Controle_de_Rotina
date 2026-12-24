import { useEffect, useState } from 'react'

import type { EsperaResumo } from '../pendencia/api/espera'
import type { ObjetivoResumo } from '../objetivo/api/objetivoApi'
import type { TagResumo } from '../tag/api/tagApi'
import { buscarTarefa, type TarefaResponse } from './api/tarefaApi'
import { instantParaDatetimeLocal } from './datetime'
import type { TarefaDrawerState } from './TarefaDrawer'
import type { TarefaFormValues } from './validation/tarefaForm'

type Snapshot = {
  values: TarefaFormValues
  projetoId: string
  tagIds: string[]
  objetivoIds: string[]
}

export const FORM_ID = 'tarefa-drawer-form'

const VAZIO: TarefaFormValues = {
  titulo: '',
  descricao: '',
  prioridade: '',
  prazo: '',
  duracaoMinutos: '',
  status: '',
  recorrencia: '',
  recorrenciaCopiarSubtarefas: true,
}

function valoresDaTarefa(tarefa: TarefaResponse): TarefaFormValues {
  return {
    titulo: tarefa.titulo,
    descricao: tarefa.descricao,
    prioridade: tarefa.prioridade,
    prazo: instantParaDatetimeLocal(tarefa.prazo),
    duracaoMinutos: tarefa.duracaoMinutos,
    status: tarefa.status,
    recorrencia: tarefa.recorrencia ?? '',
    // Sem regra o servidor devolve false; ao ligar a repetição a caixa começa marcada.
    recorrenciaCopiarSubtarefas: tarefa.recorrencia ? tarefa.recorrenciaCopiarSubtarefas : true,
  }
}

/** Formulário da ficha: carga, snapshot do que está salvo e `alterado`. */
export function useTarefaFicha(
  id: string | undefined,
  modo: 'criar' | 'editar',
  estado: TarefaDrawerState,
) {
  const [inicial, setInicial] = useState<Snapshot>(() => ({
    values: {
      ...VAZIO,
      titulo: estado.titulo ?? '',
      prioridade: estado.prioridade ?? '',
      prazo: instantParaDatetimeLocal(estado.prazo),
      duracaoMinutos: estado.duracaoMinutos ?? '',
    },
    projetoId: '',
    tagIds: estado.tags?.map((tag) => tag.id) ?? [],
    objetivoIds: [],
  }))
  const [values, setValues] = useState<TarefaFormValues>(inicial.values)
  const [projetoId, setProjetoId] = useState('')
  const [projetoNomeVinculado, setProjetoNomeVinculado] = useState<string | null>(null)
  const [tagIds, setTagIds] = useState<string[]>(inicial.tagIds)
  const [tagsSelecionadas, setTagsSelecionadas] = useState<TagResumo[]>(estado.tags ?? [])
  const [objetivoIds, setObjetivoIds] = useState<string[]>(inicial.objetivoIds)
  const [objetivosSelecionados, setObjetivosSelecionados] = useState<ObjetivoResumo[]>([])
  const [tarefa, setTarefa] = useState<TarefaResponse | null>(null)
  const [esperas, setEsperas] = useState<EsperaResumo[]>([])
  const [carregando, setCarregando] = useState(modo === 'editar')
  const [erro, setErro] = useState<string | null>(null)

  const alterado =
    JSON.stringify(values) !== JSON.stringify(inicial.values) ||
    projetoId !== inicial.projetoId ||
    JSON.stringify(tagIds) !== JSON.stringify(inicial.tagIds) ||
    JSON.stringify(objetivoIds) !== JSON.stringify(inicial.objetivoIds)

  function aplicarTarefa(carregada: TarefaResponse) {
    const valores = valoresDaTarefa(carregada)
    setTarefa(carregada)
    setValues(valores)
    setProjetoId(carregada.projetoId ?? '')
    setProjetoNomeVinculado(carregada.projetoNome ?? null)
    const ids = carregada.tags?.map((tag) => tag.id) ?? []
    setTagIds(ids)
    setTagsSelecionadas(carregada.tags ?? [])
    const objetivos = carregada.objetivos ?? []
    const idsObjetivos = objetivos.map((objetivo) => objetivo.id)
    setObjetivoIds(idsObjetivos)
    setObjetivosSelecionados(objetivos)
    setEsperas(carregada.esperas ?? [])
    setInicial({
      values: valores,
      projetoId: carregada.projetoId ?? '',
      tagIds: ids,
      objetivoIds: idsObjetivos,
    })
  }

  useEffect(() => {
    if (modo !== 'editar' || !id) {
      return
    }
    const tarefaId = id
    let ativo = true
    async function carregar() {
      setCarregando(true)
      setErro(null)
      try {
        const carregada = await buscarTarefa(tarefaId)
        if (ativo) {
          aplicarTarefa(carregada)
        }
      } catch {
        if (ativo) {
          setErro('Não foi possível carregar a tarefa.')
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
  }, [id, modo])

  return {
    values,
    setValues,
    projetoId,
    setProjetoId,
    projetoNomeVinculado,
    setProjetoNomeVinculado,
    tagIds,
    setTagIds,
    tagsSelecionadas,
    setTagsSelecionadas,
    objetivoIds,
    setObjetivoIds,
    objetivosSelecionados,
    setObjetivosSelecionados,
    tarefa,
    setTarefa,
    esperas,
    setEsperas,
    carregando,
    erro,
    setErro,
    setInicial,
    alterado,
    aplicarTarefa,
  }
}

export type TarefaFicha = ReturnType<typeof useTarefaFicha>
