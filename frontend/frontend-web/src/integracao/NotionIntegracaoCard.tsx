import { NotebookIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useState, type FormEvent } from 'react'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import {
  buscarStatusNotion,
  conectarNotion,
  desconectarNotion,
  type StatusIntegracaoNotion,
} from './integracaoNotionApi'
import { NotionImportacao } from './NotionImportacao'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; status: StatusIntegracaoNotion }

function mensagemDe(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

/** Card do Notion em /perfil/integracoes: conecta com um token e importa uma base. */
export function NotionIntegracaoCard() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [token, setToken] = useState('')
  const [revogado, setRevogado] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [ocupado, setOcupado] = useState(false)
  const { confirm, dialog } = useConfirmDialog()

  const carregar = useCallback(async () => {
    setEstado({ tipo: 'carregando' })
    try {
      setEstado({ tipo: 'pronto', status: await buscarStatusNotion() })
    } catch (error) {
      setEstado({ tipo: 'erro', mensagem: mensagemDe(error, 'Não foi possível carregar a integração com o Notion.') })
    }
  }, [])

  useEffect(() => {
    void carregar()
  }, [carregar])

  const status = estado.tipo === 'pronto' ? estado.status : null
  const importando = status?.conectado === true && status.disponivel && !revogado
  const pedindoToken = status?.disponivel === true && (!status.conectado || revogado)

  function aoFalhar(error: unknown) {
    if (error instanceof ApiError && error.title === 'Acesso ao Notion revogado') {
      setRevogado(true)
    }
  }

  async function conectar(event: FormEvent) {
    event.preventDefault()
    const limpo = token.trim()
    if (!limpo) return
    setOcupado(true)
    setErro(null)
    try {
      setEstado({ tipo: 'pronto', status: await conectarNotion(limpo) })
      setRevogado(false)
      setToken('')
    } catch (error) {
      setErro(mensagemDe(error, 'Não foi possível conectar o Notion.'))
    } finally {
      setOcupado(false)
    }
  }

  async function desconectar() {
    const confirmado = await confirm({
      title: 'Desconectar o Notion?',
      message: 'O token guardado é apagado. As tarefas já importadas continuam no app.',
      confirmLabel: 'Desconectar',
    })
    if (!confirmado || !status) return
    setOcupado(true)
    setErro(null)
    try {
      await desconectarNotion()
      setRevogado(false)
      setEstado({ tipo: 'pronto', status: { ...status, conectado: false, conectadoEm: null } })
    } catch (error) {
      setErro(mensagemDe(error, 'Não foi possível desconectar o Notion.'))
    } finally {
      setOcupado(false)
    }
  }

  return (
    <section
      className="card integracao-card integracao-notion"
      aria-labelledby="integracao-notion-titulo"
      aria-busy={estado.tipo === 'carregando'}
    >
      <header className="integracao-card__header">
        <NotebookIcon aria-hidden size={28} />
        <div>
          <h2 id="integracao-notion-titulo" className="integracao-card__titulo">
            Notion
          </h2>
          <p className="integracao-card__descricao">Importe uma base como tarefas. Sem sincronização.</p>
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

      {status && !status.disponivel ? (
        <InlineAlert tone="info">A integração com o Notion não está disponível neste servidor.</InlineAlert>
      ) : null}

      {status?.conectado ? (
        <p className="integracao-card__status">
          Conectado.{' '}
          <button type="button" className="btn btn--ghost btn--danger" onClick={() => void desconectar()} disabled={ocupado}>
            Desconectar
          </button>
        </p>
      ) : null}

      {revogado ? <InlineAlert>O acesso ao Notion foi revogado. Cole um token novo.</InlineAlert> : null}

      {pedindoToken ? (
        <form className="integracao-notion__token" onSubmit={(event) => void conectar(event)}>
          <div className="field">
            <label htmlFor="notion-token">Token de integração do Notion</label>
            <input
              id="notion-token"
              type="password"
              autoComplete="off"
              value={token}
              onChange={(event) => setToken(event.target.value)}
              aria-describedby="notion-token-ajuda"
            />
          </div>
          <p id="notion-token-ajuda" className="field-hint">
            Em app.notion.com/developers/connections, crie uma integração interna (“New connection”),
            compartilhe a base com ela (na base, ••• → Connections) e cole o token aqui.
          </p>
          <div className="integracao-card__acoes">
            <button type="submit" className="btn btn--primary" disabled={ocupado} aria-busy={ocupado}>
              Conectar
            </button>
          </div>
        </form>
      ) : null}

      {erro ? <InlineAlert>{erro}</InlineAlert> : null}

      {importando ? <NotionImportacao aoFalhar={aoFalhar} /> : null}
      {dialog}
    </section>
  )
}
