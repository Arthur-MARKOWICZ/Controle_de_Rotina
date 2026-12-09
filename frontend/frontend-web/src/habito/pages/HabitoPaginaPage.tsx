import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import { useSessaoAtiva } from '../../execucao/SessaoAtivaContext'
import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { useConfirmDialog } from '../../feedback/useConfirmDialog'
import { useToast } from '../../feedback/ToastProvider'
import type { ObjetivoResumo } from '../../objetivo/api/objetivoApi'
import type { TagResumo } from '../../tag/api/tagApi'
import {
  atualizarHabito,
  buscarHabito,
  excluirHabito,
  pausarHabito,
  reativarHabito,
  restaurarHabito,
  type AtualizarHabitoRequest,
  type HabitoResponse,
} from '../api/habitoApi'
import { focarControle } from '../focarControle'
import { HabitoCampos, type SecaoHabito } from '../HabitoCampos'
import { HabitoHistoricoSecao } from '../HabitoHistoricoSecao'
import { HabitoMetricaHistoricoSecao } from '../HabitoMetricaHistoricoSecao'
import { resumoAgenda, resumoComoMedir, resumoLembretes } from '../habitoResumo'
import {
  errosEmOrdem,
  formularioAlterado,
  HABITO_FORM_VAZIO,
  lembretesParaEnvio,
  validarHabitoForm,
  type HabitoFormErros,
  type HabitoFormValues,
} from '../validation/habitoForm'

const SECOES: { id: SecaoHabito; nome: string; salvar: string; campos: (keyof HabitoFormErros)[] }[] = [
  {
    id: 'medir',
    nome: 'Como medir',
    salvar: 'Salvar como medir',
    campos: ['titulo', 'unidade', 'metaDiaria', 'duracaoMinutos'],
  },
  { id: 'agenda', nome: 'Agenda', salvar: 'Salvar agenda', campos: ['diasSemana', 'horarioPreferencial'] },
  { id: 'lembretes', nome: 'Lembretes', salvar: 'Salvar lembretes', campos: [] },
  { id: 'descricao', nome: 'Descrição', salvar: 'Salvar descrição', campos: ['descricao'] },
]

function valoresDoHabito(habito: HabitoResponse): HabitoFormValues {
  return {
    tipo: habito.tipo ?? 'TEMPO',
    unidade: habito.unidade ?? '',
    metaDiaria: habito.metaDiaria ?? '',
    titulo: habito.titulo,
    descricao: habito.descricao ?? '',
    duracaoMinutos: habito.duracaoMinutos ?? '',
    diasSemana: [...habito.diasSemana],
    horarioPreferencial: habito.horarioPreferencial ? habito.horarioPreferencial.slice(0, 5) : '',
    lembretesMinutosAntes: [...(habito.lembretesMinutosAntes ?? [])],
  }
}

function mensagemErro(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

function corpoDaSecao(secao: SecaoHabito, v: HabitoFormValues, tagIds: string[], objetivoIds: string[]) {
  const corpo: AtualizarHabitoRequest = {}
  if (secao === 'medir') {
    corpo.titulo = v.titulo.trim()
    if (v.tipo === 'METRICA') {
      corpo.unidade = v.unidade.trim()
      corpo.metaDiaria = v.metaDiaria as number
    } else {
      corpo.duracaoMinutos = v.duracaoMinutos as number
    }
  } else if (secao === 'agenda') {
    corpo.diasSemana = v.diasSemana
    corpo.horarioPreferencial = v.horarioPreferencial.trim() || null
    // Limpar o horário zera os lembretes no formulário; o servidor precisa saber.
    corpo.lembretesMinutosAntes = lembretesParaEnvio(v)
  } else if (secao === 'lembretes') {
    corpo.lembretesMinutosAntes = lembretesParaEnvio(v)
  } else {
    corpo.descricao = v.descricao.trim() || null
    corpo.tagIds = tagIds
    corpo.objetivoIds = objetivoIds
  }
  return corpo
}

/** Página do hábito (`/habitos/:id`): leitura por padrão, edição e salvamento por seção. A criação fica no drawer. */
export function HabitoPaginaPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()
  const { sessao } = useSessaoAtiva()

  const [habito, setHabito] = useState<HabitoResponse | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erroPagina, setErroPagina] = useState<{ mensagem: string; naoEncontrado: boolean } | null>(null)
  const [values, setValues] = useState<HabitoFormValues>(HABITO_FORM_VAZIO)
  const [tagIds, setTagIds] = useState<string[]>([])
  const [tagsSelecionadas, setTagsSelecionadas] = useState<TagResumo[]>([])
  const [objetivoIds, setObjetivoIds] = useState<string[]>([])
  const [objetivosSelecionados, setObjetivosSelecionados] = useState<ObjetivoResumo[]>([])
  const [editando, setEditando] = useState<SecaoHabito | null>(null)
  const [trocaPara, setTrocaPara] = useState<SecaoHabito | null>(null)
  const [confirmandoSaida, setConfirmandoSaida] = useState(false)
  const [errosCampo, setErrosCampo] = useState<HabitoFormErros>({})
  const [erroSecao, setErroSecao] = useState<string | null>(null)
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [enviando, setEnviando] = useState(false)
  const [acaoEstado, setAcaoEstado] = useState<'pausando' | 'reativando' | null>(null)
  const [excluindo, setExcluindo] = useState(false)
  const [restaurando, setRestaurando] = useState(false)
  const [tentativa, setTentativa] = useState(0)
  const secaoRef = useRef<HTMLFormElement>(null)

  const aplicarHabito = useCallback((data: HabitoResponse) => {
    setHabito(data)
    setValues(valoresDoHabito(data))
    const tags = data.tags ?? []
    const objetivos = data.objetivos ?? []
    setTagIds(tags.map((t) => t.id))
    setTagsSelecionadas(tags)
    setObjetivoIds(objetivos.map((o) => o.id))
    setObjetivosSelecionados(objetivos)
  }, [])

  useEffect(() => {
    if (!id) {
      return
    }
    let ativo = true
    setCarregando(true)
    setErroPagina(null)
    buscarHabito(id)
      .then((data) => {
        if (ativo) {
          aplicarHabito(data)
        }
      })
      .catch((error: unknown) => {
        if (ativo) {
          setHabito(null)
          setErroPagina({
            mensagem: mensagemErro(error, 'Não foi possível carregar o hábito.'),
            naoEncontrado: error instanceof ApiError && error.status === 404,
          })
        }
      })
      .finally(() => {
        if (ativo) {
          setCarregando(false)
        }
      })
    return () => {
      ativo = false
    }
  }, [id, tentativa, aplicarHabito])

  const deletada = habito?.deletada ?? false
  const alterado = habito
    ? formularioAlterado(
        {
          values: valoresDoHabito(habito),
          tagIds: (habito.tags ?? []).map((t) => t.id),
          objetivoIds: (habito.objetivos ?? []).map((o) => o.id),
        },
        { values, tagIds, objetivoIds },
      )
    : false
  const pendente = editando !== null && alterado

  // Aviso nativo ao fechar a aba com seção alterada.
  useEffect(() => {
    if (!pendente) {
      return
    }
    const aviso = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', aviso)
    return () => window.removeEventListener('beforeunload', aviso)
  }, [pendente])

  // Ao abrir uma seção, leva o foco ao primeiro controle dela.
  useEffect(() => {
    if (editando) {
      secaoRef.current?.querySelector<HTMLElement>('input:not([disabled]), textarea, button')?.focus()
    }
  }, [editando])

  function descartarEdicao() {
    if (habito) {
      aplicarHabito(habito)
    }
    setErrosCampo({})
    setErroSecao(null)
    setEditando(null)
    setTrocaPara(null)
  }

  function abrirSecao(secao: SecaoHabito) {
    if (enviando) {
      return
    }
    if (editando && editando !== secao && alterado) {
      setTrocaPara(secao)
      return
    }
    descartarEdicao()
    setEditando(secao)
  }

  function trocarDescartando() {
    const destino = trocaPara
    descartarEdicao()
    setEditando(destino)
  }

  function voltar() {
    if (pendente) {
      setConfirmandoSaida(true)
      return
    }
    irParaLista()
  }

  function irParaLista() {
    navigate({ pathname: '/habitos', search: location.search })
  }

  async function salvarSecao(event: FormEvent) {
    event.preventDefault()
    if (!id || !editando) {
      return
    }
    setErroSecao(null)
    const campos = SECOES.find((s) => s.id === editando)?.campos ?? []
    const todos = validarHabitoForm(values)
    const validacao = Object.fromEntries(
      Object.entries(todos).filter(([campo]) => campos.includes(campo as keyof HabitoFormErros)),
    ) as HabitoFormErros
    const lista = errosEmOrdem(validacao)
    setErrosCampo(validacao)
    if (lista.length > 0) {
      focarControle(lista[0].idControle)
      return
    }
    setEnviando(true)
    try {
      const atualizado = await atualizarHabito(id, corpoDaSecao(editando, values, tagIds, objetivoIds))
      toast.success('Hábito atualizado')
      aplicarHabito(atualizado)
      setEditando(null)
    } catch (error) {
      setErroSecao(mensagemErro(error, 'Não foi possível salvar o hábito.'))
    } finally {
      setEnviando(false)
    }
  }

  // Só troca `habito`: o digitado na seção em edição fica intacto.
  async function alterarEstado(acao: 'pausando' | 'reativando') {
    if (!id || acaoEstado) {
      return
    }
    setAcaoEstado(acao)
    setErroAcao(null)
    try {
      const atualizado = await (acao === 'pausando' ? pausarHabito(id) : reativarHabito(id))
      toast.success(acao === 'pausando' ? 'Hábito pausado' : 'Hábito reativado')
      setHabito(atualizado)
    } catch (error) {
      setErroAcao(
        mensagemErro(
          error,
          acao === 'pausando' ? 'Não foi possível pausar o hábito.' : 'Não foi possível reativar o hábito.',
        ),
      )
    } finally {
      setAcaoEstado(null)
    }
  }

  async function excluir() {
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
    setErroAcao(null)
    try {
      await excluirHabito(id)
      toast.success('Hábito excluído')
      navigate({ pathname: '/habitos', search: location.search }, { replace: true })
    } catch (error) {
      setErroAcao(mensagemErro(error, 'Não foi possível excluir o hábito.'))
      setExcluindo(false)
    }
  }

  async function restaurar() {
    if (!id) {
      return
    }
    setRestaurando(true)
    setErroAcao(null)
    try {
      aplicarHabito(await restaurarHabito(id))
      toast.success('Hábito restaurado')
    } catch (error) {
      setErroAcao(mensagemErro(error, 'Não foi possível restaurar o hábito.'))
    } finally {
      setRestaurando(false)
    }
  }

  const botaoVoltar = (
    <button type="button" className="btn btn--ghost btn--sm habito-pagina__voltar" onClick={voltar}>
      ← Hábitos
    </button>
  )

  if (carregando) {
    return (
      <main className="habito-pagina">
        {botaoVoltar}
        <Skeleton variant="tarefas-lista" />
      </main>
    )
  }

  if (!habito) {
    return (
      <main className="habito-pagina">
        {botaoVoltar}
        <div className="habitos-empty" role="status">
          <p>{erroPagina?.naoEncontrado ? 'Hábito não encontrado' : erroPagina?.mensagem}</p>
          {erroPagina?.naoEncontrado ? null : (
            <button type="button" className="btn btn--secondary" onClick={() => setTentativa((n) => n + 1)}>
              Tentar de novo
            </button>
          )}
        </div>
      </main>
    )
  }

  const rotuloStatus = deletada ? 'Excluído' : habito.status === 'PAUSADO' ? 'Pausado' : 'Ativo'
  const sessaoDoHabito = sessao?.habitoId === id
  const pausado = habito.status === 'PAUSADO'
  const metrica = habito.tipo === 'METRICA'
  const secaoEmEdicao = SECOES.find((s) => s.id === editando)
  const listaErros = errosEmOrdem(errosCampo)

  function resumoDaSecao(secao: SecaoHabito) {
    if (!habito) {
      return null
    }
    if (secao === 'medir') {
      return <p>{resumoComoMedir(habito)}</p>
    }
    if (secao === 'agenda') {
      return <p>{resumoAgenda(habito)}</p>
    }
    if (secao === 'lembretes') {
      return <p>{resumoLembretes(habito)}</p>
    }
    const tags = (habito.tags ?? []).map((t) => t.nome)
    const objetivos = (habito.objetivos ?? []).map((o) => o.titulo)
    return (
      <>
        <p>{habito.descricao ?? 'Sem descrição'}</p>
        {tags.length > 0 ? <p className="field-hint">Tags: {tags.join(', ')}</p> : null}
        {objetivos.length > 0 ? <p className="field-hint">Objetivos: {objetivos.join(', ')}</p> : null}
      </>
    )
  }

  return (
    <main className="habito-pagina">
      {confirmDialog}
      {botaoVoltar}
      {confirmandoSaida ? (
        <div className="habito-pagina__aviso" role="alert">
          <span>Descartar?</span>
          <button type="button" className="btn btn--secondary btn--sm" autoFocus onClick={() => setConfirmandoSaida(false)}>
            Continuar editando
          </button>
          <button type="button" className="btn btn--danger btn--sm" onClick={irParaLista}>
            Descartar
          </button>
        </div>
      ) : null}

      <header className="habito-pagina__cabecalho">
        <div>
          <h1 className="page-header__titulo">{habito.titulo}</h1>
          <span className={`badge ${deletada ? 'status-deletada' : ''}`} data-testid="habito-status-badge">
            {rotuloStatus}
          </span>
          <p className="habito-estado__sequencia">
            Sequência <b>{habito.streakAtual}</b> · Melhor <b>{habito.melhorStreak}</b>
          </p>
        </div>
        <div className="habito-pagina__acoes">
          {deletada ? (
            <button
              type="button"
              className="btn btn--primary"
              disabled={restaurando}
              aria-busy={restaurando}
              onClick={() => void restaurar()}
            >
              {restaurando ? 'Restaurando…' : 'Restaurar'}
            </button>
          ) : pausado ? (
            <button
              type="button"
              className="btn btn--secondary"
              disabled={acaoEstado !== null}
              aria-busy={acaoEstado === 'reativando'}
              onClick={() => void alterarEstado('reativando')}
            >
              {acaoEstado === 'reativando' ? 'Reativando…' : 'Reativar'}
            </button>
          ) : (
            <button
              type="button"
              className="btn btn--secondary"
              disabled={acaoEstado !== null || sessaoDoHabito}
              aria-busy={acaoEstado === 'pausando'}
              aria-describedby={sessaoDoHabito ? 'habito-pausar-dica' : undefined}
              onClick={() => void alterarEstado('pausando')}
            >
              {acaoEstado === 'pausando' ? 'Pausando…' : 'Pausar'}
            </button>
          )}
          {sessaoDoHabito && !pausado && !deletada ? (
            <p id="habito-pausar-dica" className="habito-estado__dica">
              Finalize a sessão para pausar
            </p>
          ) : null}
        </div>
      </header>

      {erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}

      {SECOES.map((secao) => {
        const aberta = editando === secao.id
        return (
          <section key={secao.id} className="habito-pagina__secao" aria-labelledby={`habito-secao-${secao.id}`}>
            <div className="habito-pagina__secao-topo">
              <h2 id={`habito-secao-${secao.id}`} className="habito-estado__titulo">
                {secao.nome}
              </h2>
              {!aberta && !deletada ? (
                <button
                  type="button"
                  className="btn btn--ghost btn--sm"
                  aria-label={`Editar ${secao.nome.toLowerCase()}`}
                  onClick={() => abrirSecao(secao.id)}
                >
                  Editar
                </button>
              ) : null}
            </div>
            {aberta ? (
              <form ref={secaoRef} className="habito-form" noValidate onSubmit={(e) => void salvarSecao(e)}>
                {listaErros.length > 0 ? (
                  <div className="habito-resumo habito-resumo--aberto" role="alert">
                    <strong>
                      {listaErros.length === 1
                        ? '1 campo precisa de atenção'
                        : `${listaErros.length} campos precisam de atenção`}
                    </strong>
                  </div>
                ) : null}
                <HabitoCampos
                  secao={secao.id}
                  tipoFixo
                  erros={errosCampo}
                  onErroLimpo={(campo) =>
                    setErrosCampo((atuais) => {
                      const { [campo]: _removido, ...resto } = atuais
                      return resto
                    })
                  }
                  values={values}
                  onChange={setValues}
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
                {erroSecao ? <InlineAlert>{erroSecao}</InlineAlert> : null}
                {trocaPara ? (
                  <div className="habito-pagina__aviso" role="alert">
                    <span>
                      Salve ou descarte as alterações de {secaoEmEdicao?.nome} antes de editar{' '}
                      {SECOES.find((s) => s.id === trocaPara)?.nome}.
                    </span>
                    <button type="button" className="btn btn--secondary btn--sm" onClick={() => setTrocaPara(null)}>
                      Continuar editando
                    </button>
                    <button type="button" className="btn btn--danger btn--sm" onClick={trocarDescartando}>
                      Descartar alterações
                    </button>
                  </div>
                ) : null}
                <div className="habito-pagina__botoes">
                  <button type="button" className="btn btn--secondary" disabled={enviando} onClick={descartarEdicao}>
                    Cancelar
                  </button>
                  <button type="submit" className="btn btn--primary" disabled={enviando} aria-busy={enviando}>
                    {enviando ? 'Salvando…' : secao.salvar}
                  </button>
                </div>
              </form>
            ) : (
              <div className="habito-pagina__resumo">{resumoDaSecao(secao.id)}</div>
            )}
          </section>
        )
      })}

      {metrica ? (
        <HabitoMetricaHistoricoSecao habitoId={habito.id} unidade={habito.unidade} />
      ) : (
        <HabitoHistoricoSecao habitoId={habito.id} />
      )}

      {!deletada ? (
        <section className="habito-zona-risco" aria-labelledby="habito-zona-risco-titulo">
          <div className="habito-zona-risco__linha">
            <div>
              <h2 id="habito-zona-risco-titulo" className="habito-zona-risco__titulo">
                Zona de risco
              </h2>
              <p className="habito-zona-risco__texto">Excluir tira o hábito do plano.</p>
            </div>
            <button
              type="button"
              className="btn btn--secondary btn--sm habito-zona-risco__botao"
              disabled={excluindo}
              aria-busy={excluindo}
              onClick={() => void excluir()}
            >
              {excluindo ? 'Excluindo…' : 'Excluir hábito'}
            </button>
          </div>
        </section>
      ) : null}
      <Link to={{ pathname: '/habitos/historico' }} className="btn btn--ghost btn--sm">
        Ver histórico de todos os hábitos
      </Link>
    </main>
  )
}
