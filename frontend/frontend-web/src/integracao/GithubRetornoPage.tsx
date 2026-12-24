import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { confirmarInstalacaoGithub, pedirUrlInstalacaoGithub } from './integracaoGithubApi'
import { irParaUrlExterna } from './navegacaoExterna'

const TITULO_STATE_INVALIDO = 'State inválido'
const TITULO_INSTALACAO_DE_OUTRO = 'Instalação já conectada'

type Falha = { mensagem: string; podeTentarDeNovo: boolean }

function falhaDe(error: unknown): Falha {
  if (error instanceof ApiError && error.title === TITULO_STATE_INVALIDO) {
    return { mensagem: 'O link de conexão expirou. Tente conectar de novo.', podeTentarDeNovo: true }
  }
  if (error instanceof ApiError && error.title === TITULO_INSTALACAO_DE_OUTRO) {
    return {
      mensagem: 'Essa instalação do GitHub já está ligada a outro usuário.',
      podeTentarDeNovo: false,
    }
  }
  const mensagem = error instanceof Error && error.message ? error.message : ''
  return { mensagem: mensagem || 'Não foi possível concluir a conexão com o GitHub.', podeTentarDeNovo: true }
}

/** /perfil/integracoes/github/retorno: Setup URL do GitHub App. Confirma uma vez e volta às integrações. */
export function GithubRetornoPage() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const enviadoRef = useRef(false)
  const [falha, setFalha] = useState<Falha | null>(null)
  const [reabrindo, setReabrindo] = useState(false)

  const installationId = Number(params.get('installation_id'))
  const state = params.get('state') ?? ''
  const idValido = Number.isSafeInteger(installationId) && installationId > 0
  const parametrosValidos = idValido && state.trim() !== ''
  // Ao liberar ou retirar repositórios no GitHub, ele volta aqui com setup_action=update e sem state:
  // a instalação já está ligada à conta, então não há o que confirmar.
  const ehAtualizacao = idValido && state.trim() === '' && params.get('setup_action') === 'update'

  useEffect(() => {
    if (ehAtualizacao) {
      navigate('/perfil/integracoes', { replace: true, state: { atualizado: true } })
      return
    }
    if (!parametrosValidos || enviadoRef.current) {
      return
    }
    enviadoRef.current = true
    confirmarInstalacaoGithub(installationId, state)
      .then(() => navigate('/perfil/integracoes', { replace: true, state: { conectado: true } }))
      .catch((error: unknown) => setFalha(falhaDe(error)))
  }, [installationId, state, parametrosValidos, ehAtualizacao, navigate])

  async function tentarDeNovo() {
    setReabrindo(true)
    try {
      irParaUrlExterna(await pedirUrlInstalacaoGithub())
    } catch (error) {
      setFalha({ ...falhaDe(error), podeTentarDeNovo: false })
      setReabrindo(false)
    }
  }

  const erro = parametrosValidos || ehAtualizacao
    ? falha
    : { mensagem: 'Não foi possível concluir a conexão com o GitHub.', podeTentarDeNovo: true }

  return (
    <main className="integracoes-page">
      <PageHeader ajudaSecao="integracoes" title="Conectando o GitHub" />
      {erro ? (
        <div className="integracao-card__acoes">
          <InlineAlert>{erro.mensagem}</InlineAlert>
          {erro.podeTentarDeNovo ? (
            <button
              type="button"
              className="btn btn--primary"
              onClick={() => void tentarDeNovo()}
              disabled={reabrindo}
              aria-busy={reabrindo}
            >
              Conectar de novo
            </button>
          ) : null}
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
