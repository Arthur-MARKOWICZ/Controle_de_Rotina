import { GithubLogoIcon } from '@phosphor-icons/react'
import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import { Combobox, type ItemCombobox } from '../../feedback/Combobox'
import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { useConfirmDialog } from '../../feedback/useConfirmDialog'
import { useToast } from '../../feedback/ToastProvider'
import { MenuAcoes } from '../../layout/MenuAcoes'
import { listarTodosProjetos } from '../listarTodosProjetos'
import {
  buscarStatusGithub,
  listarRepositoriosGithub,
  pedirUrlGerenciarGithub,
  type RepositorioGithub,
  type StatusIntegracaoGithub,
} from '../../integracao/integracaoGithubApi'
import { abrirEmNovaAba } from '../../integracao/navegacaoExterna'
import {
  atualizarProjeto,
  type AtualizarProjetoRequest,
  type ProjetoResponse,
} from '../api/projetoApi'

/** Mesmo formato gravado pela API (V30/V32): `dono/repo` em minúsculas. */
const REPO_GITHUB = /^[a-z0-9._-]+\/[a-z0-9._-]+$/
const SEM_ESCOLHA = ''

type Status =
  | { tipo: 'carregando' }
  | { tipo: 'oculto' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; status: StatusIntegracaoGithub }

type Repos =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; repos: RepositorioGithub[]; emUso: Map<number, string> }

type ErroAcao = { texto: string; projetoId?: string; linkIntegracoes?: boolean }

/** Href seguro do repo no GitHub, ou `null` quando o nome não está no formato esperado. */
export function hrefRepoGithub(repo: string | null | undefined): string | null {
  return repo && REPO_GITHUB.test(repo) ? `https://github.com/${repo}` : null
}

function erroAoLigar(error: unknown): ErroAcao {
  if (!(error instanceof ApiError)) {
    return { texto: 'Não foi possível ligar o repositório. Tente novamente.' }
  }
  if (error.status === 409 && error.title === 'Repositório já ligado a outro projeto') {
    const projetoId = error.propriedades.projetoId
    return {
      texto: 'Este repositório já está ligado a outro projeto seu.',
      projetoId: typeof projetoId === 'string' ? projetoId : undefined,
    }
  }
  if (error.status === 409 && error.title === 'GitHub não conectado') {
    return { texto: 'Sua conta do GitHub não está mais conectada.', linkIntegracoes: true }
  }
  if (error.status === 403) {
    return { texto: 'O GitHub App não tem mais acesso a este repositório. Libere-o na instalação do App.' }
  }
  if (error.status === 502 || error.status === 503) {
    return { texto: 'O GitHub está indisponível agora. Tente de novo em instantes.' }
  }
  return { texto: error.message }
}

function erroAoSalvarOpcao(error: unknown): ErroAcao {
  if (!(error instanceof ApiError)) {
    return { texto: 'Não foi possível salvar a opção. Tente novamente.' }
  }
  if (error.status === 422 && error.title === 'Permissão do GitHub ausente') {
    return {
      texto:
        'O App do GitHub não tem permissão de escrita em Issues. Aceite a permissão na instalação do App (GitHub → Settings → Applications) e tente de novo.',
    }
  }
  if (error.status === 422 && error.title === 'Confirmação de repositório público ausente') {
    return {
      texto:
        'Para ligar a criação automática de issues num repositório público, confirme que o título e a descrição de toda tarefa nova ficarão visíveis.',
    }
  }
  if (error.status === 409 && error.title === 'GitHub não conectado') {
    return { texto: 'Sua conta do GitHub não está mais conectada.', linkIntegracoes: true }
  }
  if (error.status === 502 || error.status === 503) {
    return { texto: 'O GitHub está indisponível agora. Tente de novo em instantes.' }
  }
  return { texto: error.message }
}

/**
 * Seção "Repositório do GitHub" do hub do projeto. Salva só `githubRepoId`, sem interferir no
 * formulário principal. Some só quando a integração não está disponível no servidor; falha ao ler o
 * status aparece como erro com "Tentar de novo".
 */
export function RepositorioGithubSecao({
  projeto,
  onAtualizado,
}: {
  projeto: ProjetoResponse
  onAtualizado: (projeto: ProjetoResponse) => void
}) {
  const toast = useToast()
  const { confirm, dialog } = useConfirmDialog()
  const dicaTarefaId = useId()
  const dicaIssueId = useId()
  const [status, setStatus] = useState<Status>({ tipo: 'carregando' })
  const [escolhendo, setEscolhendo] = useState(false)
  const [repos, setRepos] = useState<Repos>({ tipo: 'carregando' })
  const [selecionado, setSelecionado] = useState(SEM_ESCOLHA)
  const [privadoDoLigado, setPrivadoDoLigado] = useState<boolean | null>(null)
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState<ErroAcao | null>(null)
  const salvandoRef = useRef(false)

  async function carregarStatus() {
    setStatus({ tipo: 'carregando' })
    try {
      const s = await buscarStatusGithub()
      setStatus(s.disponivel ? { tipo: 'pronto', status: s } : { tipo: 'oculto' })
    } catch (error) {
      setStatus({
        tipo: 'erro',
        mensagem:
          error instanceof Error && error.message
            ? error.message
            : 'Não foi possível carregar a integração com o GitHub.',
      })
    }
  }

  useEffect(() => {
    void carregarStatus()
  }, [])

  const conectado = status.tipo === 'pronto' && status.status.conectado
  const repoLigadoId = projeto.githubRepoId ?? null

  // Badge de visibilidade do repo ligado; sem ele a linha só omite o badge.
  useEffect(() => {
    setPrivadoDoLigado(null)
    if (!conectado || repoLigadoId == null) {
      return
    }
    let ativo = true
    listarRepositoriosGithub()
      .then((lista) => {
        if (ativo) {
          setPrivadoDoLigado(lista.find((repo) => repo.id === repoLigadoId)?.privado ?? null)
        }
      })
      .catch(() => {
        if (ativo) {
          setPrivadoDoLigado(null)
        }
      })
    return () => {
      ativo = false
    }
  }, [conectado, repoLigadoId])

  async function carregarRepos() {
    setRepos({ tipo: 'carregando' })
    try {
      const [lista, projetos] = await Promise.all([
        listarRepositoriosGithub(),
        listarTodosProjetos().catch(() => null),
      ])
      const emUso = new Map<number, string>()
      for (const outro of projetos ?? []) {
        if (outro.id !== projeto.id && outro.githubRepoId != null) {
          emUso.set(outro.githubRepoId, outro.status === 'ARQUIVADO' ? `${outro.nome} (arquivado)` : outro.nome)
        }
      }
      setRepos({ tipo: 'pronto', repos: lista, emUso })
    } catch (error) {
      setRepos({
        tipo: 'erro',
        mensagem:
          error instanceof ApiError && error.status === 409
            ? 'Sua conta do GitHub não está mais conectada.'
            : 'Não foi possível carregar os repositórios do GitHub.',
      })
    }
  }

  function abrirSeletor() {
    setErro(null)
    setSelecionado(projeto.githubRepoId != null ? String(projeto.githubRepoId) : SEM_ESCOLHA)
    setEscolhendo(true)
    void carregarRepos()
  }

  async function liberarNoGithub() {
    try {
      await abrirEmNovaAba(pedirUrlGerenciarGithub)
    } catch (error) {
      setErro({
        texto: error instanceof ApiError ? error.message : 'Não foi possível abrir a página do GitHub.',
      })
    }
  }

  async function salvar(githubRepoId: number | null, sucesso: string): Promise<boolean> {
    if (salvandoRef.current) {
      return false
    }
    salvandoRef.current = true
    setSalvando(true)
    setErro(null)
    try {
      onAtualizado(await atualizarProjeto(projeto.id, { githubRepoId }))
      toast.success(sucesso)
      return true
    } catch (error) {
      setErro(githubRepoId === null ? { texto: 'Não foi possível desligar o repositório.' } : erroAoLigar(error))
      return false
    } finally {
      salvandoRef.current = false
      setSalvando(false)
    }
  }

  /** Repo privado liga direto; público (ou visibilidade desconhecida) pede confirmação explícita. */
  async function confirmarPublicacao(): Promise<'privado' | 'publico-confirmado' | 'cancelado'> {
    let privado = false
    try {
      const lista = await listarRepositoriosGithub()
      privado = lista.find((repo) => repo.id === projeto.githubRepoId)?.privado === true
    } catch {
      privado = false
    }
    if (privado) {
      return 'privado'
    }
    const ok = await confirm({
      title: 'Publicar toda tarefa nova no GitHub?',
      message: `${projeto.githubRepo} é um repositório público. O título e a descrição de toda tarefa nova deste projeto ficarão visíveis para qualquer pessoa.`,
      confirmLabel: 'Ligar',
    })
    return ok ? 'publico-confirmado' : 'cancelado'
  }

  async function alternarOpcao(
    campo: keyof Pick<AtualizarProjetoRequest, 'githubCriarTarefaAuto' | 'githubCriarIssueAuto'>,
    ligar: boolean,
  ) {
    if (salvandoRef.current) {
      return
    }
    setErro(null)
    let corpo: AtualizarProjetoRequest = { [campo]: ligar }
    if (campo === 'githubCriarIssueAuto' && ligar) {
      const confirmacao = await confirmarPublicacao()
      if (confirmacao === 'cancelado') {
        return
      }
      if (confirmacao === 'publico-confirmado') {
        corpo = { githubCriarIssueAuto: true, githubCriarIssueAutoAckPublico: true }
      }
    }
    salvandoRef.current = true
    setSalvando(true)
    try {
      onAtualizado(await atualizarProjeto(projeto.id, corpo))
      const nome = campo === 'githubCriarTarefaAuto' ? 'Criar tarefa ao abrir issue' : 'Criar issue ao criar tarefa'
      toast.success(`${nome}: ${ligar ? 'ligado' : 'desligado'}`)
    } catch (error) {
      setErro(erroAoSalvarOpcao(error))
    } finally {
      salvandoRef.current = false
      setSalvando(false)
    }
  }

  async function handleSalvar(event: FormEvent) {
    event.preventDefault()
    if (selecionado === SEM_ESCOLHA) {
      return
    }
    if (await salvar(Number(selecionado), 'Repositório ligado')) {
      setEscolhendo(false)
    }
  }

  async function handleDesligar() {
    const confirmado = await confirm({
      title: 'Desligar o repositório?',
      message: `O projeto deixa de estar ligado a ${projeto.githubRepo}. Nada muda no GitHub.`,
      confirmLabel: 'Desligar',
    })
    if (confirmado) {
      await salvar(null, 'Repositório desligado')
    }
  }

  if (status.tipo === 'oculto') {
    return null
  }

  const href = hrefRepoGithub(projeto.githubRepo)
  const listaVazia = repos.tipo === 'pronto' && repos.repos.length === 0
  const itensCombobox: ItemCombobox[] =
    repos.tipo === 'pronto'
      ? repos.repos.map((repo) => {
          const outro = repos.emUso.get(repo.id)
          return {
            id: String(repo.id),
            rotulo: repo.privado ? `${repo.nome} (privado)` : repo.nome,
            desabilitado: outro !== undefined,
            motivoDesabilitado: outro !== undefined ? `em uso: ${outro}` : undefined,
          }
        })
      : []

  return (
    <section className="card repo-github-secao" aria-labelledby="repo-github-titulo">
      <h2 id="repo-github-titulo" className="repo-github-secao__titulo">
        <GithubLogoIcon aria-hidden size={20} /> Repositório do GitHub
      </h2>

      {status.tipo === 'carregando' ? <Skeleton variant="repositorios" /> : null}

      {status.tipo === 'erro' ? (
        <div className="repo-github-secao__acoes">
          <InlineAlert>{status.mensagem}</InlineAlert>
          <button type="button" className="btn btn--secondary" onClick={() => void carregarStatus()}>
            Tentar de novo
          </button>
        </div>
      ) : null}

      {status.tipo === 'pronto' && !status.status.conectado ? (
        <p className="repo-github-secao__texto">
          Sua conta do GitHub não está conectada.{' '}
          <Link to="/perfil/integracoes">Conectar em Integrações</Link>
        </p>
      ) : null}

      {status.tipo === 'pronto' && status.status.conectado ? (
        <>
          {projeto.githubRepo && !escolhendo ? (
            <div className="repo-github-linha">
              <GithubLogoIcon aria-hidden size={20} />
              <span className="repo-github-linha__nome">
                {href ? (
                  <a href={href} target="_blank" rel="noopener noreferrer">
                    {projeto.githubRepo}
                  </a>
                ) : (
                  <span>{projeto.githubRepo}</span>
                )}
              </span>
              {privadoDoLigado !== null ? (
                <span className="badge">{privadoDoLigado ? 'Privado' : 'Público'}</span>
              ) : null}
              <MenuAcoes
                rotulo="Ações do repositório"
                itens={[
                  { rotulo: 'Trocar repositório', onSelecionar: abrirSeletor, desabilitado: salvando },
                  ...(href ? [{ rotulo: 'Abrir no GitHub', href, externo: true }] : []),
                  { rotulo: 'Desligar', perigo: true, onSelecionar: () => void handleDesligar(), desabilitado: salvando },
                ]}
              />
            </div>
          ) : null}

          {!projeto.githubRepo && !escolhendo ? (
            <div className="repo-github-vazio">
              <p className="repo-github-vazio__titulo">Ligue um repositório a este projeto</p>
              <p className="repo-github-secao__texto">
                Issues viram tarefas aqui e tarefas podem virar issues. Nada muda no GitHub até você ativar.
              </p>
              <div className="repo-github-secao__acoes">
                <button type="button" className="btn btn--primary" onClick={abrirSeletor} disabled={salvando}>
                  Escolher repositório
                </button>
                <button type="button" className="btn btn--secondary" onClick={() => void liberarNoGithub()}>
                  Liberar outro no GitHub
                </button>
              </div>
            </div>
          ) : null}

          {projeto.githubRepo && !escolhendo ? (
            <fieldset className="repo-github-secao__opcoes" disabled={salvando}>
              <legend>Sincronização automática</legend>
              <div className="repo-github-secao__opcao-bloco">
                <label className="repo-github-secao__opcao">
                  <input
                    type="checkbox"
                    role="switch"
                    aria-describedby={dicaTarefaId}
                    checked={projeto.githubCriarTarefaAuto === true}
                    onChange={(e) => void alternarOpcao('githubCriarTarefaAuto', e.target.checked)}
                  />
                  <span>Criar tarefa ao abrir issue</span>
                </label>
                <p id={dicaTarefaId} className="repo-github-secao__dica">
                  Issues suas ou de colaboradores viram tarefa; as demais ficam como sugestão.
                </p>
              </div>
              <div className="repo-github-secao__opcao-bloco">
                <label className="repo-github-secao__opcao">
                  <input
                    type="checkbox"
                    role="switch"
                    aria-describedby={dicaIssueId}
                    checked={projeto.githubCriarIssueAuto === true}
                    onChange={(e) => void alternarOpcao('githubCriarIssueAuto', e.target.checked)}
                  />
                  <span>Criar issue ao criar tarefa</span>
                </label>
                <p id={dicaIssueId} className="repo-github-secao__dica">
                  O título e a descrição de toda tarefa nova serão publicados como issue no repositório.
                </p>
              </div>
            </fieldset>
          ) : null}

          {escolhendo ? (
            <form className="repo-github-secao__form" onSubmit={(e) => void handleSalvar(e)} noValidate>
              {repos.tipo === 'carregando' ? <Skeleton variant="repositorios" /> : null}
              {repos.tipo === 'erro' ? (
                <div className="repo-github-secao__acoes">
                  <InlineAlert>{repos.mensagem}</InlineAlert>
                  <button type="button" className="btn btn--secondary" onClick={() => void carregarRepos()}>
                    Tentar de novo
                  </button>
                </div>
              ) : null}
              {listaVazia ? (
                <div className="repo-github-secao__acoes">
                  <InlineAlert tone="info">Nenhum repositório foi liberado para o App.</InlineAlert>
                  <button type="button" className="btn btn--secondary" onClick={() => void liberarNoGithub()}>
                    Liberar no GitHub
                  </button>
                </div>
              ) : null}
              {repos.tipo === 'pronto' && !listaVazia ? (
                <div className="field">
                  <span className="field__label">Repositório</span>
                  <Combobox
                    rotulo="Repositório"
                    itens={itensCombobox}
                    valor={selecionado === SEM_ESCOLHA ? null : selecionado}
                    placeholder="Buscar repositório…"
                    textoVazio="Nenhum repositório encontrado"
                    disabled={salvando}
                    onEscolher={(id) => {
                      setSelecionado(id)
                      setErro(null)
                    }}
                    rodape={
                      <>
                        <span>Não achou o repositório?</span>
                        <button type="button" className="btn btn--ghost btn--sm" onClick={() => void liberarNoGithub()}>
                          Liberar no GitHub
                        </button>
                        <button type="button" className="btn btn--ghost btn--sm" onClick={() => void carregarRepos()}>
                          Atualizar
                        </button>
                      </>
                    }
                  />
                </div>
              ) : null}
              <div className="repo-github-secao__acoes">
                <button
                  type="submit"
                  className="btn btn--primary"
                  disabled={salvando || repos.tipo !== 'pronto' || listaVazia || selecionado === SEM_ESCOLHA}
                  aria-busy={salvando}
                >
                  {salvando ? 'Salvando…' : 'Salvar repositório'}
                </button>
                <button type="button" className="btn btn--secondary" onClick={() => setEscolhendo(false)}>
                  Cancelar
                </button>
              </div>
            </form>
          ) : null}
        </>
      ) : null}

      {erro ? (
        <div className="repo-github-secao__erro">
          <InlineAlert>{erro.texto}</InlineAlert>
          {erro.projetoId ? <Link to={`/projetos/${erro.projetoId}`}>Ver o projeto</Link> : null}
          {erro.linkIntegracoes ? <Link to="/perfil/integracoes">Ir para Integrações</Link> : null}
        </div>
      ) : null}
      {dialog}
    </section>
  )
}
