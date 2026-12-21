import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'

import type { ObjetivoResumo } from '../objetivo/api/objetivoApi'
import type { TagResumo } from '../tag/api/tagApi'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { Drawer } from '../feedback/Drawer'
import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import { useToast } from '../feedback/ToastProvider'
import { listarRepositoriosGithub, type RepositorioGithub } from '../integracao/integracaoGithubApi'
import { atualizarProjeto, criarProjeto } from './api/projetoApi'
import { ProjetoCampos } from './ProjetoCampos'
import {
  PROJETO_FORM_VAZIO,
  validarProjetoForm,
  type ProjetoFormValues,
} from './validation/projetoForm'

/** `location.state` aceito por `/projetos/nova`. */
export type ProjetoDrawerState = {
  /** Aberto a partir da lista: fechar volta no histórico em vez de empilhar `/projetos`. */
  daLista?: boolean
}

const FORM_ID = 'projeto-drawer-form'

export function ProjetoDrawer() {
  const navigate = useNavigate()
  const location = useLocation()
  const estado = (location.state ?? {}) as ProjetoDrawerState
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()
  const [params] = useSearchParams()
  const repoParam = Number(params.get('repo'))
  const repoId = Number.isInteger(repoParam) && repoParam > 0 ? repoParam : null
  const [repo, setRepo] = useState<RepositorioGithub | null>(null)

  const [values, setValues] = useState<ProjetoFormValues>(PROJETO_FORM_VAZIO)
  const [tagIds, setTagIds] = useState<string[]>([])
  const [tagsSelecionadas, setTagsSelecionadas] = useState<TagResumo[]>([])
  const [objetivoIds, setObjetivoIds] = useState<string[]>([])
  const [objetivosSelecionados, setObjetivosSelecionados] = useState<ObjetivoResumo[]>([])
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [aberto, setAberto] = useState(true)
  const confirmandoRef = useRef(false)

  // `?repo=<id>` (vindo de Integrações): pré-seleciona o repositório; some se o id não está na lista.
  useEffect(() => {
    if (repoId === null) {
      return
    }
    let ativo = true
    listarRepositoriosGithub()
      .then((lista) => {
        if (ativo) {
          setRepo(lista.find((item) => item.id === repoId) ?? null)
        }
      })
      .catch(() => {
        if (ativo) {
          setRepo(null)
        }
      })
    return () => {
      ativo = false
    }
  }, [repoId])

  const alterado =
    values.nome !== '' || values.descricao !== '' || tagIds.length > 0 || objetivoIds.length > 0

  const voltarParaLista = useCallback(() => {
    if (estado.daLista) {
      navigate(-1)
      return
    }
    navigate({ pathname: '/projetos', search: location.search }, { replace: true })
  }, [estado.daLista, location.search, navigate])

  async function pedirFechar() {
    if (!aberto || confirmandoRef.current) {
      return
    }
    if (alterado) {
      confirmandoRef.current = true
      const descartar = await confirm({
        title: 'Descartar projeto?',
        message: 'O que você preencheu neste projeto será perdido.',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
      })
      confirmandoRef.current = false
      if (!descartar) {
        return
      }
    }
    setAberto(false)
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setErro(null)

    const validacao = validarProjetoForm(values)
    if (validacao) {
      setErro(validacao)
      return
    }

    const descricao = values.descricao.trim()
    setEnviando(true)
    try {
      const criado = await criarProjeto({
        nome: values.nome.trim(),
        descricao: descricao || null,
        tagIds,
        objetivoIds,
      })
      if (repo) {
        try {
          await atualizarProjeto(criado.id, { githubRepoId: repo.id })
        } catch {
          toast.error('Projeto criado, mas não foi possível ligar o repositório. Ligue-o na página do projeto.')
          navigate(`/projetos/${criado.id}`, { replace: true })
          return
        }
      }
      toast.success('Projeto criado')
      navigate(`/projetos/${criado.id}`, { replace: true })
    } catch (error) {
      setErro(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível criar o projeto. Tente novamente.',
      )
    } finally {
      setEnviando(false)
    }
  }

  const rodape = (
    <>
      <button type="button" className="btn btn--secondary" onClick={() => void pedirFechar()}>
        Cancelar
      </button>
      <button
        type="submit"
        form={FORM_ID}
        className="btn btn--primary"
        disabled={enviando}
        aria-busy={enviando}
      >
        {enviando ? 'Salvando…' : 'Criar projeto'}
      </button>
    </>
  )

  return (
    <>
      <Drawer
        open={aberto}
        title="Novo projeto"
        onClose={() => void pedirFechar()}
        onExited={voltarParaLista}
        footer={rodape}
      >
        <p className="tarefa-drawer__subtitulo">
          O projeto inicia como ativo. Você pode arquivá-lo depois na lista.
        </p>
        {repo ? (
          <p className="tarefa-drawer__subtitulo" data-testid="repo-preselecionado">
            Será ligado ao repositório <strong>{repo.nome}</strong>.
          </p>
        ) : null}
        <form id={FORM_ID} className="projeto-form" onSubmit={(e) => void handleSubmit(e)} noValidate>
          <ProjetoCampos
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
          {erro ? <InlineAlert>{erro}</InlineAlert> : null}
        </form>
      </Drawer>
      {confirmDialog}
    </>
  )
}
