import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../../feedback/InlineAlert'
import { ApiError, confirmarEmail } from '../api/authApi'
import { AuthLayout } from '../components/AuthLayout'

/** O token vem no fragmento (`#token=`) para não aparecer em log de acesso nem em Referer. */
function lerTokenDoFragmento(): string | null {
  const token = new URLSearchParams(window.location.hash.replace(/^#/, '')).get('token')
  return token?.trim() ? token.trim() : null
}

/** Só confirma no clique: abrir o link (ou um leitor de e-mail abrir por você) não muda nada. */
export function ConfirmarEmailPage() {
  const [token] = useState(lerTokenDoFragmento)
  const [erro, setErro] = useState<string | null>(null)
  const [linkInvalido, setLinkInvalido] = useState(token === null)
  const [confirmado, setConfirmado] = useState(false)
  const [enviando, setEnviando] = useState(false)

  useEffect(() => {
    if (window.location.hash) {
      window.history.replaceState(window.history.state, '', window.location.pathname + window.location.search)
    }
  }, [])

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (enviando || token === null) {
      return
    }
    setErro(null)
    setEnviando(true)
    try {
      await confirmarEmail(token)
      setConfirmado(true)
    } catch (error) {
      if (error instanceof ApiError && error.status === 400) {
        setLinkInvalido(true)
      } else if (error instanceof ApiError && error.status === 429) {
        setErro('Muitas tentativas. Aguarde um minuto e tente novamente.')
      } else {
        setErro('Não foi possível confirmar agora. Tente novamente.')
      }
    } finally {
      setEnviando(false)
    }
  }

  function conteudo() {
    if (confirmado) {
      return (
        <div className="auth-form">
          <InlineAlert tone="success">E-mail confirmado.</InlineAlert>
          <Link className="btn btn--primary" to="/">
            Continuar
          </Link>
        </div>
      )
    }
    if (linkInvalido) {
      return (
        <div className="auth-form">
          <InlineAlert>Este link é inválido ou expirou.</InlineAlert>
          <p>Para pedir outro, entre na sua conta e use “Reenviar” no aviso de e-mail.</p>
        </div>
      )
    }
    return (
      <form className="auth-form" onSubmit={handleSubmit}>
        {erro ? <InlineAlert>{erro}</InlineAlert> : null}
        <button type="submit" className="btn btn--primary" disabled={enviando} aria-busy={enviando}>
          {enviando ? 'Confirmando…' : 'Confirmar e-mail'}
        </button>
      </form>
    )
  }

  return (
    <AuthLayout
      titulo="Confirmar e-mail"
      subtitulo="Confirme que este endereço é seu."
      rodape={<Link to="/login">Voltar para o login</Link>}
    >
      {conteudo()}
    </AuthLayout>
  )
}
