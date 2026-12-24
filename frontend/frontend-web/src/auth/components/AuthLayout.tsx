import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

import { LogoRotina } from '../../brand/LogoRotina'

const PROPOSTA_VALOR = 'Diga o que precisa fazer; o plano do dia sai pronto.'

type Props = {
  titulo: string
  subtitulo: string
  rodape: ReactNode
  children: ReactNode
}

export function AuthLayout({ titulo, subtitulo, rodape, children }: Props) {
  return (
    <main className="auth-page">
      <div className="auth-marca">
        <p className="auth-marca__nome">
          <LogoRotina />
          Rotina
        </p>
        <p className="auth-marca__frase">{PROPOSTA_VALOR}</p>
      </div>

      <div className="auth-conteudo">
        <section className="auth-panel card" aria-labelledby="auth-titulo">
          <h1 id="auth-titulo">{titulo}</h1>
          <p className="auth-subtitle">{subtitulo}</p>
          {children}
          <p className="auth-footer">{rodape}</p>
          <p className="auth-footer auth-footer--legal">
            <Link to="/ajuda">Ajuda</Link> · <Link to="/privacidade">Privacidade</Link> ·{' '}
            <Link to="/termos">Termos de uso</Link>
          </p>
        </section>
      </div>
    </main>
  )
}
