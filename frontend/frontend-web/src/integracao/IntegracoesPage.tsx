import { ArrowLeftIcon } from '@phosphor-icons/react'
import { Link, useLocation } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { GithubIntegracaoCard } from './GithubIntegracaoCard'
import { GoogleIntegracaoCard } from './GoogleIntegracaoCard'

type EstadoNavegacao = { conectado?: boolean; googleConectado?: boolean } | null

/** /perfil/integracoes: um card por serviço externo. */
export function IntegracoesPage({ servico }: { servico?: 'github' | 'google' }) {
  const location = useLocation()
  const estado = location.state as EstadoNavegacao
  const conectado = estado?.conectado === true
  const googleConectado = estado?.googleConectado === true

  return (
    <main className="integracoes-page">
      <PageHeader
        title="Integrações"
        description="Conecte o app a outros serviços."
        actions={
          <Link to="/perfil" className="btn btn--ghost">
            <ArrowLeftIcon aria-hidden />
            Voltar ao perfil
          </Link>
        }
      />
      {conectado ? <InlineAlert tone="success">GitHub conectado.</InlineAlert> : null}
      {googleConectado ? <InlineAlert tone="success">Google Calendar conectado.</InlineAlert> : null}
      <div className="integracoes-lista">
        {servico !== 'google' ? <GithubIntegracaoCard /> : null}
        {servico !== 'github' ? <GoogleIntegracaoCard /> : null}
      </div>
    </main>
  )
}
