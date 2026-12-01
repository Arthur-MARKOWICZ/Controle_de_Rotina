import { GithubLogoIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import {
  buscarStatusGithub,
  desconectarGithub,
  pedirUrlInstalacaoGithub,
  type StatusIntegracaoGithub,
} from './integracaoGithubApi'
import { irParaUrlExterna } from './navegacaoExterna'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; status: StatusIntegracaoGithub }

function mensagemDe(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

/** Card do GitHub em /perfil/integracoes: status, conectar e desconectar. */
export function GithubIntegracaoCard() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [conectando, setConectando] = useState(false)
  const [desconectando, setDesconectando] = useState(false)
  const conectandoRef = useRef(false)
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

  useEffect(() => {
    void carregar()
  }, [carregar])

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

      {estado.tipo === 'carregando' ? <p className="integracao-card__status">Carregando…</p> : null}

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
            {conectando ? 'Abrindo o GitHub…' : 'Conectar'}
          </button>
        </div>
      ) : null}

      {estado.tipo === 'pronto' && estado.status.conectado ? (
        <div className="integracao-card__acoes">
          <p className="integracao-card__status">
            Conectado como <strong>{estado.status.conta}</strong>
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
      ) : null}

      {erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}
      {dialog}
    </section>
  )
}
