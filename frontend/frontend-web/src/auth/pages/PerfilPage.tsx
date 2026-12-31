import {
  CaretRightIcon,
  DatabaseIcon,
  LightningIcon,
  PaletteIcon,
  SignOutIcon,
  UserIcon,
  LockKeyIcon,
  type Icon,
} from '@phosphor-icons/react'
import { Link } from 'react-router-dom'

import { Skeleton } from '../../feedback/Skeleton'
import { InlineAlert } from '../../feedback/InlineAlert'
import { PageHeader } from '../../layout/PageHeader'
import { useAuth } from '../session/AuthContext'
import { progressoDe, useMe } from './perfil/usePerfil'

function Atalho({ to, titulo, texto, Icon }: { to: string; titulo: string; texto: string; Icon: Icon }) {
  return (
    <Link to={to} className="card perfil-atalho">
      <Icon aria-hidden className="perfil-atalho__icone" />
      <h2 className="perfil-atalho__titulo">{titulo}</h2>
      <p className="perfil-card__descricao">{texto}</p>
      <CaretRightIcon aria-hidden className="perfil-atalho__seta" />
    </Link>
  )
}

/** /perfil: hub com um cartão por assunto; cada um abre sua página. */
export function PerfilPage() {
  const { logout } = useAuth()
  const { me, carregando, erro } = useMe()
  const p = me ? progressoDe(me) : null
  const pct = p && p.xpParaProximoNivel > 0 ? Math.min(100, Math.round((p.xpNoNivel / p.xpParaProximoNivel) * 100)) : 0

  return (
    <main className="perfil-page">
      <PageHeader
        ajudaSecao="perfil"
        title="Meu perfil"
        description="Escolha o que quer ver ou ajustar."
        actions={
          <button type="button" className="btn btn--ghost btn--danger" onClick={() => void logout()}>
            <SignOutIcon aria-hidden />
            Sair
          </button>
        }
      />
      {carregando ? <Skeleton variant="perfil-secoes" /> : null}
      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
      {me && p ? (
        <>
          <section className="card perfil-identidade" aria-label="Você">
            <span className="perfil-identidade__avatar" aria-hidden>
              {me.nome.trim().charAt(0).toUpperCase()}
            </span>
            <div>
              <p className="perfil-identidade__nome">{me.nome}</p>
              <p className="perfil-card__descricao perfil-identidade__email">{me.email}</p>
            </div>
          </section>
          <div className="perfil-atalhos">
            <Atalho to="/perfil/conta" titulo="Conta" texto="Nome e email." Icon={UserIcon} />
            <Atalho to="/perfil/seguranca" titulo="Segurança" texto="Alterar a senha e ver sessões ativas." Icon={LockKeyIcon} />
            <Atalho to="/perfil/aparencia" titulo="Aparência" texto="Tema claro, escuro ou do sistema." Icon={PaletteIcon} />
            <Link to="/perfil/xp" className="card perfil-atalho perfil-atalho--xp">
              <LightningIcon aria-hidden weight="fill" className="perfil-atalho__icone" />
              <h2 className="perfil-atalho__titulo">Progresso e XP</h2>
              <p className="perfil-card__descricao">
                Nível {p.nivel} · faltam {Math.max(0, p.xpParaProximoNivel - p.xpNoNivel)} XP
              </p>
              <div className="perfil-xp__track" role="img" aria-label={`${pct}% do nível ${p.nivel}`}>
                <div className="perfil-xp__fill" style={{ width: `${pct}%` }} />
              </div>
              <CaretRightIcon aria-hidden className="perfil-atalho__seta" />
            </Link>
            <Atalho to="/perfil/dados" titulo="Seus dados" texto="Exportar ou excluir a conta." Icon={DatabaseIcon} />
          </div>
        </>
      ) : null}
    </main>
  )
}
