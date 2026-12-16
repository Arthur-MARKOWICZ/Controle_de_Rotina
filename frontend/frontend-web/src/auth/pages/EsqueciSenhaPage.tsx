import { useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../../feedback/InlineAlert'
import { ApiError, esqueciSenha } from '../api/authApi'
import { AuthLayout } from '../components/AuthLayout'
import { CampoTexto } from '../components/CampoTexto'
import { isEmailValido } from '../validation/email'

export function EsqueciSenhaPage() {
  const [email, setEmail] = useState('')
  const [erroEmail, setErroEmail] = useState<string | undefined>()
  const [erroGeral, setErroGeral] = useState<string | null>(null)
  const [enviando, setEnviando] = useState(false)
  const [enviado, setEnviado] = useState(false)
  const emailRef = useRef<HTMLInputElement>(null)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (enviando) {
      return
    }
    setErroGeral(null)

    if (!isEmailValido(email)) {
      setErroEmail('Informe um email válido.')
      emailRef.current?.focus()
      return
    }
    setErroEmail(undefined)

    setEnviando(true)
    try {
      await esqueciSenha(email.trim())
      setEnviado(true)
    } catch (error) {
      setErroGeral(
        error instanceof ApiError && error.status === 429
          ? 'Muitas tentativas. Aguarde um minuto e tente novamente.'
          : 'Não foi possível enviar o pedido. Tente novamente.',
      )
    } finally {
      setEnviando(false)
    }
  }

  return (
    <AuthLayout
      titulo="Esqueci a senha"
      subtitulo="Informe seu email para receber um link de redefinição."
      rodape={<Link to="/login">Voltar para o login</Link>}
    >
      {enviado ? (
        <InlineAlert tone="success">
          Se o e-mail tiver conta, enviamos um link para redefinir a senha. Ele vale por 30 minutos.
        </InlineAlert>
      ) : (
        <form className="auth-form" onSubmit={handleSubmit} noValidate>
          <CampoTexto
            ref={emailRef}
            id="email"
            label="Email"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(valor) => {
              setEmail(valor)
              setErroEmail(undefined)
            }}
            erro={erroEmail}
            required
          />

          {erroGeral ? <InlineAlert>{erroGeral}</InlineAlert> : null}

          <button
            type="submit"
            className="btn btn--primary"
            disabled={enviando}
            aria-busy={enviando}
          >
            {enviando ? 'Enviando…' : 'Enviar link'}
          </button>
        </form>
      )}
    </AuthLayout>
  )
}
