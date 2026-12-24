import { ArrowLeftIcon } from '@phosphor-icons/react'
import { useState } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { AgentesConectados } from './AgentesConectados'
import { comandoLogin, gerarReceita, HOSTS_MCP, type HostMcp } from './receitas'

const CHAVE_CLONE = 'mcp.caminhoClone'

function lerCaminhoGuardado(): string {
  try {
    return localStorage.getItem(CHAVE_CLONE) ?? ''
  } catch {
    return ''
  }
}

/** /perfil/integracoes/mcp: receitas por agente (Cursor, Claude Code, Claude Desktop) e agentes conectados. */
export function McpIntegracaoPage() {
  const [host, setHost] = useState<HostMcp>('cursor')
  const [caminhoClone, setCaminhoClone] = useState(lerCaminhoGuardado)
  const [copia, setCopia] = useState<'ok' | 'falhou' | null>(null)
  const [agentes, setAgentes] = useState<number | null>(null)

  const apiBaseUrl = window.location.origin
  const { arquivo, trecho } = gerarReceita(host, { apiBaseUrl, caminhoClone })

  function mudarCaminho(valor: string) {
    setCaminhoClone(valor)
    setCopia(null)
    try {
      localStorage.setItem(CHAVE_CLONE, valor)
    } catch {
      // sem armazenamento: o campo funciona só nesta visita
    }
  }

  async function copiar() {
    try {
      await navigator.clipboard.writeText(trecho)
      setCopia('ok')
    } catch {
      setCopia('falhou')
    }
  }

  return (
    <main className="integracoes-page">
      <PageHeader
        ajudaSecao="integracoes"
        title="Assistentes de IA (MCP)"
        description="Conecte Cursor, Claude Code ou Claude Desktop à sua rotina."
        actions={
          <Link to="/perfil/integracoes" className="btn btn--ghost">
            <ArrowLeftIcon aria-hidden />
            Voltar às integrações
          </Link>
        }
      />
      {agentes !== null ? (
        <p className="integracao-card__status">
          {agentes === 1 ? '1 agente conectado' : `${agentes} agentes conectados`}
        </p>
      ) : null}
      <section className="card integracao-card">
        <div role="tablist" aria-label="Assistente" className="integracao-card__acoes">
          {HOSTS_MCP.map((h) => (
            <button
              key={h.id}
              type="button"
              role="tab"
              aria-selected={h.id === host}
              className={h.id === host ? 'btn btn--primary' : 'btn btn--secondary'}
              onClick={() => {
                setHost(h.id)
                setCopia(null)
              }}
            >
              {h.nome}
            </button>
          ))}
        </div>
        <label htmlFor="mcp-caminho-clone">Caminho do clone</label>
        <input
          id="mcp-caminho-clone"
          className="input"
          value={caminhoClone}
          onChange={(e) => mudarCaminho(e.target.value)}
          placeholder="/home/voce/controle_rotina"
        />
        <p className="integracao-card__descricao">{arquivo}</p>
        <pre className="mcp-trecho" data-testid="trecho-mcp">
          {trecho}
        </pre>
        <div className="integracao-card__acoes">
          <button type="button" className="btn btn--secondary" onClick={() => void copiar()}>
            {copia === 'ok' ? 'Copiado' : 'Copiar'}
          </button>
        </div>
        {copia === 'falhou' ? <InlineAlert>Não foi possível copiar. Selecione e copie manualmente.</InlineAlert> : null}
      </section>
      <section className="card integracao-card">
        <h2 className="integracao-card__titulo">Autorizar o agente</h2>
        <p className="integracao-card__descricao">
          Depois de <code>pnpm install &amp;&amp; pnpm build</code> em <code>mcp/</code>, rode o comando abaixo, confira o código
          que aparece e aprove em <code>/mcp/autorizar</code>. Nenhuma senha passa pelo terminal.
        </p>
        <pre className="mcp-trecho">{comandoLogin(apiBaseUrl, caminhoClone)}</pre>
      </section>
      <AgentesConectados onContagem={setAgentes} />
    </main>
  )
}
