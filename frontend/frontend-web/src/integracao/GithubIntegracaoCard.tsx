import { ArrowsClockwiseIcon, GithubLogoIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { Skeleton } from '../feedback/Skeleton'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import type { ProjetoResponse } from '../projeto/api/projetoApi'
import { listarTodosProjetos } from '../projeto/listarTodosProjetos'
import {
  buscarStatusGithub,
  desconectarGithub,
  listarRepositoriosGithub,
  pedirUrlGerenciarGithub,
  pedirUrlInstalacaoGithub,
  type RepositorioGithub,
  type StatusIntegracaoGithub,
} from './integracaoGithubApi'
import { abrirEmNovaAba, irParaUrlExterna } from './navegacaoExterna'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; status: StatusIntegracaoGithub }

type Repos =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; repos: RepositorioGithub[]; projetoPorRepo: Map<number, ProjetoResponse> }

function mensagemDe(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

function formatarData(iso: string | null | undefined): string | null {
  if (!iso) {
    return null
  }
  const data = new Date(iso)
  return Number.isNaN(data.getTime())
    ? null
    : data.toLocaleDateString('pt-BR', { timeZone: 'America/Sao_Paulo' })
}

/** Card do GitHub em /perfil/integracoes: conta, repositórios liberados, conectar e desconectar. */
export function GithubIntegracaoCard() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [repos, setRepos] = useState<Repos>({ tipo: 'carregando' })
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [conectando, setConectando] = useState(false)
  const [desconectando, setDesconectando] = useState(false)
  const [abrindoGithub, setAbrindoGithub] = useState(false)
  const conectandoRef = useRef(false)
  const abrindoRef = useRef(false)
  const { confirm, dialog } = useConfirmDialog()

  const carregar = useCallback(async () => {
    setEstado({ tipo: 'carregando' })
    try {
      setEstado({ tipo: 'pronto', status: await buscarStatusGithub() })
    } catch (error) {
      setEstado({
        tipo: 'erro',
        mensagem: mensagemDe(error, 'Não foi possível carregar a integração com o GitHub.'),
      })
    }
  }, [])

  const carregarRepos = useCallback(async () => {
    setRepos({ tipo: 'carregando' })
    try {
      const [lista, projetos] = await Promise.all([listarRepositoriosGithub(), listarTodosProjetos()])
      const projetoPorRepo = new Map<number, ProjetoResponse>()
      for (const projeto of projetos) {
        if (projeto.githubRepoId != null) {
          projetoPorRepo.set(projeto.githubRepoId, projeto)
        }
      }
      setRepos({ tipo: 'pronto', repos: lista, projetoPorRepo })
    } catch (error) {
      setRepos({
        tipo: 'erro',
        mensagem: mensagemDe(error, 'Não foi possível carregar os repositórios do GitHub.'),
      })
    }
  }, [])

  useEffect(() => {
    void carregar()
  }, [carregar])

  const conectado = estado.tipo === 'pronto' && estado.status.conectado
  useEffect(() => {
    if (conectado) {
      void carregarRepos()
    }
  }, [conectado, carregarRepos])

  async function conectar() {
    if (conectandoRef.current) {
      return
    }
    conectandoRef.current = true
    setConectando(true)
    setErroAcao(null)
    try {
      irParaUrlExterna(await pedirUrlInstalacaoGithub())
    } catch (error) {
      setErroAcao(mensagemDe(error, 'Não foi possível iniciar a conexão com o GitHub.'))
      conectandoRef.current = false
      setConectando(false)
    }
  }

  async function liberarNoGithub() {
    if (abrindoRef.current) {
      return
    }
    abrindoRef.current = true
    setAbrindoGithub(true)
    setErroAcao(null)
    try {
      await abrirEmNovaAba(pedirUrlGerenciarGithub)
    } catch (error) {
      setErroAcao(mensagemDe(error, 'Não foi possível abrir a página do GitHub.'))
    } finally {
      abrindoRef.current = false
      setAbrindoGithub(false)
    }
  }

  async function desconectar() {
    const confirmado = await confirm({
      title: 'Desconectar o GitHub?',
      message:
        'O App será desinstalado da sua conta do GitHub. As tarefas já ligadas a issues continuam com o link.',
      confirmLabel: 'Desconectar',
    })
    if (!confirmado) {
      return
    }
    setDesconectando(true)
    setErroAcao(null)
    try {
      await desconectarGithub()
      setEstado((atual) =>
        atual.tipo === 'pronto'
          ? {
              tipo: 'pronto',
              status: { ...atual.status, conectado: false, conta: null, conectadoEm: null },
            }
          : atual,
      )
    } catch (error) {
      setErroAcao(mensagemDe(error, 'Não foi possível desconectar o GitHub.'))
    } finally {
      setDesconectando(false)
    }
  }

  const desde = estado.tipo === 'pronto' ? formatarData(estado.status.conectadoEm) : null

  return (
    <section className="card integracao-card" aria-labelledby="integracao-github-titulo" aria-busy={estado.tipo === 'carregando'}>
      <header className="integracao-card__header">
        <GithubLogoIcon aria-hidden size={28} />
        <div>
          <h2 id="integracao-github-titulo" className="integracao-card__titulo">
            GitHub
          </h2>
          <p className="integracao-card__descricao">
            Ligue sua conta para trabalhar com as issues dos seus repositórios.
          </p>
        </div>
      </header>

      {estado.tipo === 'carregando' ? <Skeleton variant="repositorios" /> : null}

      {estado.tipo === 'erro' ? (
        <div className="integracao-card__acoes">
          <InlineAlert>{estado.mensagem}</InlineAlert>
          <button type="button" className="btn btn--secondary" onClick={() => void carregar()}>
            Tentar de novo
          </button>
        </div>
      ) : null}

      {estado.tipo === 'pronto' && !estado.status.disponivel && !estado.status.conectado ? (
        <InlineAlert tone="info">A integração com o GitHub não está disponível neste servidor.</InlineAlert>
      ) : null}

      {estado.tipo === 'pronto' && estado.status.disponivel && !estado.status.conectado ? (
        <div className="integracao-card__acoes">
          <button
            type="button"
            className="btn btn--primary"
            onClick={() => void conectar()}
            disabled={conectando}
            aria-busy={conectando}
          >
            {conectando ? 'Abrindo o GitHub…' : 'Conectar GitHub'}
          </button>
        </div>
      ) : null}

      {estado.tipo === 'pronto' && estado.status.conectado ? (
        <>
          <div className="integracao-card__acoes">
            <p className="integracao-card__status">
              Conectado como <strong>{estado.status.conta}</strong>
              {desde ? ` · conectado em ${desde}` : null}
            </p>
            <Link to="/sugestoes" className="btn btn--secondary">
              Ver sugestões
            </Link>
            <button
              type="button"
              className="btn btn--ghost btn--danger"
              onClick={() => void desconectar()}
              disabled={desconectando}
              aria-busy={desconectando}
            >
              {desconectando ? 'Desconectando…' : 'Desconectar'}
            </button>
          </div>

          <div className="integracao-repos">
            <div className="integracao-repos__cabecalho">
              <h3 className="integracao-repos__titulo">
                Repositórios liberados{repos.tipo === 'pronto' ? ` (${repos.repos.length})` : ''}
              </h3>
              <div className="integracao-card__acoes">
                <button
                  type="button"
                  className="btn btn--ghost btn--sm"
                  onClick={() => void carregarRepos()}
                  disabled={repos.tipo === 'carregando'}
                >
                  <ArrowsClockwiseIcon aria-hidden /> Atualizar
                </button>
                <button
                  type="button"
                  className="btn btn--secondary btn--sm"
                  onClick={() => void liberarNoGithub()}
                  disabled={abrindoGithub}
                  aria-busy={abrindoGithub}
                >
                  Liberar mais no GitHub
                </button>
              </div>
            </div>

            {repos.tipo === 'carregando' ? <Skeleton variant="repositorios" /> : null}

            {repos.tipo === 'erro' ? (
              <div className="integracao-card__acoes">
                <InlineAlert>{repos.mensagem}</InlineAlert>
                <button type="button" className="btn btn--secondary" onClick={() => void carregarRepos()}>
                  Tentar de novo
                </button>
              </div>
            ) : null}

            {repos.tipo === 'pronto' && repos.repos.length === 0 ? (
              <div className="integracao-card__acoes">
                <InlineAlert tone="info">
                  Nenhum repositório foi liberado para o App. Libere ao menos um no GitHub para ligá-lo a um projeto.
                </InlineAlert>
                <button
                  type="button"
                  className="btn btn--primary"
                  onClick={() => void liberarNoGithub()}
                  disabled={abrindoGithub}
                >
                  Liberar no GitHub
                </button>
              </div>
            ) : null}

            {repos.tipo === 'pronto' && repos.repos.length > 0 ? (
              <>
                <table className="integracao-repos__tabela">
                  <thead>
                    <tr>
                      <th scope="col">Repositório</th>
                      <th scope="col">Projeto</th>
                    </tr>
                  </thead>
                  <tbody>
                    {repos.repos.map((repo) => {
                      const projeto = repos.projetoPorRepo.get(repo.id)
                      return (
                        <tr key={repo.id}>
                          <td>
                            <span className="integracao-repos__nome">{repo.nome}</span>{' '}
                            <span className="badge">{repo.privado ? 'Privado' : 'Público'}</span>
                          </td>
                          <td>
                            {projeto ? (
                              <>
                                <Link to={`/projetos/${projeto.id}`}>{projeto.nome}</Link>
                                {projeto.status === 'ARQUIVADO' ? (
                                  <>
                                    {' '}
                                    <span className="badge">Arquivado</span>
                                  </>
                                ) : null}
                              </>
                            ) : (
                              <span className="integracao-repos__sem-projeto">
                                Sem projeto{' '}
                                <Link to={`/projetos/nova?repo=${repo.id}`} className="btn btn--ghost btn--sm">
                                  Criar projeto
                                </Link>
                              </span>
                            )}
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
                <p className="integracao-repos__ajuda">
                  Não aparece aqui? No GitHub, em “Repository access”, marque o repositório e volte para atualizar.
                </p>
              </>
            ) : null}
          </div>
        </>
      ) : null}

      {erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}
      {dialog}
    </section>
  )
}
