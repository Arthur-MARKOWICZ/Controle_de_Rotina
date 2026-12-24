import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { useToast } from '../feedback/ToastProvider'
import type { useConfirmDialog } from '../feedback/useConfirmDialog'
import type { CriarEsperaRequest } from '../pendencia/api/espera'
import {
  atualizarTarefa,
  buscarTarefa,
  criarEsperaTarefa,
  criarTarefa,
  excluirEsperaTarefa,
  excluirTarefa,
  restaurarTarefa,
  type TarefaResponse,
} from './api/tarefaApi'
import { confirmacaoCancelarRecorrente, confirmacaoCascataPai } from './cascataConfirmacao'
import { datetimeLocalParaInstant, instantParaDatetimeLocal } from './datetime'
import type { TarefaFicha } from './useTarefaFicha'
import { validarTarefaForm, type Prioridade, type StatusTarefa } from './validation/tarefaForm'

function mensagemErro(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

type Opcoes = {
  id: string | undefined
  modo: 'criar' | 'editar'
  ficha: TarefaFicha
  confirm: ReturnType<typeof useConfirmDialog>['confirm']
  aoAtualizar: (tarefa: TarefaResponse) => void
  aoCriar: (tarefa: TarefaResponse) => void
  voltarParaLista: () => void
}

/** Salvar, excluir, restaurar, desvincular projeto e esperas da ficha. */
export function useTarefaAcoes({
  id,
  modo,
  ficha,
  confirm,
  aoAtualizar,
  aoCriar,
  voltarParaLista,
}: Opcoes) {
  const navigate = useNavigate()
  const toast = useToast()
  const {
    values,
    projetoId,
    setProjetoId,
    setProjetoNomeVinculado,
    tagIds,
    objetivoIds,
    tarefa,
    setTarefa,
    setEsperas,
    setErro,
    setInicial,
    aplicarTarefa,
  } = ficha
  const deletada = tarefa?.deletada ?? false
  const [enviando, setEnviando] = useState(false)
  const [desvinculando, setDesvinculando] = useState(false)
  const [excluindo, setExcluindo] = useState(false)
  const [restaurando, setRestaurando] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setErro(null)

    if (deletada) {
      setErro('Restaure a tarefa antes de editar.')
      return
    }

    const prazoInalterado =
      modo === 'editar' && values.prazo === instantParaDatetimeLocal(tarefa?.prazo)
    const validacao = validarTarefaForm(values, { modo, prazoInalterado })
    if (validacao) {
      setErro(validacao)
      return
    }

    const cancelando =
      modo === 'editar' && values.status === 'CANCELADA' && tarefa?.status !== 'CANCELADA'
    let proximaOcorrencia = false
    if (cancelando && tarefa?.recorrencia && values.recorrencia) {
      const escolha = await confirm(
        confirmacaoCancelarRecorrente(tarefa.titulo, Boolean(tarefa.temFilhos)),
      )
      if (!escolha) {
        return
      }
      proximaOcorrencia = escolha === true
    } else if (modo === 'editar' && tarefa?.temFilhos) {
      const novoStatus = values.status as StatusTarefa
      if (novoStatus === 'FINALIZADA' && tarefa.status !== 'FINALIZADA') {
        const confirmado = await confirm(confirmacaoCascataPai('finalizar'))
        if (!confirmado) {
          return
        }
      } else if (cancelando) {
        const confirmado = await confirm(confirmacaoCascataPai('cancelar'))
        if (!confirmado) {
          return
        }
      }
    }

    const corpo = {
      titulo: values.titulo.trim(),
      descricao: values.descricao.trim(),
      prioridade: values.prioridade as Prioridade,
      // PATCH: o backend trata prazo nulo como "não alterar"; ausente e nulo têm o mesmo efeito.
      // Reenviar o prazo salvo seria recusado (vencida) e deslocaria a base da série.
      prazo: prazoInalterado ? undefined : (datetimeLocalParaInstant(values.prazo) ?? undefined),
      ...(tarefa?.temFilhos ? {} : { duracaoMinutos: values.duracaoMinutos as number }),
    }
    const regra = values.recorrencia
      ? {
          recorrencia: values.recorrencia,
          recorrenciaCopiarSubtarefas: values.recorrenciaCopiarSubtarefas ?? true,
        }
      : null

    setEnviando(true)
    try {
      if (modo === 'criar') {
        const criada = await criarTarefa({
          ...corpo,
          ...regra,
          projetoId: projetoId || undefined,
          tagIds,
          objetivoIds,
        })
        toast.success('Tarefa criada', {
          action: { label: 'Abrir', onClick: () => navigate(`/tarefas/${criada.id}`) },
        })
        aoCriar(criada)
      } else if (id) {
        const atualizada = await atualizarTarefa(id, {
          ...corpo,
          status: values.status as StatusTarefa,
          ...(regra ?? (tarefa?.recorrencia ? { recorrencia: null } : {})),
          ...(proximaOcorrencia ? { proximaOcorrencia } : {}),
          ...(projetoId ? { projetoId } : {}),
          tagIds,
          // Subtarefa não tem objetivo: o backend recusa; omitir não mexe nos vínculos.
          ...(tarefa?.parentId ? {} : { objetivoIds }),
        })
        toast.success('Tarefa salva')
        aoAtualizar(atualizada)
      }
      voltarParaLista()
    } catch (error) {
      setErro(
        mensagemErro(
          error,
          modo === 'criar'
            ? 'Não foi possível criar a tarefa. Tente novamente.'
            : 'Não foi possível atualizar a tarefa. Tente novamente.',
        ),
      )
    } finally {
      setEnviando(false)
    }
  }

  async function handleDesvincular() {
    if (!id || !projetoId || deletada) {
      return
    }
    setErro(null)
    setDesvinculando(true)
    try {
      const atualizada = await atualizarTarefa(id, { projetoId: null })
      setTarefa(atualizada)
      setProjetoId(atualizada.projetoId ?? '')
      setProjetoNomeVinculado(atualizada.projetoNome ?? null)
      setInicial((atual) => ({ ...atual, projetoId: atualizada.projetoId ?? '' }))
      aoAtualizar(atualizada)
      toast.success('Projeto desvinculado')
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível desvincular o projeto. Tente novamente.'))
    } finally {
      setDesvinculando(false)
    }
  }

  async function recarregarEsperas(tarefaId: string) {
    try {
      const atualizada = await buscarTarefa(tarefaId)
      setTarefa(atualizada)
      setEsperas(atualizada.esperas ?? [])
      aoAtualizar(atualizada)
    } catch {
      /* a lista local já reflete a operação; o bloqueio atualiza no próximo load */
    }
  }

  async function handleCriarEspera(body: CriarEsperaRequest) {
    if (!id) {
      return
    }
    const criada = await criarEsperaTarefa(id, body)
    setEsperas((atual) => [...atual, criada])
    await recarregarEsperas(id)
  }

  async function handleRemoverEspera(esperaId: string) {
    if (!id) {
      return
    }
    await excluirEsperaTarefa(id, esperaId)
    setEsperas((atual) => atual.filter((espera) => espera.id !== esperaId))
    await recarregarEsperas(id)
  }

  async function handleExcluir() {
    if (!tarefa || deletada) {
      return
    }
    const confirmado = await confirm(
      tarefa.temFilhos
        ? confirmacaoCascataPai('excluir')
        : {
            title: 'Excluir tarefa?',
            message: 'A tarefa será excluída. Você poderá restaurá-la nesta tela.',
            confirmLabel: 'Excluir',
          },
    )
    if (!confirmado) {
      return
    }
    setErro(null)
    setExcluindo(true)
    try {
      await excluirTarefa(tarefa.id)
      const excluida = { ...tarefa, deletada: true, deletedAt: new Date().toISOString() }
      setTarefa(excluida)
      aoAtualizar(excluida)
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível excluir a tarefa. Tente novamente.'))
    } finally {
      setExcluindo(false)
    }
  }

  async function handleRestaurar() {
    if (!tarefa || !deletada) {
      return
    }
    setErro(null)
    setRestaurando(true)
    try {
      const restaurada = await restaurarTarefa(tarefa.id)
      aplicarTarefa(restaurada)
      aoAtualizar(restaurada)
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível restaurar a tarefa. Tente novamente.'))
    } finally {
      setRestaurando(false)
    }
  }

  return {
    enviando,
    desvinculando,
    excluindo,
    restaurando,
    handleSubmit,
    handleDesvincular,
    handleCriarEspera,
    handleRemoverEspera,
    handleExcluir,
    handleRestaurar,
  }
}
