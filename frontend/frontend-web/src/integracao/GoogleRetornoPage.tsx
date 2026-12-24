import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { confirmarConexaoGoogle } from './integracaoGoogleApi'

function mensagemDe(error: unknown): string {
  if (error instanceof ApiError && error.status === 409) {
    return 'Já existe uma conexão com o Google.'
  }
  const mensagem = error instanceof Error ? error.message : ''
  return mensagem || 'Não foi possível concluir a conexão com o Google.'
}

/** /perfil/integracoes/google/retorno: redirect do consentimento. Confirma uma vez e volta às integrações. */
export function GoogleRetornoPage() {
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
    confirmarConexaoGoogle(code, state)
      .then(() => navigate('/perfil/integracoes', { replace: true, state: { googleConectado: true } }))
      .catch((error: unknown) => setFalha(mensagemDe(error)))
  }, [code, state, parametrosValidos, navigate])

  const erro = recusado
    ? 'Você não autorizou o acesso ao Google Calendar.'
    : !parametrosValidos
      ? 'Retorno inválido do Google. Tente conectar de novo.'
      : falha

  return (
    <main className="integracoes-page">
      <PageHeader ajudaSecao="integracoes" title="Conectando o Google Calendar" />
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
