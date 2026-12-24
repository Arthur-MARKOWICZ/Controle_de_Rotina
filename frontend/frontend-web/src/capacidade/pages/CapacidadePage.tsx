import {
  CaretLeftIcon,
  CaretRightIcon,
  CopySimpleIcon,
  WarningCircleIcon,
  CalendarCheckIcon,
} from '@phosphor-icons/react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { useToast } from '../../feedback/ToastProvider'
import { PageHeader } from '../../layout/PageHeader'
import { listarProjetos, type ProjetoResponse } from '../../projeto/api/projetoApi'
import { listarReservas } from '../../projeto/api/reservaProjetoApi'
import {
  excluirCapacidadeOverride,
  listarCapacidadesOverride,
  restaurarCapacidadeOverride,
  type CapacidadeOverrideResponse,
} from '../api/capacidadeOverrideApi'
import {
  consultarCapacidadeResolvida,
  type CapacidadeResolvidaResponse,
} from '../api/capacidadeResolvidaApi'
import {
  atualizarCapacidadeSemanal,
  criarCapacidadeSemanal,
  listarCapacidadesSemanais,
  type CapacidadeSemanalResponse,
  type DiaSemana,
} from '../api/capacidadeSemanalApi'
import { DiaCapacidadeCard } from '../DiaCapacidadeCard'
import { EditorJanelas } from '../EditorJanelas'
import {
  BARRA_ESCALA_MIN,
  DIAS,
  DIAS_UTEIS,
  diasAlterados,
  FIM_DE_SEMANA,
  HORAS_MAX,
  mapaOverridePorData,
  mapaPorDia,
  mapaResolvidaPorData,
  mensagemErro,
  mesclarSemanaisSalvas,
  rascunhoDeCapacidades,
  textoDiasAlterados,
  totalHoras,
  type RascunhoHoras,
} from '../rascunhoSemana'
import { ReservasDoDia } from '../ReservasDoDia'
import {
  adicionarDiasIso,
  datasDaSemana,
  formatarIntervaloSemana,
  inicioSemana,
} from '../semana'
import { useReservasSemana } from '../useReservasSemana'

export function CapacidadePage() {
  const toast = useToast()
  const [capacidades, setCapacidades] = useState<CapacidadeSemanalResponse[]>([])
  const [rascunho, setRascunho] = useState<RascunhoHoras>(() => rascunhoDeCapacidades([]))
  const [projetosAtivos, setProjetosAtivos] = useState<ProjetoResponse[]>([])
  const [carregandoPrimeira, setCarregandoPrimeira] = useState(true)
  const [recarregandoSemana, setRecarregandoSemana] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [salvando, setSalvando] = useState(false)
  const [copiando, setCopiando] = useState(false)
  const [acaoOverrideId, setAcaoOverrideId] = useState<string | null>(null)
  const [semanaInicio, setSemanaInicio] = useState(() => inicioSemana())
  const [resolvidas, setResolvidas] = useState<CapacidadeResolvidaResponse[]>([])
  const [overrides, setOverrides] = useState<CapacidadeOverrideResponse[]>([])
  const cargaSemanaId = useRef(0)
  const primeiraCargaFeita = useRef(false)
  const semana = useReservasSemana({ projetosAtivos, setErro, relerResolvidaSilencioso })
  const { carregarReservas, limparReservas, mostrarCtaProposta } = semana

  useEffect(() => {
    const id = ++cargaSemanaId.current
    const primeira = !primeiraCargaFeita.current
    let ativo = true

    async function carregar() {
      if (primeira) {
        setCarregandoPrimeira(true)
      } else {
        setRecarregandoSemana(true)
      }
      setErro(null)
      try {
        const dataAte = adicionarDiasIso(semanaInicio, 6)
        if (primeira) {
          const [semanais, resolvida, overridesLista, reservasLista, projetosPage] =
            await Promise.all([
              listarCapacidadesSemanais(),
              consultarCapacidadeResolvida({ dataDe: semanaInicio, dataAte }),
              listarCapacidadesOverride({
                dataDe: semanaInicio,
                dataAte,
              }),
              listarReservas(),
              listarProjetos({ status: 'ATIVO', page: 0, size: 100 }),
            ])
          if (!ativo || id !== cargaSemanaId.current) {
            return
          }
          setCapacidades(semanais)
          setRascunho(rascunhoDeCapacidades(semanais))
          setResolvidas(resolvida)
          setOverrides(overridesLista)
          carregarReservas(reservasLista)
          setProjetosAtivos(projetosPage.content)
          primeiraCargaFeita.current = true
        } else {
          const [resolvida, overridesLista] = await Promise.all([
            consultarCapacidadeResolvida({ dataDe: semanaInicio, dataAte }),
            listarCapacidadesOverride({
              dataDe: semanaInicio,
              dataAte,
            }),
          ])
          if (!ativo || id !== cargaSemanaId.current) {
            return
          }
          setResolvidas(resolvida)
          setOverrides(overridesLista)
        }
      } catch (error) {
        if (ativo && id === cargaSemanaId.current) {
          setErro(mensagemErro(error, 'Não foi possível carregar as capacidades.'))
          if (primeira) {
            setCapacidades([])
            setResolvidas([])
            setOverrides([])
            limparReservas()
            setProjetosAtivos([])
          }
        }
      } finally {
        if (ativo && id === cargaSemanaId.current) {
          setCarregandoPrimeira(false)
          setRecarregandoSemana(false)
        }
      }
    }

    void carregar()
    return () => {
      ativo = false
    }
  }, [semanaInicio, carregarReservas, limparReservas])

  const porDia = mapaPorDia(capacidades)
  const porDataOverride = mapaOverridePorData(overrides)
  const porDataResolvida = mapaResolvidaPorData(resolvidas)
  const datasSemana = datasDaSemana(semanaInicio)
  const alterados = diasAlterados(rascunho, porDia)
  const sujo = alterados.length > 0
  const total = totalHoras(rascunho)
  const escalaBarra = Math.max(
    BARRA_ESCALA_MIN,
    ...DIAS.map(({ valor }) => rascunho[valor]),
    ...Object.values(porDataOverride).map((o) => o.horas),
  )

  useEffect(() => {
    if (!sujo) {
      return
    }
    function onBeforeUnload(event: BeforeUnloadEvent) {
      event.preventDefault()
      event.returnValue = ''
    }
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => {
      window.removeEventListener('beforeunload', onBeforeUnload)
    }
  }, [sujo])

  function ajustarHoras(dia: DiaSemana, delta: number) {
    setRascunho((atual) => {
      const proximo = Math.min(HORAS_MAX, Math.max(0, atual[dia] + delta))
      return { ...atual, [dia]: proximo }
    })
  }

  function definirHoras(dia: DiaSemana, horas: number) {
    const proximo = Math.min(HORAS_MAX, Math.max(0, Math.round(horas)))
    setRascunho((atual) => ({ ...atual, [dia]: proximo }))
  }

  function aplicarPresetDiasUteis() {
    setRascunho((atual) => {
      const proximo = { ...atual }
      for (const dia of DIAS_UTEIS) {
        proximo[dia] = 4
      }
      for (const dia of FIM_DE_SEMANA) {
        proximo[dia] = 0
      }
      return proximo
    })
  }

  function handleDescartar() {
    setRascunho(rascunhoDeCapacidades(capacidades))
  }

  async function relerResolvidaSilencioso() {
    try {
      const dataAte = adicionarDiasIso(semanaInicio, 6)
      const resolvida = await consultarCapacidadeResolvida({
        dataDe: semanaInicio,
        dataAte,
      })
      setResolvidas(resolvida)
    } catch {
      // leitura silenciosa: toast já cobre a mutação
    }
  }

  async function handleCopiarSemanaAnterior() {
    setErro(null)
    setCopiando(true)
    try {
      const inicioAnterior = adicionarDiasIso(semanaInicio, -7)
      const fimAnterior = adicionarDiasIso(inicioAnterior, 6)
      const resolvidaAnterior = await consultarCapacidadeResolvida({
        dataDe: inicioAnterior,
        dataAte: fimAnterior,
      })
      const porData = mapaResolvidaPorData(resolvidaAnterior)
      const datas = datasDaSemana(inicioAnterior)
      setRascunho((atual) => {
        const proximo = { ...atual }
        for (const { valor } of DIAS) {
          const item = porData[datas[valor]]
          proximo[valor] = item?.horas ?? 0
        }
        return proximo
      })
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível copiar a semana anterior.'))
    } finally {
      setCopiando(false)
    }
  }

  async function handleSalvarSemana() {
    if (!sujo) {
      return
    }
    setErro(null)
    setSalvando(true)
    try {
      const respostas = await Promise.all(
        alterados.map(async (dia) => {
          const horas = rascunho[dia]
          const existente = porDia[dia]
          if (existente) {
            return [await atualizarCapacidadeSemanal(existente.id, { horas })]
          }
          return criarCapacidadeSemanal({ diaSemana: dia, horas })
        }),
      )
      const flat = respostas.flat()
      setCapacidades((atual) => mesclarSemanaisSalvas(atual, flat))
      toast.success('Capacidade salva')
      await relerResolvidaSilencioso()
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível salvar a capacidade.'))
    } finally {
      setSalvando(false)
    }
  }

  function resolvidaSemOverride(
    lista: CapacidadeResolvidaResponse[],
    data: string,
  ): CapacidadeResolvidaResponse[] {
    const dia = (Object.entries(datasSemana) as [DiaSemana, string][]).find(
      ([, iso]) => iso === data,
    )?.[0]
    const template = dia != null ? porDia[dia] : undefined
    return lista.map((item) => {
      if (item.data !== data) {
        return item
      }
      if (template != null) {
        return { ...item, horas: template.horas, origem: 'SEMANAL' as const }
      }
      return { ...item, horas: null, origem: 'VAZIO' as const }
    })
  }

  async function handleVoltarAoPadrao(override: CapacidadeOverrideResponse, label: string) {
    setErro(null)
    setAcaoOverrideId(override.id)
    const snapshotOverrides = overrides
    const snapshotResolvidas = resolvidas
    setOverrides((atual) => atual.filter((o) => o.id !== override.id))
    setResolvidas((atual) => resolvidaSemOverride(atual, override.data))
    try {
      await excluirCapacidadeOverride(override.id)
      toast.success('Exceção removida', {
        action: {
          label: 'Desfazer',
          onClick: () => {
            void restaurarCapacidadeOverride(override.id)
              .then((restaurado) => {
                setOverrides((atual) => {
                  if (atual.some((o) => o.id === restaurado.id)) {
                    return atual
                  }
                  return [...atual, restaurado]
                })
                setResolvidas((atual) =>
                  atual.map((item) =>
                    item.data === restaurado.data
                      ? {
                          ...item,
                          horas: restaurado.horas,
                          origem: 'OVERRIDE' as const,
                        }
                      : item,
                  ),
                )
                void relerResolvidaSilencioso()
              })
              .catch((error) => {
                setErro(
                  mensagemErro(error, `Não foi possível restaurar a exceção de ${label}.`),
                )
              })
          },
        },
      })
      await relerResolvidaSilencioso()
    } catch (error) {
      setOverrides(snapshotOverrides)
      setResolvidas(snapshotResolvidas)
      setErro(mensagemErro(error, `Não foi possível remover a exceção de ${label}.`))
    } finally {
      setAcaoOverrideId(null)
    }
  }

  const gradeVisivel = !carregandoPrimeira

  return (
    <main className={sujo ? 'capacidade-page capacidade-page--sujo' : 'capacidade-page'}>
      <PageHeader
        ajudaSecao="capacidade"
        title="Capacidade"
        description={
          <>
            Defina quantas horas você tem disponíveis em cada dia da semana.
            <span className="capacidade-total" aria-live="polite">
              {' '}
              · {total}h disponíveis
            </span>
          </>
        }
        actions={
          <div className="capacidade-presets">
            <button
              type="button"
              className="btn btn--secondary btn--sm"
              onClick={aplicarPresetDiasUteis}
              disabled={carregandoPrimeira || salvando}
            >
              <CalendarCheckIcon aria-hidden />
              Dias úteis 4h, fim de semana 0h
            </button>
            <button
              type="button"
              className="btn btn--secondary btn--sm"
              onClick={() => void handleCopiarSemanaAnterior()}
              disabled={carregandoPrimeira || salvando || copiando}
              aria-busy={copiando}
            >
              <CopySimpleIcon aria-hidden />
              {copiando ? 'Copiando…' : 'Copiar semana anterior'}
            </button>
          </div>
        }
      />

      <p className="capacidade-hint">
        Tempo reservado a um projeto fica separado no dia; o restante segue a prioridade geral.
      </p>

      {mostrarCtaProposta ? (
        <div className="capacidade-proposta-cta" role="status">
          <div className="capacidade-proposta-cta__corpo">
            <WarningCircleIcon className="capacidade-proposta-cta__icone" aria-hidden />
            <p>Há uma proposta de plano pendente após a mudança de reserva.</p>
          </div>
          <Link to="/plano" className="btn btn--secondary btn--sm">
            Revisar proposta
          </Link>
        </div>
      ) : null}

      <div className="capacidade-semana-nav" aria-label="Semana selecionada">
        <button
          type="button"
          className="btn btn--ghost btn--icon btn--touch"
          aria-label="Semana anterior"
          onClick={() => setSemanaInicio((atual) => adicionarDiasIso(atual, -7))}
        >
          <CaretLeftIcon aria-hidden />
        </button>
        <p className="capacidade-semana-label">{formatarIntervaloSemana(semanaInicio)}</p>
        <button
          type="button"
          className="btn btn--ghost btn--icon btn--touch"
          aria-label="Semana seguinte"
          onClick={() => setSemanaInicio((atual) => adicionarDiasIso(atual, 7))}
        >
          <CaretRightIcon aria-hidden />
        </button>
      </div>

      {erro ? <InlineAlert>{erro}</InlineAlert> : null}

      {carregandoPrimeira ? <Skeleton variant="capacidade-grade" /> : null}

      {gradeVisivel ? (
        <div
          className={
            recarregandoSemana
              ? 'capacidade-grade capacidade-grade--recarregando'
              : 'capacidade-grade'
          }
          role="list"
          aria-busy={recarregandoSemana || undefined}
        >
          {DIAS.map(({ valor, label, curto }) => {
            const dataDia = datasSemana[valor]
            return (
              <DiaCapacidadeCard
                key={valor}
                valor={valor}
                label={label}
                curto={curto}
                horas={rascunho[valor]}
                dataDia={dataDia}
                override={porDataOverride[dataDia]}
                resolvida={porDataResolvida[dataDia]}
                escalaBarra={escalaBarra}
                acaoOverrideId={acaoOverrideId}
                salvando={salvando}
                onAjustar={ajustarHoras}
                onDefinir={definirHoras}
                onVoltarAoPadrao={handleVoltarAoPadrao}
              >
                <ReservasDoDia
                  dia={valor}
                  labelLower={label.toLowerCase()}
                  horas={rascunho[valor]}
                  salvando={salvando}
                  projetosAtivos={projetosAtivos}
                  semana={semana}
                />
              </DiaCapacidadeCard>
            )
          })}
        </div>
      ) : null}

      <EditorJanelas />

      {sujo ? (
        <div className="capacidade-salvar-barra" role="status" aria-live="polite">
          <p className="capacidade-salvar-barra__texto">{textoDiasAlterados(alterados.length)}</p>
          <div className="capacidade-salvar-barra__acoes">
            <button
              type="button"
              className="btn btn--ghost"
              onClick={handleDescartar}
              disabled={salvando}
            >
              Descartar
            </button>
            <button
              type="button"
              className="btn btn--primary"
              onClick={() => void handleSalvarSemana()}
              disabled={salvando}
              aria-busy={salvando}
            >
              {salvando ? 'Salvando…' : 'Salvar semana'}
            </button>
          </div>
        </div>
      ) : null}
    </main>
  )
}
