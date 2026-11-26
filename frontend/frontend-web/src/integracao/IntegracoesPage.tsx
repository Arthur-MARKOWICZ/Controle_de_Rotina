import { ArrowLeftIcon } from '@phosphor-icons/react'
import { Link, useLocation } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { GithubIntegracaoCard } from './GithubIntegracaoCard'

type EstadoNavegacao = { conectado?: boolean } | null

/** /perfil/integracoes: um card por serviço externo. */
export function IntegracoesPage() {
  const location = useLocation()
  const conectado = (location.state as EstadoNavegacao)?.conectado === true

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
      <div className="integracoes-lista">
        <GithubIntegracaoCard />
      </div>
    </main>
  )
}
