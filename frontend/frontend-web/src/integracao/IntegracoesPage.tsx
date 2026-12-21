import { ArrowLeftIcon } from '@phosphor-icons/react'
import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'

import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { GithubIntegracaoCard } from './GithubIntegracaoCard'
import { GoogleIntegracaoCard } from './GoogleIntegracaoCard'

type EstadoNavegacao = { conectado?: boolean; atualizado?: boolean; googleConectado?: boolean } | null

/** /perfil/integracoes: um card por serviço externo. */
export function IntegracoesPage({ servico }: { servico?: 'github' | 'google' }) {
  const location = useLocation()
  const estado = location.state as EstadoNavegacao
  const conectado = estado?.conectado === true
  const googleConectado = estado?.googleConectado === true
  const atualizado = estado?.atualizado === true
  const [avisoGithubFechado, setAvisoGithubFechado] = useState(false)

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
      <div className="integracoes-lista">
        {servico !== 'google' ? <GithubIntegracaoCard /> : null}
        {servico !== 'github' ? <GoogleIntegracaoCard /> : null}
      </div>
    </main>
  )
}
