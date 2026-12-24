import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { confirmarConexaoSlack } from './integracaoSlackApi'

function mensagemDe(error: unknown): string {
  if (error instanceof ApiError && error.status === 409) {
    return 'Já existe uma conexão com o Slack.'
  }
  const mensagem = error instanceof Error ? error.message : ''
  return mensagem || 'Não foi possível concluir a conexão com o Slack.'
}

/** /perfil/integracoes/slack/retorno: redirect da autorização. Confirma uma vez e volta às integrações. */
export function SlackRetornoPage() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const enviadoRef = useRef(false)
  const [falha, setFalha] = useState<string | null>(null)

  const recusado = params.get('error') !== null
  const code = params.get('code') ?? ''
  const state = params.get('state') ?? ''
  const parametrosValidos = !recusado && code.trim() !== '' && state.trim() !== ''

  useEffect(() => {
    if (!parametrosValidos || enviadoRef.current) {
      return
    }
    enviadoRef.current = true
    confirmarConexaoSlack(code, state)
      .then(() => navigate('/perfil/integracoes', { replace: true, state: { slackConectado: true } }))
      .catch((error: unknown) => setFalha(mensagemDe(error)))
  }, [code, state, parametrosValidos, navigate])

  const erro = recusado
    ? 'Você não autorizou o acesso ao Slack.'
    : !parametrosValidos
      ? 'Retorno inválido do Slack. Tente conectar de novo.'
      : falha

  return (
    <main className="integracoes-page">
      <PageHeader ajudaSecao="integracoes" title="Conectando o Slack" />
      {erro ? (
        <div className="integracao-card__acoes">
          <InlineAlert>{erro}</InlineAlert>
          <Link to="/perfil/integracoes" className="btn btn--ghost">
            Voltar às integrações
          </Link>
        </div>
      ) : (
        <p className="integracao-card__status" role="status">
          Concluindo a conexão…
        </p>
      )}
    </main>
  )
}
