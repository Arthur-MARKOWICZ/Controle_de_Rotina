import { GithubLogoIcon, TrayIcon } from '@phosphor-icons/react'
import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { useConfirmDialog } from '../../feedback/useConfirmDialog'
import { useToast } from '../../feedback/ToastProvider'
import { PageHeader } from '../../layout/PageHeader'
import { listarProjetos, type ProjetoResponse } from '../../projeto/api/projetoApi'
import { AceitarSugestaoDialog } from '../AceitarSugestaoDialog'
import {
  descartarSugestaoGithub,
  listarSugestoesGithub,
  type GithubSugestaoResponse,
} from '../integracaoGithubApi'
import { useSugestoesPendentes } from '../SugestoesPendentesContext'
import { sugestaoGithubLink } from '../sugestaoGithubLink'

function mensagemErro(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

function mensagemConflitoOuAusente(error: ApiError): string {
  if (error.status === 409) {
    return error.message || 'Esta sugestão já foi processada.'
  }
  if (error.status === 404) {
    return error.message || 'Sugestão não encontrada.'
  }
  return error.message
}

export function SugestoesPage() {
  const toast = useToast()
  const { confirm, dialog: confirmDialog } = useConfirmDialog()
  const { definirContagem, atualizarContagem } = useSugestoesPendentes()
  const [searchParams, setSearchParams] = useSearchParams()
  const projetoIdFiltro = searchParams.get('projetoId') || undefined

  const [itens, setItens] = useState<GithubSugestaoResponse[] | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)
  const [recarregarEm, setRecarregarEm] = useState(0)
  const [projetosAtivos, setProjetosAtivos] = useState<ProjetoResponse[]>([])
  const [aceitando, setAceitando] = useState<GithubSugestaoResponse | null>(null)
  /** Mantém InlineAlert de 404/409 enquanto a lista recarrega. */
  const preservarErroRef = useRef(false)

  useEffect(() => {
    let ativo = true
    async function carregarProjetos() {
      try {
        const page = await listarProjetos({ status: 'ATIVO', page: 0, size: 100 })
        if (ativo) {
          setProjetosAtivos(page.content)
        }
      } catch {
        if (ativo) {
          setProjetosAtivos([])
        }
      }
    }
    void carregarProjetos()
    return () => {
      ativo = false
    }
  }, [])

  useEffect(() => {
    let ativo = true
    async function carregar() {
      setCarregando(true)
      if (!preservarErroRef.current) {
        setErro(null)
      }
      try {
        const data = await listarSugestoesGithub(projetoIdFiltro)
        if (!ativo) {
          return
        }
        setItens(data)
        if (!projetoIdFiltro) {
          definirContagem(data.length)
        } else {
          void atualizarContagem()
        }
      } catch (error) {
        if (ativo) {
          setErro(mensagemErro(error, 'Não foi possível carregar as sugestões do GitHub.'))
          setItens(null)
        }
      } finally {
        if (ativo) {
          setCarregando(false)
          preservarErroRef.current = false
        }
      }
    }
    void carregar()
    return () => {
      ativo = false
    }
  }, [projetoIdFiltro, recarregarEm, definirContagem, atualizarContagem])

  useEffect(() => {
    function aoFocar() {
      if (document.visibilityState === 'visible') {
        setRecarregarEm((n) => n + 1)
      }
    }
    window.addEventListener('focus', aoFocar)
    document.addEventListener('visibilitychange', aoFocar)
    return () => {
      window.removeEventListener('focus', aoFocar)
      document.removeEventListener('visibilitychange', aoFocar)
    }
  }, [])

  function escreverFiltroProjeto(proximo: string) {
    const params = new URLSearchParams(searchParams)
    if (proximo) {
      params.set('projetoId', proximo)
    } else {
      params.delete('projetoId')
    }
    setSearchParams(params, { replace: true })
  }

  function removerItem(id: string) {
    setItens((atual) => (atual ? atual.filter((row) => row.id !== id) : atual))
    void atualizarContagem()
  }

  async function handleDescartar(item: GithubSugestaoResponse) {
    const confirmado = await confirm({
      title: 'Descartar sugestão?',
      message: `“${item.titulo}” será removida da caixa de entrada. Nenhuma tarefa será criada.`,
      confirmLabel: 'Descartar',
    })
    if (!confirmado) {
      return
    }
    setErro(null)
    try {
      await descartarSugestaoGithub(item.id)
      removerItem(item.id)
      toast.success('Sugestão descartada')
    } catch (error) {
      if (error instanceof ApiError && (error.status === 404 || error.status === 409)) {
        preservarErroRef.current = true
        setErro(mensagemConflitoOuAusente(error))
        setRecarregarEm((n) => n + 1)
        return
      }
      setErro(mensagemErro(error, 'Não foi possível descartar a sugestão.'))
    }
  }

  function handleAceita(item: GithubSugestaoResponse) {
    setAceitando(null)
    removerItem(item.id)
    toast.success('Sugestão aceita')
  }

  function handleJaProcessada(error: ApiError) {
    setAceitando(null)
    preservarErroRef.current = true
    setErro(mensagemConflitoOuAusente(error))
    setRecarregarEm((n) => n + 1)
  }

  const listaVazia = !carregando && itens != null && itens.length === 0
  const emptyPrimeira = listaVazia && !projetoIdFiltro

  return (
    <main className="sugestoes-page">
      {confirmDialog}
      <PageHeader
        ajudaSecao="sugestoes"
        title="Sugestões"
        description="Issues novas do GitHub aparecem aqui para você aceitar ou descartar."
      />

      <div className="sugestoes-filtros">
        <div className="field">
          <label htmlFor="sugestoes-projeto">Projeto</label>
          <select
            id="sugestoes-projeto"
            value={projetoIdFiltro ?? ''}
            onChange={(e) => escreverFiltroProjeto(e.target.value)}
          >
            <option value="">Todos</option>
            {projetosAtivos.map((projeto) => (
              <option key={projeto.id} value={projeto.id}>
                {projeto.nome}
              </option>
            ))}
          </select>
        </div>
      </div>

      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
      {carregando ? <Skeleton variant="tarefas-lista" /> : null}

      {!carregando && itens ? (
        <>
          <p className="sugestoes-meta">
            {itens.length === 1 ? '1 sugestão' : `${itens.length} sugestões`}
          </p>

          {listaVazia ? (
            <div className="sugestoes-empty" role="status">
              {emptyPrimeira ? (
                <>
                  <TrayIcon className="sugestoes-empty__icone" aria-hidden />
                  <p className="sugestoes-empty__titulo">Nenhuma sugestão pendente</p>
                  <p>Issues novas do GitHub ligadas aos seus projetos aparecem aqui.</p>
                </>
              ) : (
                <>
                  <p className="sugestoes-empty__titulo">Nada com este filtro</p>
                  <button
                    type="button"
                    className="btn btn--secondary"
                    onClick={() => escreverFiltroProjeto('')}
                  >
                    Limpar filtro
                  </button>
                </>
              )}
            </div>
          ) : (
            <ul className="sugestoes-cards">
              {itens.map((item) => {
                const link = sugestaoGithubLink(item)
                return (
                  <li key={item.id} className="sugestoes-card">
                    <div className="sugestoes-card__principal">
                      <p className="sugestoes-card__titulo">{item.titulo}</p>
                      <div className="sugestoes-card__meta">
                        <span>{item.projetoNome}</span>
                        <span>
                          {item.githubRepo}#{item.githubIssueNumero}
                        </span>
                        {link ? (
                          <a
                            href={link.href}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="badge badge--issue"
                            aria-label={link.nomeAcessivel}
                          >
                            <GithubLogoIcon aria-hidden />
                            {link.rotulo}
                          </a>
                        ) : null}
                      </div>
                    </div>
                    <div className="sugestoes-card__acoes">
                      <button
                        type="button"
                        className="btn btn--primary"
                        onClick={() => setAceitando(item)}
                      >
                        Aceitar
                      </button>
                      <button
                        type="button"
                        className="btn btn--secondary"
                        onClick={() => void handleDescartar(item)}
                      >
                        Descartar
                      </button>
                    </div>
                  </li>
                )
              })}
            </ul>
          )}
        </>
      ) : null}

      {aceitando ? (
        <AceitarSugestaoDialog
          sugestao={aceitando}
          onAceita={() => handleAceita(aceitando)}
          onCancelar={() => setAceitando(null)}
          onJaProcessada={handleJaProcessada}
        />
      ) : null}
    </main>
  )
}
