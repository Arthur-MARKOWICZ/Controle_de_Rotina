import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

import { LogoRotina } from '../brand/LogoRotina'

type Props = {
  titulo: string
  atualizadoEm: string
  children: ReactNode
}

/** Layout das páginas públicas (sem login) exigidas pelo Google e pelo GitHub: privacidade e termos. */
export function PaginaLegal({ titulo, atualizadoEm, children }: Props) {
  return (
    <main className="legal-page">
      <header className="legal-page__topo">
        <Link to="/" className="auth-marca__nome">
          <LogoRotina />
          Rotina
        </Link>
      </header>
      <article className="legal-page__conteudo card">
        <h1>{titulo}</h1>
        <p className="legal-page__data">Atualizado em {atualizadoEm}</p>
        {children}
      </article>
      <footer className="legal-page__rodape">
        <Link to="/ajuda">Ajuda</Link> · <Link to="/privacidade">Privacidade</Link> ·{' '}
        <Link to="/termos">Termos de uso</Link>
      </footer>
    </main>
  )
}
