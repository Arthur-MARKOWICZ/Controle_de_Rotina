import { useRef, useState } from 'react'

import { ApiError } from '../auth/api/authApi'
import {
  atualizarCapacidadeOverride,
  criarCapacidadeOverride,
  listarCapacidadesOverride,
} from '../capacidade/api/capacidadeOverrideApi'
import {
  consultarCapacidadeResolvida,
  type CapacidadeResolvidaResponse,
} from '../capacidade/api/capacidadeResolvidaApi'
import {
  atualizarCapacidadeSemanal,
  criarCapacidadeSemanal,
  listarCapacidadesSemanais,
  type CapacidadeSemanalResponse,
} from '../capacidade/api/capacidadeSemanalApi'
import { buscarPlano, type PlanoResponse } from '../planner/api/planoApi'
import { dataHojeIso } from '../planner/data'
import {
  alteracoesDiasUteis,
  capacidadeConfigurada,
  HORAS_PRESET_DIAS_UTEIS,
} from './capacidadeInicial'
import { capacidadeDoDia, mensagemErro } from './planoComum'

const MENSAGEM_CAPACIDADE_MUDOU = 'A capacidade mudou, tente de novo.'

type Opcoes = {
  capacidade: CapacidadeResolvidaResponse | undefined
  setCapacidade: (capacidade: CapacidadeResolvidaResponse | undefined) => void
  setPlano: (plano: PlanoResponse | null) => void
  dataSelecionada: string
  setCtaGerarAposCapacidade: (cta: boolean) => void
  novaRequisicao: () => () => boolean
  carregarDatasProposta: (plano: PlanoResponse | null) => Promise<void>
  erroComRetry: (mensagem: string, tentarDeNovo: () => void) => void
  gerarAgora: () => Promise<void>
}

/** Passo de capacidade antes de gerar e ajuste das horas de hoje. */
export function useCapacidadeDoDia({
  capacidade,
  setCapacidade,
  setPlano,
  dataSelecionada,
  setCtaGerarAposCapacidade,
  novaRequisicao,
  carregarDatasProposta,
  erroComRetry,
  gerarAgora,
}: Opcoes) {
  const [ajustarCapacidadeAberto, setAjustarCapacidadeAberto] = useState(false)
  const [salvandoCapacidadeHoje, setSalvandoCapacidadeHoje] = useState(false)
  const [capacidadeInicialAberta, setCapacidadeInicialAberta] = useState(false)
  const [salvandoCapacidadeInicial, setSalvandoCapacidadeInicial] = useState(false)
  const [erroCapacidadeInicial, setErroCapacidadeInicial] = useState<string | null>(null)
  /** Semana lida quando a guarda abriu o passo de capacidade. */
  const semanaCapacidade = useRef<CapacidadeSemanalResponse[]>([])
  /** Trava síncrona contra clique duplo no passo de capacidade. */
  const gravandoCapacidadeInicial = useRef(false)

  /**
   * "Sem capacidade configurada": resolvida do dia = 0 e nenhum dia do template com horas.
   * O template só é lido quando o dia está zerado; se a leitura falhar, gera mesmo assim.
   */
  async function faltaCapacidade(): Promise<boolean> {
    if ((capacidade?.horas ?? 0) > 0) {
      return false
    }
    try {
      const semana = await listarCapacidadesSemanais()
      semanaCapacidade.current = semana
      return !capacidadeConfigurada(semana)
    } catch {
      return false
    }
  }

  function abrirCapacidadeInicial() {
    setErroCapacidadeInicial(null)
    setCapacidadeInicialAberta(true)
  }

  async function gravarOverrideHoje(data: string, horas: number) {
    const existentes = await listarCapacidadesOverride({ dataDe: data, dataAte: data })
    const ativo = existentes.find((item) => item.ativo && item.data === data)
    if (ativo) {
      await atualizarCapacidadeOverride(ativo.id, { horas })
    } else {
      await criarCapacidadeOverride({ data, horas })
    }
  }

  /** Grava a capacidade escolhida no passo inicial e, no sucesso, gera o plano. */
  async function salvarCapacidadeInicialEGerar(gravar: () => Promise<unknown>) {
    if (gravandoCapacidadeInicial.current) {
      return
    }
    gravandoCapacidadeInicial.current = true
    setSalvandoCapacidadeInicial(true)
    setErroCapacidadeInicial(null)
    try {
      await gravar()
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        semanaCapacidade.current = await listarCapacidadesSemanais().catch(
          () => semanaCapacidade.current,
        )
        setErroCapacidadeInicial(MENSAGEM_CAPACIDADE_MUDOU)
      } else {
        setErroCapacidadeInicial(mensagemErro(error, 'Não foi possível salvar a capacidade.'))
      }
      return
    } finally {
      gravandoCapacidadeInicial.current = false
      setSalvandoCapacidadeInicial(false)
    }
    setCapacidadeInicialAberta(false)
    const data = dataSelecionada
    const resolvidas = await consultarCapacidadeResolvida({ dataDe: data, dataAte: data }).catch(
      () => null,
    )
    if (resolvidas) {
      setCapacidade(capacidadeDoDia(resolvidas, data))
    }
    await gerarAgora()
  }

  async function handleUsarDiasUteis() {
    await salvarCapacidadeInicialEGerar(async () => {
      const { criar, atualizar } = alteracoesDiasUteis(semanaCapacidade.current)
      await Promise.all([
        criar.length > 0 ? criarCapacidadeSemanal(criar) : null,
        ...atualizar.map((id) =>
          atualizarCapacidadeSemanal(id, { horas: HORAS_PRESET_DIAS_UTEIS }),
        ),
      ])
    })
  }

  async function handleCapacidadeSoHoje(horas: number) {
    await salvarCapacidadeInicialEGerar(() => gravarOverrideHoje(dataHojeIso(), horas))
  }

  function fecharCapacidadeInicial() {
    if (gravandoCapacidadeInicial.current) {
      return
    }
    setCapacidadeInicialAberta(false)
    setErroCapacidadeInicial(null)
  }

  async function handleSalvarCapacidadeHoje(horas: number) {
    const data = dataHojeIso()
    setSalvandoCapacidadeHoje(true)
    try {
      await gravarOverrideHoje(data, horas)
      const atual = novaRequisicao()
      const [resolvidas, planoAtualizado] = await Promise.all([
        consultarCapacidadeResolvida({ dataDe: data, dataAte: data }),
        buscarPlano({ data }),
      ])
      if (atual()) {
        setCapacidade(capacidadeDoDia(resolvidas, data))
        setPlano(planoAtualizado)
        void carregarDatasProposta(planoAtualizado)
      }
      setAjustarCapacidadeAberto(false)
      setCtaGerarAposCapacidade(!planoAtualizado?.propostaPendente)
    } catch (error) {
      erroComRetry(
        mensagemErro(error, 'Não foi possível ajustar a capacidade de hoje.'),
        () => void handleSalvarCapacidadeHoje(horas),
      )
    } finally {
      setSalvandoCapacidadeHoje(false)
    }
  }

  return {
    ajustarCapacidadeAberto,
    setAjustarCapacidadeAberto,
    salvandoCapacidadeHoje,
    capacidadeInicialAberta,
    salvandoCapacidadeInicial,
    erroCapacidadeInicial,
    faltaCapacidade,
    abrirCapacidadeInicial,
    handleUsarDiasUteis,
    handleCapacidadeSoHoje,
    fecharCapacidadeInicial,
    handleSalvarCapacidadeHoje,
  }
}
