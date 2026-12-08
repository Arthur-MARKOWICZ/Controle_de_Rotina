import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useLocation, useNavigate, useOutletContext, useParams } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { useSessaoAtiva } from '../execucao/SessaoAtivaContext'
import { Drawer } from '../feedback/Drawer'
import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import { useToast } from '../feedback/ToastProvider'
import type { ObjetivoResumo } from '../objetivo/api/objetivoApi'
import type { TagResumo } from '../tag/api/tagApi'
import {
  atualizarHabito,
  buscarHabito,
  criarHabito,
  excluirHabito,
  pausarHabito,
  reativarHabito,
  restaurarHabito,
  type HabitoResponse,
} from './api/habitoApi'
import { HabitoCampos } from './HabitoCampos'
import { HabitoHistoricoSecao } from './HabitoHistoricoSecao'
import { HabitoMetricaHistoricoSecao } from './HabitoMetricaHistoricoSecao'
import {
  formularioAlterado,
  HABITO_FORM_VAZIO,
  lembretesParaEnvio,
  errosEmOrdem,
  validarHabitoForm,
  type HabitoFormErros,
  type HabitoFormValues,
} from './validation/habitoForm'

export type HabitosOutletContext = {
  aoAtualizar: (habito: HabitoResponse) => void
  aoCriar: (habito: HabitoResponse) => void
}

/** `location.state` aceito pelas rotas do drawer. */
export type HabitoDrawerState = {
  /** Aberto a partir da lista: fechar volta no histórico em vez de empilhar `/habitos`. */
  daLista?: boolean
}

const FORM_ID = 'habito-drawer-form'

/** Foca o controle e o traz para o meio da área rolável. */
function focarControle(idControle: string) {
  const el = document.getElementById(idControle)
  // Campo dentro de <details> recolhido não é focável: abre antes.
  const secao = el?.closest('details')
  if (secao) {
    secao.open = true
  }
  el?.focus()
  el?.scrollIntoView?.({ block: 'center' })
}

function valoresDoHabito(habito: HabitoResponse): HabitoFormValues {
  return {
    tipo: habito.tipo ?? 'TEMPO',
    unidade: habito.unidade ?? '',
    metaDiaria: habito.metaDiaria ?? '',
    titulo: habito.titulo,
    descricao: habito.descricao ?? '',
    duracaoMinutos: habito.duracaoMinutos ?? '',
    diasSemana: [...habito.diasSemana],
    horarioPreferencial: habito.horarioPreferencial
      ? habito.horarioPreferencial.slice(0, 5)
      : '',
    lembretesMinutosAntes: [...(habito.lembretesMinutosAntes ?? [])],
  }
}

function mensagemErro(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

function objetivosDoHabito(habito: HabitoResponse): { ids: string[]; objetivos: ObjetivoResumo[] } {
  const objetivos = habito.objetivos ?? []
  return { ids: objetivos.map((objetivo) => objetivo.id), objetivos }
}

function tagsDoHabito(habito: HabitoResponse): { ids: string[]; tags: TagResumo[] } {
  const tags = habito.tags ?? []
  return { ids: tags.map((tag) => tag.id), tags }
}

export function HabitoDrawer() {
  const { id } = useParams<{ id: string }>()
  const modo: 'criar' | 'editar' = id ? 'editar' : 'criar'
  const navigate = useNavigate()
  const location = useLocation()
  const estado = (location.state ?? {}) as HabitoDrawerState
  const { aoAtualizar, aoCriar } = useOutletContext<HabitosOutletContext>()
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()
  const { sessao } = useSessaoAtiva()

  const [inicial, setInicial] = useState<HabitoFormValues>(HABITO_FORM_VAZIO)
  const [values, setValues] = useState<HabitoFormValues>(HABITO_FORM_VAZIO)
  const [tagIds, setTagIds] = useState<string[]>([])
  const [tagsSelecionadas, setTagsSelecionadas] = useState<TagResumo[]>([])
  const [tagIdsInicial, setTagIdsInicial] = useState<string[]>([])
  const [objetivoIds, setObjetivoIds] = useState<string[]>([])
  const [objetivosSelecionados, setObjetivosSelecionados] = useState<ObjetivoResumo[]>([])
  const [objetivoIdsInicial, setObjetivoIdsInicial] = useState<string[]>([])
  const [habito, setHabito] = useState<HabitoResponse | null>(null)
  const [carregando, setCarregando] = useState(modo === 'editar')
  const [enviando, setEnviando] = useState(false)
  const [excluindo, setExcluindo] = useState(false)
  const [restaurando, setRestaurando] = useState(false)
  const [acaoEstado, setAcaoEstado] = useState<'pausando' | 'reativando' | null>(null)
  const [erro, setErro] = useState<string | null>(null)
  const [errosCampo, setErrosCampo] = useState<HabitoFormErros>({})
  const [resumoAberto, setResumoAberto] = useState(false)
  const [aberto, setAberto] = useState(true)
  const [confirmandoSaida, setConfirmandoSaida] = useState(false)

  const deletada = habito?.deletada ?? false
  const alterado = formularioAlterado(
    { values: inicial, tagIds: tagIdsInicial, objetivoIds: objetivoIdsInicial },
    { values, tagIds, objetivoIds },
  )

  const voltarParaLista = useCallback(() => {
    if (estado.daLista) {
      navigate(-1)
      return
    }
    navigate({ pathname: '/habitos', search: location.search }, { replace: true })
  }, [estado.daLista, location.search, navigate])

  useEffect(() => {
    if (modo !== 'editar' || !id) {
      return
    }
    const habitoId = id
    let ativo = true
    async function carregar() {
      setCarregando(true)
      setErro(null)
      try {
        const data = await buscarHabito(habitoId)
        if (!ativo) {
          return
        }
        const form = valoresDoHabito(data)
        setHabito(data)
        const ids = data.tags?.map((tag) => tag.id) ?? []
        setInicial(form)
        setValues(form)
        setTagIds(ids)
        setTagIdsInicial(ids)
        setTagsSelecionadas(data.tags ?? [])
        const vinculos = objetivosDoHabito(data)
        setObjetivoIds(vinculos.ids)
        setObjetivoIdsInicial(vinculos.ids)
        setObjetivosSelecionados(vinculos.objetivos)
      } catch (error) {
        if (ativo) {
          setErro(mensagemErro(error, 'Não foi possível carregar o hábito.'))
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

  function pedirFechar() {
    if (!aberto || confirmandoSaida || enviando) {
      return
    }
    if (alterado && !deletada) {
      setConfirmandoSaida(true)
      return
    }
    setAberto(false)
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setErro(null)

    const validacao = validarHabitoForm(values)
    const lista = errosEmOrdem(validacao)
    setErrosCampo(validacao)
    if (lista.length > 0) {
      focarControle(lista[0].idControle)
      return
    }

    const descricao = values.descricao.trim()
    const horario = values.horarioPreferencial.trim() || null
    const metrica = values.tipo === 'METRICA'
    const base = {
      titulo: values.titulo.trim(),
      descricao: descricao || null,
      diasSemana: values.diasSemana,
      horarioPreferencial: horario,
      lembretesMinutosAntes: lembretesParaEnvio(values),
      tagIds,
      objetivoIds,
    }
    const campos = metrica
      ? { unidade: values.unidade.trim(), metaDiaria: values.metaDiaria as number }
      : { duracaoMinutos: values.duracaoMinutos as number }
    const bodyCriar = { ...base, tipo: values.tipo, ...campos }
    const bodyAtualizar = { ...base, ...campos }

    setEnviando(true)
    try {
      if (modo === 'criar') {
        const criado = await criarHabito(bodyCriar)
        // Captura o search agora: ao clicar em "Abrir" o drawer já foi desmontado.
        const search = location.search
        toast.success('Hábito criado', {
          action: {
            label: 'Abrir',
            onClick: () => navigate({ pathname: `/habitos/${criado.id}`, search }),
          },
        })
        aoCriar(criado)
        setAberto(false)
        return
      }
      if (!id) {
        return
      }
      const atualizado = await atualizarHabito(id, bodyAtualizar)
      toast.success('Hábito atualizado')
      aoAtualizar(atualizado)
      const form = valoresDoHabito(atualizado)
      setHabito(atualizado)
      const { ids, tags } = tagsDoHabito(atualizado)
      setInicial(form)
      setValues(form)
      setTagIds(ids)
      setTagIdsInicial(ids)
      setTagsSelecionadas(tags)
      const vinculos = objetivosDoHabito(atualizado)
      setObjetivoIds(vinculos.ids)
      setObjetivoIdsInicial(vinculos.ids)
      setObjetivosSelecionados(vinculos.objetivos)
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível salvar o hábito. Tente novamente.'))
    } finally {
      setEnviando(false)
    }
  }

  async function handleExcluir() {
    if (!id || !habito || deletada) {
      return
    }
    const confirmado = await confirm({
      title: 'Excluir hábito?',
      message: `“${habito.titulo}” deixará de entrar no plano. Você pode restaurá-lo depois.`,
      confirmLabel: 'Excluir',
    })
    if (!confirmado) {
      return
    }
    setExcluindo(true)
    setErro(null)
    try {
      await excluirHabito(id)
      toast.success('Hábito excluído')
      aoAtualizar({ ...habito, deletada: true, deletedAt: new Date().toISOString() })
      setAberto(false)
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível excluir o hábito.'))
    } finally {
      setExcluindo(false)
    }
  }

  // Só troca `habito`: values/inicial/tags seguem intactos, então o dirty-check e o digitado se mantêm.
  async function handleEstado(acao: 'pausando' | 'reativando') {
    if (!id || acaoEstado) {
      return
    }
    setAcaoEstado(acao)
    setErro(null)
    try {
      const atualizado = await (acao === 'pausando' ? pausarHabito(id) : reativarHabito(id))
      toast.success(acao === 'pausando' ? 'Hábito pausado' : 'Hábito reativado')
      aoAtualizar(atualizado)
      setHabito(atualizado)
    } catch (error) {
      setErro(
        mensagemErro(
          error,
          acao === 'pausando'
            ? 'Não foi possível pausar o hábito.'
            : 'Não foi possível reativar o hábito.',
        ),
      )
    } finally {
      setAcaoEstado(null)
    }
  }

  async function handleRestaurar() {
    if (!id) {
      return
    }
    setRestaurando(true)
    setErro(null)
    try {
      const restaurado = await restaurarHabito(id)
      toast.success('Hábito restaurado')
      aoAtualizar(restaurado)
      const form = valoresDoHabito(restaurado)
      setHabito(restaurado)
      const { ids, tags } = tagsDoHabito(restaurado)
      setInicial(form)
      setValues(form)
      setTagIds(ids)
      setTagIdsInicial(ids)
      setTagsSelecionadas(tags)
      const vinculos = objetivosDoHabito(restaurado)
      setObjetivoIds(vinculos.ids)
      setObjetivoIdsInicial(vinculos.ids)
      setObjetivosSelecionados(vinculos.objetivos)
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível restaurar o hábito.'))
    } finally {
      setRestaurando(false)
    }
  }

  const listaErros = errosEmOrdem(errosCampo)
  const rotuloStatus = deletada ? 'Excluído' : habito?.status === 'PAUSADO' ? 'Pausado' : 'Ativo'
  const sessaoDoHabito = sessao?.habitoId === id

  const tituloDrawer =
    modo === 'criar' ? 'Novo hábito' : deletada ? 'Hábito excluído' : 'Editar hábito'

  const rodape = confirmandoSaida ? (
    <>
      <span className="habito-rodape__aviso" role="alert">
        Descartar?
      </span>
      <button
        type="button"
        className="btn btn--secondary"
        autoFocus
        onClick={() => setConfirmandoSaida(false)}
      >
        Continuar editando
      </button>
      <button type="button" className="btn btn--danger" onClick={() => setAberto(false)}>
        Descartar
      </button>
    </>
  ) : (
    <>
      {alterado && !deletada ? (
        <span className="habito-rodape__aviso" role="status">
          ● Alterações não salvas
        </span>
      ) : null}
      <button type="button" className="btn btn--secondary" onClick={pedirFechar}>
        {modo === 'criar' ? 'Cancelar' : 'Fechar'}
      </button>
      {modo === 'editar' && deletada ? (
        <button
          type="button"
          className="btn btn--primary"
          disabled={restaurando}
          aria-busy={restaurando}
          onClick={() => void handleRestaurar()}
        >
          {restaurando ? 'Restaurando…' : 'Restaurar'}
        </button>
      ) : (
        <button
          type="submit"
          form={FORM_ID}
          className="btn btn--primary"
          disabled={enviando || carregando || deletada || (modo === 'editar' && !alterado)}
          aria-busy={enviando}
        >
          {enviando ? 'Salvando…' : modo === 'criar' ? 'Criar hábito' : 'Salvar'}
        </button>
      )}
    </>
  )

  return (
    <>
      <Drawer
        open={aberto}
        title={tituloDrawer}
        headerEnd={
          modo === 'editar' && habito ? (
            <span
              className={`badge ${deletada ? 'status-deletada' : ''}`}
              data-testid="habito-status-badge"
            >
              {rotuloStatus}
            </span>
          ) : null
        }
        onClose={pedirFechar}
        onExited={voltarParaLista}
        footer={rodape}
      >
        {modo === 'criar' ? (
          <p className="tarefa-drawer__subtitulo">
            O hábito inicia ativo e entra no plano nos dias escolhidos.
          </p>
        ) : null}
        {carregando ? <p className="plano-dia-meta">Carregando…</p> : null}
        {!carregando ? (
          <form
            id={FORM_ID}
            className="habito-form"
            onSubmit={(e) => void handleSubmit(e)}
            noValidate
          >
            {listaErros.length > 0 ? (
              <div
                className={resumoAberto ? 'habito-resumo habito-resumo--aberto' : 'habito-resumo'}
                role="alert"
              >
                <div className="habito-resumo__topo">
                  <strong>
                    {listaErros.length === 1
                      ? '1 campo precisa de atenção'
                      : `${listaErros.length} campos precisam de atenção`}
                  </strong>
                  <button
                    type="button"
                    className="btn btn--ghost btn--sm habito-resumo__ver"
                    aria-expanded={resumoAberto}
                    onClick={() => setResumoAberto((v) => !v)}
                  >
                    {resumoAberto ? 'Ocultar' : 'Ver'}
                  </button>
                </div>
                <ul>
                  {listaErros.map((e) => (
                    <li key={e.campo}>
                      <button
                        type="button"
                        className="habito-resumo__item"
                        onClick={() => focarControle(e.idControle)}
                      >
                        {e.rotulo}
                      </button>
                    </li>
                  ))}
                </ul>
              </div>
            ) : null}
            <HabitoCampos
              erros={errosCampo}
              onErroLimpo={(campo) =>
                setErrosCampo((atuais) => {
                  const { [campo]: _removido, ...resto } = atuais
                  return resto
                })
              }
              values={values}
              onChange={setValues}
              desabilitado={deletada}
              tipoFixo={modo === 'editar'}
              tagIds={tagIds}
              tagsSelecionadas={tagsSelecionadas}
              onTagsChange={(ids, tags) => {
                setTagIds(ids)
                setTagsSelecionadas(tags)
              }}
              objetivoIds={objetivoIds}
              objetivosSelecionados={objetivosSelecionados}
              onObjetivosChange={(ids, objetivos) => {
                setObjetivoIds(ids)
                setObjetivosSelecionados(objetivos)
              }}
            />
            {erro ? <InlineAlert>{erro}</InlineAlert> : null}
            {modo === 'editar' && habito && !deletada ? (
              <>
                <section className="habito-estado" aria-labelledby="habito-estado-titulo">
                  <h3 id="habito-estado-titulo" className="habito-estado__titulo">
                    Estado
                  </h3>
                  <div className="habito-estado__linha">
                    <p className="habito-estado__sequencia">
                      Sequência <b>{habito.streakAtual}</b> · Melhor <b>{habito.melhorStreak}</b>
                    </p>
                    {habito.status === 'PAUSADO' ? (
                      <button
                        type="button"
                        className="btn btn--secondary btn--sm"
                        disabled={acaoEstado !== null}
                        aria-busy={acaoEstado === 'reativando'}
                        onClick={() => void handleEstado('reativando')}
                      >
                        {acaoEstado === 'reativando' ? 'Reativando…' : 'Reativar'}
                      </button>
                    ) : (
                      <button
                        type="button"
                        className="btn btn--secondary btn--sm"
                        disabled={acaoEstado !== null || sessaoDoHabito}
                        aria-busy={acaoEstado === 'pausando'}
                        aria-describedby={sessaoDoHabito ? 'habito-pausar-dica' : undefined}
                        onClick={() => void handleEstado('pausando')}
                      >
                        {acaoEstado === 'pausando' ? 'Pausando…' : 'Pausar'}
                      </button>
                    )}
                  </div>
                  {sessaoDoHabito && habito.status !== 'PAUSADO' ? (
                    <p id="habito-pausar-dica" className="habito-estado__dica">
                      Finalize a sessão para pausar
                    </p>
                  ) : null}
                </section>
                <section className="habito-zona-risco" aria-labelledby="habito-zona-risco-titulo">
                  <div className="habito-zona-risco__linha">
                    <div>
                      <h3 id="habito-zona-risco-titulo" className="habito-zona-risco__titulo">
                        Zona de risco
                      </h3>
                      <p className="habito-zona-risco__texto">Excluir tira o hábito do plano.</p>
                    </div>
                    <button
                      type="button"
                      className="btn btn--secondary btn--sm habito-zona-risco__botao"
                      disabled={excluindo}
                      aria-busy={excluindo}
                      onClick={() => void handleExcluir()}
                    >
                      {excluindo ? 'Excluindo…' : 'Excluir hábito'}
                    </button>
                  </div>
                </section>
              </>
            ) : null}
          </form>
        ) : null}
        {modo === 'editar' && id ? (
          values.tipo === 'METRICA' ? (
            <HabitoMetricaHistoricoSecao habitoId={id} unidade={habito?.unidade} />
          ) : (
            <HabitoHistoricoSecao habitoId={id} />
          )
        ) : null}
      </Drawer>
      {confirmDialog}
    </>
  )
}
