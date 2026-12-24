import { ArrowLeftIcon } from '@phosphor-icons/react'
import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { GithubIntegracaoCard } from './GithubIntegracaoCard'
import { GoogleIntegracaoCard } from './GoogleIntegracaoCard'
import { IcalFeedCard } from './IcalFeedCard'
import { NotionIntegracaoCard } from './NotionIntegracaoCard'
import { SlackIntegracaoCard } from './SlackIntegracaoCard'

type EstadoNavegacao = { conectado?: boolean; atualizado?: boolean; googleConectado?: boolean; slackConectado?: boolean } | null

/** /perfil/integracoes: um card por serviço externo. */
export function IntegracoesPage({ servico }: { servico?: 'github' | 'google' | 'slack' | 'notion' }) {
  const location = useLocation()
  const estado = location.state as EstadoNavegacao
  const conectado = estado?.conectado === true
  const googleConectado = estado?.googleConectado === true
  const slackConectado = estado?.slackConectado === true
  const atualizado = estado?.atualizado === true
  const [avisoGithubFechado, setAvisoGithubFechado] = useState(false)

  return (
    <main className="integracoes-page">
      <PageHeader
        ajudaSecao="integracoes"
        title="Integrações"
        description="Conecte o app a outros serviços."
        actions={
          <Link to="/perfil" className="btn btn--ghost">
            <ArrowLeftIcon aria-hidden />
            Voltar ao perfil
          </Link>
        }
      />
      {conectado && !avisoGithubFechado ? (
        <InlineAlert tone="success" onFechar={() => setAvisoGithubFechado(true)}>
          GitHub conectado.
        </InlineAlert>
      ) : null}
      {atualizado && !conectado && !avisoGithubFechado ? (
        <InlineAlert tone="success" onFechar={() => setAvisoGithubFechado(true)}>
          Repositórios atualizados.
        </InlineAlert>
      ) : null}
      {googleConectado ?<InlineAlert tone="success">Google Calendar conectado.</InlineAlert> : null}
      {slackConectado ? <InlineAlert tone="success">Slack conectado.</InlineAlert> : null}
      <div className="integracoes-lista">
        {servico === undefined || servico === 'github' ? <GithubIntegracaoCard /> : null}
        {servico === undefined || servico === 'google' ? <GoogleIntegracaoCard /> : null}
        {servico === undefined || servico === 'slack' ? <SlackIntegracaoCard /> : null}
        {servico === undefined || servico === 'notion' ? <NotionIntegracaoCard /> : null}
        {servico === undefined ? <IcalFeedCard /> : null}
        {servico === undefined ? (
          <section className="card integracao-card" aria-labelledby="integracao-mcp-titulo">
            <h2 id="integracao-mcp-titulo" className="integracao-card__titulo">
              Assistentes de IA (MCP)
            </h2>
            <p className="integracao-card__descricao">Deixe o Cursor, o Claude Code ou o Claude Desktop usar sua rotina.</p>
            <div className="integracao-card__acoes">
              <Link to="/perfil/integracoes/mcp" className="btn btn--secondary">
                Assistentes de IA (MCP)
              </Link>
            </div>
          </section>
        ) : null}
      </div>
    </main>
  )
}
