import { CaretLeftIcon, GithubLogoIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate, useOutletContext, useParams } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import { useToast } from '../feedback/ToastProvider'
import { EsperaSection } from '../pendencia/EsperaSection'
import type { ProjetoResponse } from '../projeto/api/projetoApi'
import type { TagResumo } from '../tag/api/tagApi'
import { buscarTarefa, type TarefaResponse } from './api/tarefaApi'
import { TarefaForm } from './TarefaForm'
import { CriarIssueGithubDialog } from './CriarIssueGithubDialog'
import { AvisoIssueAutoErro, IssueGithubLink } from './IssueGithubLink'
import { TarefaNota } from './TarefaNota'
import { TarefaRodape } from './TarefaRodape'
import { TarefaSubtarefasSection } from './TarefaSubtarefasSection'
import { useTarefaAcoes } from './useTarefaAcoes'
import { FORM_ID, useTarefaFicha } from './useTarefaFicha'
import type { Prioridade } from './validation/tarefaForm'

type DrawerView = 'meta' | 'nota'

export type TarefasOutletContext = {
  projetosAtivos: ProjetoResponse[]
  /** Tarefa alterada na ficha (salvar, excluir, restaurar, desvincular). */
  aoAtualizar: (tarefa: TarefaResponse) => void
  aoCriar: (tarefa: TarefaResponse) => void
}

/** `location.state` aceito pelas rotas da ficha. */
export type TarefaDrawerState = {
  /** Aberto a partir da lista: voltar usa o histórico em vez de empilhar `/tarefas`. */
  daLista?: boolean
  /** Título pré-preenchido (ex.: vindo do quick-add). */
  titulo?: string
  /** Valores interpretados no quick-add (só em modo criar). */
  duracaoMinutos?: number
  /** Instante ISO. */
  prazo?: string
  prioridade?: Prioridade
  tags?: TagResumo[]
}

export function TarefaDrawer() {
  const { id } = useParams<{ id: string }>()
  const modo: 'criar' | 'editar' = id ? 'editar' : 'criar'
  const navigate = useNavigate()
  const location = useLocation()
  const estado = (location.state ?? {}) as TarefaDrawerState
  const { projetosAtivos, aoAtualizar, aoCriar } = useOutletContext<TarefasOutletContext>()
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()

  const [view, setView] = useState<DrawerView>('meta')
  const [criandoIssue, setCriandoIssue] = useState(false)
  const confirmandoRef = useRef(false)
  const notaTextareaRef = useRef<HTMLTextAreaElement>(null)
  const descricaoEntradaRef = useRef<HTMLButtonElement>(null)
  const focarDescricaoAoVoltarRef = useRef(false)

  const voltarAoMeta = useCallback(() => {
    focarDescricaoAoVoltarRef.current = true
    setView('meta')
  }, [])

  const fecharCriarIssue = useCallback(() => setCriandoIssue(false), [])

  /** Só troca a tarefa exibida: edições ainda não salvas no formulário continuam onde estão. */
  function aoCriarIssue(atualizada: TarefaResponse) {
    setCriandoIssue(false)
    setTarefa(atualizada)
    aoAtualizar(atualizada)
    toast.success('Issue criada no GitHub')
  }

  async function aoConflitoIssue() {
    setCriandoIssue(false)
    toast.error('Esta tarefa já tem uma issue')
    if (!tarefa) {
      return
    }
    try {
      const recarregada = await buscarTarefa(tarefa.id)
      setTarefa(recarregada)
      aoAtualizar(recarregada)
    } catch {
      // Mantém a ficha como está; o link aparece na próxima abertura.
    }
  }

  function abrirNota() {
    if (deletada) {
      return
    }
    setView('nota')
  }

  useEffect(() => {
    setView('meta')
    focarDescricaoAoVoltarRef.current = false
  }, [id, modo])

  const ficha = useTarefaFicha(id, modo, estado)
  const {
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
    carregando,
    erro,
    setInicial,
    alterado,
  } = ficha

  const deletada = tarefa?.deletada ?? false
  /** Projeto salvo da tarefa (não a escolha ainda não salva do formulário), entre os ativos. */
  const repoDoProjeto = tarefa?.projetoId
    ? (projetosAtivos.find((projeto) => projeto.id === tarefa.projetoId)?.githubRepo ?? null)
    : null
  const podeCriarIssue = Boolean(tarefa && !deletada && !tarefa.githubRepo && repoDoProjeto)
  const naNota = view === 'nota'
  const voltarParaLista = useCallback(() => {
    if (estado.daLista) {
      navigate(-1)
      return
    }
    navigate({ pathname: '/tarefas', search: location.search }, { replace: true })
  }, [estado.daLista, location.search, navigate])

  const {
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
  } = useTarefaAcoes({ id, modo, ficha, confirm, aoAtualizar, aoCriar, voltarParaLista })

  useEffect(() => {
    if (view !== 'nota') {
      return
    }
    notaTextareaRef.current?.focus()
  }, [view])

  useEffect(() => {
    if (view !== 'meta' || !focarDescricaoAoVoltarRef.current) {
      return
    }
    focarDescricaoAoVoltarRef.current = false
    descricaoEntradaRef.current?.focus()
  }, [view])

  const pedirFechar = useCallback(async () => {
    if (confirmandoRef.current) {
      return
    }
    if (naNota) {
      voltarAoMeta()
      return
    }
    if (alterado) {
      confirmandoRef.current = true
      const descartar = await confirm({
        title: 'Descartar alterações?',
        message: 'As alterações que você fez nesta tarefa serão perdidas.',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
      })
      confirmandoRef.current = false
      if (!descartar) {
        return
      }
    }
    voltarParaLista()
  }, [alterado, confirm, naNota, voltarAoMeta, voltarParaLista])

  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.key !== 'Escape') {
        return
      }
      if (document.querySelector('dialog[open]')) {
        return
      }
      event.preventDefault()
      void pedirFechar()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [pedirFechar])

  const rodapeMeta = carregando ? null : (
    <TarefaRodape
      modo={modo}
      tarefa={tarefa}
      deletada={deletada}
      enviando={enviando}
      excluindo={excluindo}
      restaurando={restaurando}
      onRestaurar={handleRestaurar}
      onExcluir={handleExcluir}
      onCancelar={pedirFechar}
    />
  )

  const rodapeNota = (
    <button type="button" className="btn btn--primary" onClick={voltarAoMeta}>
      Pronto
    </button>
  )

  const tituloPagina = naNota ? 'Descrição' : modo === 'criar' ? 'Nova tarefa' : 'Editar tarefa'
  const mostrarSubtarefas = modo === 'editar' && tarefa != null && !tarefa.parentId && !deletada
  const classeFicha = ['tarefa-ficha', naNota ? 'tarefa-ficha--nota' : '']
    .filter(Boolean)
    .join(' ')

  return (
    <>
      <section className={classeFicha} aria-labelledby="tarefa-ficha-titulo" aria-busy={carregando || undefined}>
        <header className="tarefa-ficha__header">
          <div className="tarefa-ficha__heading">
            <button type="button" className="btn btn--ghost" onClick={() => void pedirFechar()}>
              <CaretLeftIcon aria-hidden />
              Voltar
            </button>
            <div>
              <h1 id="tarefa-ficha-titulo" className="tarefa-ficha__titulo">
                {tituloPagina}
              </h1>
              {naNota || carregando ? null : (
                <p className="tarefa-ficha__subtitulo">
                  {modo === 'criar'
                    ? 'O status inicia como pendente automaticamente.'
                    : 'Status e prazo seguem as regras do servidor.'}
                </p>
              )}
            </div>
          </div>
        </header>

        {carregando ? (
          <p role="status">Carregando tarefa…</p>
        ) : naNota ? (
          <TarefaNota
            descricao={values.descricao}
            onChange={(descricao) => setValues((a) => ({ ...a, descricao }))}
            textareaRef={notaTextareaRef}
          />
        ) : (
          <>
            {deletada ? (
              <p className="tarefa-deletada-aviso" role="status">
                Esta tarefa está excluída. Restaure para editar novamente.
              </p>
            ) : null}
            {modo === 'editar' && !tarefa ? null : (
              <div className="tarefa-ficha__corpo">
                <div className="tarefa-ficha__principal">
                  {tarefa ? (
                    <IssueGithubLink tarefa={tarefa} className="tarefa-ficha__issue" />
                  ) : null}
                  {tarefa && !deletada ? <AvisoIssueAutoErro tarefa={tarefa} /> : null}
                  {podeCriarIssue ? (
                    <button
                      type="button"
                      className="btn btn--secondary btn--sm tarefa-ficha__issue"
                      onClick={() => setCriandoIssue(true)}
                      title={`Criar issue em ${repoDoProjeto}`}
                    >
                      <GithubLogoIcon aria-hidden /> Criar issue no GitHub
                    </button>
                  ) : null}
                  <TarefaForm
                    formId={FORM_ID}
                    modo={modo}
                    values={values}
                    onValuesChange={setValues}
                    projetoId={projetoId}
                    projetoNomeVinculado={projetoNomeVinculado}
                    onProjetoChange={(novoId, nome) => {
                      setProjetoId(novoId)
                      setProjetoNomeVinculado(nome)
                    }}
                    projetosAtivos={projetosAtivos}
                    disabled={deletada}
                    erro={erro}
                    onSubmit={(e) => void handleSubmit(e)}
                    onAbrirDescricao={abrirNota}
                    descricaoEntradaRef={descricaoEntradaRef}
                    onDesvincular={() => void handleDesvincular()}
                    desvinculando={desvinculando}
                    tagIds={tagIds}
                    tagsSelecionadas={tagsSelecionadas}
                    onTagsChange={(ids, tags) => {
                      setTagIds(ids)
                      setTagsSelecionadas(tags)
                    }}
                    mostrarObjetivos={!tarefa?.parentId}
                    objetivoIds={objetivoIds}
                    objetivosSelecionados={objetivosSelecionados}
                    onObjetivosChange={(ids, objetivos) => {
                      setObjetivoIds(ids)
                      setObjetivosSelecionados(objetivos)
                    }}
                    duracaoSomenteLeitura={Boolean(tarefa?.temFilhos)}
                  />
                </div>
                {mostrarSubtarefas && tarefa ? (
                  <TarefaSubtarefasSection
                    parent={tarefa}
                    onPaiAtualizado={(atualizada) => {
                      setTarefa(atualizada)
                      setValues((atual) => ({ ...atual, duracaoMinutos: atualizada.duracaoMinutos }))
                      setInicial((atual) => ({
                        ...atual,
                        values: { ...atual.values, duracaoMinutos: atualizada.duracaoMinutos },
                      }))
                      aoAtualizar(atualizada)
                    }}
                  />
                ) : null}
                {modo === 'editar' && tarefa ? (
                  <EsperaSection
                    origemTipo="TAREFA"
                    origemId={tarefa.id}
                    esperas={esperas}
                    somenteLeitura={deletada}
                    onCriar={handleCriarEspera}
                    onRemover={handleRemoverEspera}
                  />
                ) : null}
              </div>
            )}
            {modo === 'editar' && !tarefa && erro ? <InlineAlert>{erro}</InlineAlert> : null}
          </>
        )}

        {carregando ? null : (
          <div className="tarefa-ficha__rodape">{naNota ? rodapeNota : rodapeMeta}</div>
        )}
      </section>
      {confirmDialog}
      {tarefa && podeCriarIssue ? (
        <CriarIssueGithubDialog
          tarefaId={tarefa.id}
          aberto={criandoIssue}
          aoFechar={fecharCriarIssue}
          aoCriar={aoCriarIssue}
          aoConflito={() => void aoConflitoIssue()}
        />
      ) : null}
    </>
  )
}
