import { useEffect, useMemo, useRef, useState, type MouseEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'

import { useAuth } from '../auth/session/AuthContext'
import { LogoRotina } from '../brand/LogoRotina'
import { filtrarSecoesAjuda, type AjudaSecao } from './conteudoAjuda'
import { useViewportEstreita } from './useViewportEstreita'

function SecaoAjuda({ secao }: { secao: AjudaSecao }) {
  return (
    <section id={secao.id} className="ajuda-secao" aria-labelledby={`${secao.id}-titulo`}>
      <h2 id={`${secao.id}-titulo`} tabIndex={-1}>
        {secao.titulo}
      </h2>
      <h3>O que é</h3>
      <p>{secao.oQueE}</p>
      <h3>Como usar melhor</h3>
      <ul>
        {secao.comoUsar.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
      {secao.atencao ? (
        <>
          <h3>Dica / Atenção</h3>
          <p className="ajuda-secao__atencao">{secao.atencao}</p>
        </>
      ) : null}
      {secao.subtopicos?.map((sub) => (
        <div key={sub.id} id={`${secao.id}-${sub.id}`} className="ajuda-secao__sub">
          <h3>{sub.titulo}</h3>
          <p>{sub.texto}</p>
        </div>
      ))}
    </section>
  )
}

function idDoHash(hash: string): string {
  return hash.replace(/^#/, '')
}

function focarSecaoAjuda(id: string) {
  if (!id) {
    return
  }
  const alvo = document.getElementById(id)
  if (!alvo) {
    return
  }
  alvo.scrollIntoView({ block: 'start' })
  const titulo = alvo.matches('h2') ? alvo : alvo.querySelector('h2')
  if (titulo instanceof HTMLElement) {
    titulo.focus()
  }
}

function agendarFocoSecao(id: string): number {
  return requestAnimationFrame(() => focarSecaoAjuda(id))
}

function IndiceAjuda({
  secoes,
  recolhido,
}: {
  secoes: AjudaSecao[]
  recolhido: boolean
}) {
  const navigate = useNavigate()
  const location = useLocation()
  const quadroFoco = useRef<number | null>(null)

  useEffect(() => {
    return () => {
      if (quadroFoco.current != null) {
        cancelAnimationFrame(quadroFoco.current)
      }
    }
  }, [])

  function irParaSecao(event: MouseEvent<HTMLAnchorElement>, id: string) {
    event.preventDefault()
    if (idDoHash(location.hash) !== id) {
      navigate({ pathname: '/ajuda', hash: id })
    }
    focarSecaoAjuda(id)
    if (quadroFoco.current != null) {
      cancelAnimationFrame(quadroFoco.current)
    }
    quadroFoco.current = agendarFocoSecao(id)
  }

  const lista = (
    <nav aria-label="Seções da ajuda">
      <ul className="ajuda-indice__lista">
        {secoes.map((secao) => (
          <li key={secao.id}>
            <Link
              to={{ pathname: '/ajuda', hash: secao.id }}
              onClick={(event) => irParaSecao(event, secao.id)}
            >
              {secao.titulo}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  )

  if (recolhido) {
    return (
      <details className="ajuda-indice ajuda-indice--recolhido">
        <summary>Ir para uma seção</summary>
        {lista}
      </details>
    )
  }

  return <aside className="ajuda-indice ajuda-indice--lateral">{lista}</aside>
}

/** Central de ajuda pública: mesma família visual das páginas legais, com índice e filtro. */
export function AjudaPage() {
  const { isAuthenticated } = useAuth()
  const location = useLocation()
  const estreita = useViewportEstreita(900)
  const [filtro, setFiltro] = useState('')
  const secoes = useMemo(() => filtrarSecoesAjuda(filtro), [filtro])

  useEffect(() => {
    const id = idDoHash(location.hash)
    if (!id) {
      return
    }
    focarSecaoAjuda(id)
    const quadro = requestAnimationFrame(() => focarSecaoAjuda(id))
    return () => cancelAnimationFrame(quadro)
  }, [location.hash])

  return (
    <main className="ajuda-page">
      <header className="legal-page__topo ajuda-page__topo">
        <Link to="/" className="auth-marca__nome">
          <LogoRotina />
          Rotina
        </Link>
        {isAuthenticated ? (
          <Link to="/tarefas">Voltar ao app</Link>
        ) : (
          <Link to="/login">Entrar</Link>
        )}
      </header>

      <div className="ajuda-page__corpo">
        <h1>Ajuda</h1>
        <p className="ajuda-page__intro">
          Como usar o Rotina: o plano é uma sugestão que você revisa e aprova.
        </p>

        <label className="field ajuda-page__filtro">
          <span className="visually-hidden">Filtrar tópicos da ajuda...</span>
          <input
            type="search"
            value={filtro}
            onChange={(event) => setFiltro(event.target.value)}
            placeholder="Filtrar tópicos da ajuda..."
            aria-label="Filtrar tópicos da ajuda..."
          />
        </label>

        {secoes.length === 0 ? (
          <div className="ajuda-page__vazio" role="status">
            <p>Nenhuma seção corresponde ao filtro.</p>
            <button type="button" className="btn btn--secondary" onClick={() => setFiltro('')}>
              Limpar filtro
            </button>
          </div>
        ) : (
          <div className="ajuda-page__layout">
            <IndiceAjuda secoes={secoes} recolhido={estreita} />
            <div className="ajuda-page__conteudo">
              {secoes.map((secao) => (
                <SecaoAjuda key={secao.id} secao={secao} />
              ))}
            </div>
          </div>
        )}
      </div>

      <footer className="legal-page__rodape">
        <Link to="/ajuda">Ajuda</Link> · <Link to="/privacidade">Privacidade</Link> ·{' '}
        <Link to="/termos">Termos de uso</Link>
      </footer>
    </main>
  )
}
