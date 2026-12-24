import { useEffect, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { useConfirmDialog } from '../../feedback/useConfirmDialog'
import { useToast } from '../../feedback/ToastProvider'
import { MenuAcoes } from '../../layout/MenuAcoes'
import { PageHeader } from '../../layout/PageHeader'
import { useAlteracoesNaoSalvas } from '../../layout/useAlteracoesNaoSalvas'
import { listarTarefas } from '../../tarefa/api/tarefaApi'
import { EsperaSection } from '../../pendencia/EsperaSection'
import type { CriarEsperaRequest, EsperaResumo } from '../../pendencia/api/espera'
import {
  arquivarProjeto,
  atualizarProjeto,
  buscarProjeto,
  criarEsperaProjeto,
  excluirEsperaProjeto,
  reativarProjeto,
  type ProjetoResponse,
  type StatusProjeto,
} from '../api/projetoApi'
import type { ObjetivoResumo } from '../../objetivo/api/objetivoApi'
import type { TagResumo } from '../../tag/api/tagApi'
import { ProjetoCampos } from '../ProjetoCampos'
import { RepositorioGithubSecao } from '../components/RepositorioGithubSecao'
import {
  PROJETO_FORM_VAZIO,
  validarProjetoForm,
  type ProjetoFormValues,
} from '../validation/projetoForm'

const STATUS_LABEL: Record<StatusProjeto, string> = {
  ATIVO: 'Ativo',
  ARQUIVADO: 'Arquivado',
}

/** Hub do projeto (`/projetos/:id`): edição + atalhos. A criação fica em `ProjetoDrawer`. */
export function ProjetoFormPage() {
  const { id } = useParams<{ id: string }>()
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()

  const [values, setValues] = useState<ProjetoFormValues>(PROJETO_FORM_VAZIO)
  const [tagIds, setTagIds] = useState<string[]>([])
  const [tagsSelecionadas, setTagsSelecionadas] = useState<TagResumo[]>([])
  const [objetivoIds, setObjetivoIds] = useState<string[]>([])
  const [objetivosSelecionados, setObjetivosSelecionados] = useState<ObjetivoResumo[]>([])
  const [projeto, setProjeto] = useState<ProjetoResponse | null>(null)
  const [esperas, setEsperas] = useState<EsperaResumo[]>([])
  const [carregando, setCarregando] = useState(true)
  const [enviando, setEnviando] = useState(false)
  const [acaoCiclo, setAcaoCiclo] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [erroCarga, setErroCarga] = useState<{ naoEncontrado: boolean; mensagem: string } | null>(null)
  const [tentativa, setTentativa] = useState(0)
  const [tarefasAbertas, setTarefasAbertas] = useState<number | null>(null)

  useEffect(() => {
    if (!id) {
      return
    }

    const projetoId = id
    let ativo = true

    async function carregar() {
      setCarregando(true)
      setErro(null)
      setErroCarga(null)
      try {
        const carregado = await buscarProjeto(projetoId)
        if (!ativo) {
          return
        }
        setProjeto(carregado)
        setValues({
          nome: carregado.nome,
          descricao: carregado.descricao ?? '',
        })
        setTagIds(carregado.tags?.map((tag) => tag.id) ?? [])
        setTagsSelecionadas(carregado.tags ?? [])
        setObjetivoIds(carregado.objetivos?.map((objetivo) => objetivo.id) ?? [])
        setObjetivosSelecionados(carregado.objetivos ?? [])
        setEsperas(carregado.esperas ?? [])
      } catch (error) {
        if (ativo) {
          setErroCarga({
            naoEncontrado: error instanceof ApiError && error.status === 404,
            mensagem: 'Não foi possível carregar o projeto.',
          })
          setProjeto(null)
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
  }, [id, tentativa])

  // Métrica do cartão de destaque; se falhar, o cartão só omite a contagem.
  useEffect(() => {
    if (!id || !projeto) {
      return
    }
    let ativo = true
    listarTarefas({ projetoId: id, status: ['PENDENTE', 'EM_PROGRESSO', 'ATRASADA'], size: 1 })
      .then((pagina) => {
        if (ativo) {
          setTarefasAbertas(pagina.page.totalElements)
        }
      })
      .catch(() => {
        if (ativo) {
          setTarefasAbertas(null)
        }
      })
    return () => {
      ativo = false
    }
  }, [id, projeto?.id])

  const mesmosIds = (a: string[], b: string[]) => a.length === b.length && [...a].sort().join() === [...b].sort().join()
  const alterado =
    projeto != null &&
    (values.nome !== projeto.nome ||
      values.descricao !== (projeto.descricao ?? '') ||
      !mesmosIds(tagIds, projeto.tags?.map((t) => t.id) ?? []) ||
      !mesmosIds(objetivoIds, projeto.objetivos?.map((o) => o.id) ?? []))
  const { dialog: dialogAlteracoes } = useAlteracoesNaoSalvas(alterado)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setErro(null)

    const validacao = validarProjetoForm(values)
    if (validacao) {
      setErro(validacao)
      return
    }
    if (!id) {
      return
    }

    const descricao = values.descricao.trim()

    setEnviando(true)
    try {
      const atualizado = await atualizarProjeto(id, {
        nome: values.nome.trim(),
        descricao: descricao || null,
        tagIds,
        objetivoIds,
      })
      setProjeto(atualizado)
      setValues({
        nome: atualizado.nome,
        descricao: atualizado.descricao ?? '',
      })
      setTagIds(atualizado.tags?.map((tag) => tag.id) ?? [])
      setTagsSelecionadas(atualizado.tags ?? [])
      setObjetivoIds(atualizado.objetivos?.map((objetivo) => objetivo.id) ?? [])
      setObjetivosSelecionados(atualizado.objetivos ?? [])
      toast.success('Projeto atualizado')
    } catch (error) {
      setErro(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível atualizar o projeto. Tente novamente.',
      )
    } finally {
      setEnviando(false)
    }
  }

  async function recarregarProjeto(projetoId: string) {
    try {
      const atualizado = await buscarProjeto(projetoId)
      setProjeto(atualizado)
      setEsperas(atualizado.esperas ?? [])
    } catch {
      /* a lista local já reflete a operação; o bloqueio atualiza no próximo load */
    }
  }

  async function handleCriarEspera(body: CriarEsperaRequest) {
    if (!id) {
      return
    }
    const criada = await criarEsperaProjeto(id, body)
    setEsperas((atual) => [...atual, criada])
    await recarregarProjeto(id)
  }

  async function handleRemoverEspera(esperaId: string) {
    if (!id) {
      return
    }
    await excluirEsperaProjeto(id, esperaId)
    setEsperas((atual) => atual.filter((espera) => espera.id !== esperaId))
    await recarregarProjeto(id)
  }

  async function handleArquivar() {
    if (!id || !projeto) {
      return
    }

    const confirmado = await confirm({
      title: 'Arquivar projeto?',
      message: `“${projeto.nome}” ficará arquivado. As tarefas vinculadas permanecem; novas associações só a projetos ativos.`,
      confirmLabel: 'Arquivar',
    })
    if (!confirmado) {
      return
    }

    setErro(null)
    setAcaoCiclo(true)
    try {
      const atualizado = await arquivarProjeto(id)
      setProjeto(atualizado)
      toast.success('Projeto arquivado')
    } catch (error) {
      setErro(
        error instanceof ApiError ? error.message : 'Não foi possível arquivar o projeto.',
      )
    } finally {
      setAcaoCiclo(false)
    }
  }

  async function handleReativar() {
    if (!id) {
      return
    }

    setErro(null)
    setAcaoCiclo(true)
    try {
      const atualizado = await reativarProjeto(id)
      setProjeto(atualizado)
      toast.success('Projeto reativado')
    } catch (error) {
      setErro(
        error instanceof ApiError ? error.message : 'Não foi possível reativar o projeto.',
      )
    } finally {
      setAcaoCiclo(false)
    }
  }

  if (carregando) {
    return (
      <main className="projetos-page">
        <Skeleton variant="projeto-hub" />
      </main>
    )
  }

  if (!projeto) {
    return (
      <main className="projetos-page">
        <Link to="/projetos" className="page-header__voltar">
          ← Voltar aos projetos
        </Link>
        {erroCarga?.naoEncontrado ? (
          <div className="projetos-empty" role="status">
            <h1>Projeto não encontrado</h1>
            <p>Ele pode ter sido excluído ou não pertence à sua conta.</p>
            <Link to="/projetos" className="btn btn--secondary">
              Ir para a lista de projetos
            </Link>
          </div>
        ) : (
          <>
            <InlineAlert>{erroCarga?.mensagem ?? 'Não foi possível carregar o projeto.'}</InlineAlert>
            <button type="button" className="btn btn--secondary" onClick={() => setTentativa((n) => n + 1)}>
              Tentar de novo
            </button>
          </>
        )}
      </main>
    )
  }

  const arquivado = projeto.status === 'ARQUIVADO'

  return (
    <main className="projetos-page">
      {confirmDialog}
      {dialogAlteracoes}
      <PageHeader
        ajudaSecao="projetos"
        title={projeto.nome}
        voltar={{ to: '/projetos', rotulo: 'Voltar aos projetos' }}
        badges={<span className={`badge status-${projeto.status.toLowerCase()}`}>{STATUS_LABEL[projeto.status]}</span>}
        destaque={
          tarefasAbertas != null ? (
            <span className="page-header__destaque-metrica">
              {tarefasAbertas === 1 ? '1 tarefa aberta' : `${tarefasAbertas} tarefas abertas`}
            </span>
          ) : undefined
        }
        actions={
          id ? (
            <>
              <Link to={`/tarefas?projetoId=${id}`} className="btn btn--secondary">
                Ver tarefas
              </Link>
              <Link to="/capacidade" className="btn btn--secondary">
                Reservar tempo
              </Link>
            </>
          ) : undefined
        }
        menu={
          <MenuAcoes
            rotulo="Mais ações do projeto"
            itens={[
              arquivado
                ? { rotulo: 'Reativar', onSelecionar: () => void handleReativar(), desabilitado: acaoCiclo }
                : { rotulo: 'Arquivar', onSelecionar: () => void handleArquivar(), desabilitado: acaoCiclo },
            ]}
          />
        }
      />

      {erro ? <InlineAlert>{erro}</InlineAlert> : null}

      <section className="projeto-form-panel">
        <h2 className="projeto-hub__form-titulo">Dados do projeto</h2>
        <form className="projeto-form" onSubmit={handleSubmit} noValidate>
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

          <div className="projeto-form-acoes">
            <button type="submit" className="btn btn--primary" disabled={enviando || acaoCiclo}>
              {enviando ? 'Salvando…' : 'Salvar'}
            </button>
            {alterado ? (
              <span className="projeto-form-acoes__aviso" role="status">
                Alterações não salvas
              </span>
            ) : null}
          </div>
        </form>
      </section>

      <RepositorioGithubSecao projeto={projeto} onAtualizado={setProjeto} />

      {id ? (
        <EsperaSection
          origemTipo="PROJETO"
          origemId={id}
          esperas={esperas}
          somenteLeitura={arquivado}
          onCriar={handleCriarEspera}
          onRemover={handleRemoverEspera}
        />
      ) : null}
    </main>
  )
}
