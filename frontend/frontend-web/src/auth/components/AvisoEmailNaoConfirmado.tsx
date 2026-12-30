import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../../feedback/InlineAlert'
import { aoMudarConta } from '../api/contaEventos'
import { ApiError, type UsuarioResponse } from '../api/authApi'
import { buscarMe, reenviarVerificacao } from '../api/meApi'

/** Guarda o endereço dispensado: trocar de e-mail faz o aviso voltar. */
const CHAVE_DISPENSADO = 'aviso-email-dispensado'

/** Aviso não bloqueante das telas autenticadas. Sem conseguir ler a conta, não mostra nada. */
export function AvisoEmailNaoConfirmado() {
  const [conta, setConta] = useState<UsuarioResponse | null>(null)
  const [dispensado, setDispensado] = useState(() => sessionStorage.getItem(CHAVE_DISPENSADO))
  const [enviando, setEnviando] = useState(false)
  const [resultado, setResultado] = useState<{ email: string; erro: boolean; texto: string } | null>(null)

  useEffect(() => {
    let ativo = true
    const cancelar = aoMudarConta(setConta)
    function consultar() {
      buscarMe()
        .then((dados) => ativo && setConta(dados))
        // Mantém o último estado conhecido.
        .catch(() => undefined)
    }
    consultar()
    // Quem confirmou em outra aba volta para esta.
    window.addEventListener('focus', consultar)
    return () => {
      ativo = false
      cancelar()
      window.removeEventListener('focus', consultar)
    }
  }, [])

  if (conta?.emailVerificado !== false || conta.email === dispensado) {
    return null
  }
  const { email } = conta

  async function reenviar() {
    setResultado(null)
    setEnviando(true)
    try {
      await reenviarVerificacao()
      setResultado({ email, erro: false, texto: 'Link de confirmação enviado.' })
    } catch (error) {
      const texto =
        error instanceof ApiError && error.status === 429
          ? 'Muitas tentativas. Aguarde um pouco antes de reenviar.'
          : 'Não foi possível reenviar. Tente novamente.'
      setResultado({ email, erro: true, texto })
    } finally {
      setEnviando(false)
    }
  }

  function dispensar() {
    sessionStorage.setItem(CHAVE_DISPENSADO, email)
    setDispensado(email)
  }

  return (
    <aside className="aviso-email" aria-label="Confirmação de e-mail">
      <p className="aviso-email__texto">
        Confirme o seu e-mail: <strong>{email}</strong> ainda não foi confirmado.
      </p>
      <div className="aviso-email__acoes">
        <button
          type="button"
          className="btn btn--secondary btn--sm"
          disabled={enviando}
          aria-busy={enviando}
          onClick={() => void reenviar()}
        >
          Reenviar
        </button>
        <Link className="btn btn--ghost btn--sm" to="/perfil/conta">
          Corrigir e-mail
        </Link>
        <button type="button" className="btn btn--ghost btn--sm" onClick={dispensar}>
          Dispensar
        </button>
      </div>
      {resultado?.email === email ? (
        <InlineAlert tone={resultado.erro ? 'error' : 'success'}>{resultado.texto}</InlineAlert>
      ) : null}
    </aside>
  )
}
