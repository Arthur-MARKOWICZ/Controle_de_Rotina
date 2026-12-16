import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'

import { InlineAlert } from '../../feedback/InlineAlert'
import { ApiError, redefinirSenha } from '../api/authApi'
import { AuthLayout } from '../components/AuthLayout'
import { CampoSenha } from '../components/CampoSenha'
import { focarPrimeiroInvalido, temErro } from '../components/focarPrimeiroInvalido'
import { isSenhaForte } from '../validation/senhaForte'

type Erros = { senha?: string; confirmacao?: string }

/** O token vem no fragmento (`#token=`) para não aparecer em log de acesso nem em Referer. */
function lerTokenDoFragmento(): string | null {
  const token = new URLSearchParams(window.location.hash.replace(/^#/, '')).get('token')
  return token?.trim() ? token.trim() : null
}

export function RedefinirSenhaPage() {
  const navigate = useNavigate()
  const [token] = useState(lerTokenDoFragmento)
  const [senha, setSenha] = useState('')
  const [confirmacao, setConfirmacao] = useState('')
  const [erros, setErros] = useState<Erros>({})
  const [erroGeral, setErroGeral] = useState<string | null>(null)
  const [linkInvalido, setLinkInvalido] = useState(token === null)
  const [enviando, setEnviando] = useState(false)
  const senhaRef = useRef<HTMLInputElement>(null)
  const confirmacaoRef = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (window.location.hash) {
      window.history.replaceState(window.history.state, '', window.location.pathname + window.location.search)
    }
  }, [])

  function mostrarErros(proximos: Erros) {
    setErros(proximos)
    focarPrimeiroInvalido([
      [proximos.senha, senhaRef],
      [proximos.confirmacao, confirmacaoRef],
    ])
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (enviando || token === null) {
      return
    }
    setErroGeral(null)

    const validacao: Erros = {
      senha: isSenhaForte(senha)
        ? undefined
        : 'Use uma senha forte: 8 a 72 caracteres, com maiúscula, minúscula, dígito e caractere especial.',
      confirmacao: senha === confirmacao ? undefined : 'As senhas não conferem.',
    }
    if (temErro(validacao)) {
      mostrarErros(validacao)
      return
    }
    setErros({})

    setEnviando(true)
    try {
      await redefinirSenha(token, senha)
      navigate('/login', { replace: true, state: { senhaRedefinida: true } })
    } catch (error) {
      if (error instanceof ApiError && error.status === 400 && error.title === 'Dados inválidos') {
        mostrarErros({ senha: error.message })
      } else if (error instanceof ApiError && error.status === 400) {
        setLinkInvalido(true)
      } else if (error instanceof ApiError && error.status === 429) {
        setErroGeral('Muitas tentativas. Aguarde um minuto e tente novamente.')
      } else {
        setErroGeral('Não foi possível redefinir a senha. Tente novamente.')
      }
    } finally {
      setEnviando(false)
    }
  }

  return (
    <AuthLayout
      titulo="Redefinir senha"
      subtitulo="Escolha uma senha nova para a sua conta."
      rodape={<Link to="/login">Voltar para o login</Link>}
    >
      {linkInvalido ? (
        <div className="auth-form">
          <InlineAlert>Este link é inválido ou expirou.</InlineAlert>
          <Link className="btn btn--primary" to="/esqueci-senha">
            Pedir novo link
          </Link>
        </div>
      ) : (
        <form className="auth-form" onSubmit={handleSubmit} noValidate>
          <CampoSenha
            ref={senhaRef}
            id="senha"
            label="Nova senha"
            value={senha}
            onChange={(valor) => {
              setSenha(valor)
              setErros((atual) => ({ ...atual, senha: undefined }))
            }}
            autoComplete="new-password"
            erro={erros.senha}
            required
            mostrarChecklist
          />

          <CampoSenha
            ref={confirmacaoRef}
            id="confirmacao"
            label="Confirmar senha"
            value={confirmacao}
            onChange={(valor) => {
              setConfirmacao(valor)
              setErros((atual) => ({ ...atual, confirmacao: undefined }))
            }}
            autoComplete="new-password"
            erro={erros.confirmacao}
            required
          />

          {erroGeral ? <InlineAlert>{erroGeral}</InlineAlert> : null}

          <button
            type="submit"
            className="btn btn--primary"
            disabled={enviando}
            aria-busy={enviando}
          >
            {enviando ? 'Salvando…' : 'Redefinir senha'}
          </button>
        </form>
      )}
    </AuthLayout>
  )
}
