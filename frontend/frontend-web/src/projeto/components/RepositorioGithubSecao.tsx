import { GithubLogoIcon } from '@phosphor-icons/react'
import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import { InlineAlert } from '../../feedback/InlineAlert'
import { useConfirmDialog } from '../../feedback/useConfirmDialog'
import { useToast } from '../../feedback/ToastProvider'
import {
  buscarStatusGithub,
  listarRepositoriosGithub,
  type RepositorioGithub,
  type StatusIntegracaoGithub,
} from '../../integracao/integracaoGithubApi'
import { atualizarProjeto, type AtualizarProjetoRequest, type ProjetoResponse } from '../api/projetoApi'

/** Mesmo formato gravado pela API (V30/V32): `dono/repo` em minúsculas. */
const REPO_GITHUB = /^[a-z0-9._-]+\/[a-z0-9._-]+$/
const SEM_ESCOLHA = ''

type Status = { tipo: 'carregando' } | { tipo: 'oculto' } | { tipo: 'pronto'; status: StatusIntegracaoGithub }

type Repos =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; repos: RepositorioGithub[] }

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
 * formulário principal. Some quando a integração não está disponível (ou o status falhou).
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
  const selectId = useId()
  const [status, setStatus] = useState<Status>({ tipo: 'carregando' })
  const [escolhendo, setEscolhendo] = useState(false)
  const [repos, setRepos] = useState<Repos>({ tipo: 'carregando' })
  const [selecionado, setSelecionado] = useState(SEM_ESCOLHA)
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState<ErroAcao | null>(null)
  const salvandoRef = useRef(false)

  useEffect(() => {
    let ativo = true
    buscarStatusGithub()
      .then((s) => {
        if (ativo) {
          setStatus(s.disponivel ? { tipo: 'pronto', status: s } : { tipo: 'oculto' })
        }
      })
      .catch(() => {
        if (ativo) {
          setStatus({ tipo: 'oculto' })
        }
      })
    return () => {
      ativo = false
    }
  }, [])

  async function carregarRepos() {
    setRepos({ tipo: 'carregando' })
    try {
      setRepos({ tipo: 'pronto', repos: await listarRepositoriosGithub() })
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

  async function alternarOpcao(campo: keyof Pick<AtualizarProjetoRequest, 'githubCriarTarefaAuto' | 'githubCriarIssueAuto'>, ligar: boolean) {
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

  if (status.tipo !== 'pronto') {
    return null
  }

  const href = hrefRepoGithub(projeto.githubRepo)
  const listaVazia = repos.tipo === 'pronto' && repos.repos.length === 0

  return (
    <section className="card repo-github-secao" aria-labelledby="repo-github-titulo">
      <h2 id="repo-github-titulo" className="repo-github-secao__titulo">
        <GithubLogoIcon aria-hidden size={20} /> Repositório do GitHub
      </h2>

      {!status.status.conectado ? (
        <p className="repo-github-secao__texto">
          Sua conta do GitHub não está conectada.{' '}
          <Link to="/perfil/integracoes">Conectar em Integrações</Link>
        </p>
      ) : (
        <>
          <p className="repo-github-secao__texto">
            {projeto.githubRepo ? (
              href ? (
                <a href={href} target="_blank" rel="noopener noreferrer">
                  {projeto.githubRepo}
                </a>
              ) : (
                <span>{projeto.githubRepo}</span>
              )
            ) : (
              <span>Nenhum</span>
            )}
          </p>

          {projeto.githubRepo && !escolhendo ? (
            <fieldset className="repo-github-secao__opcoes" disabled={salvando}>
              <legend>Sincronização automática</legend>
              <div className="repo-github-secao__opcao-bloco">
                <label className="repo-github-secao__opcao">
                  <input
                    type="checkbox"
                    role="switch"
                    checked={projeto.githubCriarTarefaAuto === true}
                    onChange={(e) => void alternarOpcao('githubCriarTarefaAuto', e.target.checked)}
                  />
                  <span>Criar tarefa ao abrir issue</span>
                </label>
                <p className="repo-github-secao__dica">
                  Issues suas ou de colaboradores viram tarefa; as demais ficam como sugestão.
                </p>
              </div>
              <label className="repo-github-secao__opcao">
                <input
                  type="checkbox"
                  role="switch"
                  checked={projeto.githubCriarIssueAuto === true}
                  onChange={(e) => void alternarOpcao('githubCriarIssueAuto', e.target.checked)}
                />
                <span>Criar issue ao criar tarefa</span>
              </label>
            </fieldset>
          ) : null}

          {escolhendo ? (
            <form className="repo-github-secao__form" onSubmit={(e) => void handleSalvar(e)} noValidate>
              {repos.tipo === 'erro' ? (
                <div className="repo-github-secao__acoes">
                  <InlineAlert>{repos.mensagem}</InlineAlert>
                  <button type="button" className="btn btn--secondary" onClick={() => void carregarRepos()}>
                    Tentar de novo
                  </button>
                </div>
              ) : listaVazia ? (
                <div className="repo-github-secao__acoes">
                  <InlineAlert tone="info">Nenhum repositório foi liberado para o App.</InlineAlert>
                  <Link to="/perfil/integracoes">Ver integrações</Link>
                </div>
              ) : (
                <div className="field">
                  <label htmlFor={selectId}>Repositório</label>
                  <select
                    id={selectId}
                    value={selecionado}
                    disabled={repos.tipo === 'carregando' || salvando}
                    onChange={(e) => {
                      setSelecionado(e.target.value)
                      setErro(null)
                    }}
                  >
                    <option value={SEM_ESCOLHA}>
                      {repos.tipo === 'carregando' ? 'Carregando repositórios…' : 'Escolher repositório…'}
                    </option>
                    {repos.tipo === 'pronto'
                      ? repos.repos.map((repo) => (
                          <option key={repo.id} value={String(repo.id)}>
                            {repo.privado ? `${repo.nome} (privado)` : repo.nome}
                          </option>
                        ))
                      : null}
                  </select>
                </div>
              )}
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
          ) : (
            <div className="repo-github-secao__acoes">
              <button type="button" className="btn btn--secondary" onClick={abrirSeletor} disabled={salvando}>
                {projeto.githubRepo ? 'Trocar repositório' : 'Escolher repositório'}
              </button>
              {projeto.githubRepo ? (
                <button
                  type="button"
                  className="btn btn--ghost btn--danger"
                  onClick={() => void handleDesligar()}
                  disabled={salvando}
                >
                  Desligar
                </button>
              ) : null}
            </div>
          )}
        </>
      )}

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
