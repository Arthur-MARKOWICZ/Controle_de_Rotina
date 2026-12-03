import { ArrowLeftIcon } from '@phosphor-icons/react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

import { InlineAlert } from '../../../feedback/InlineAlert'
import { Skeleton } from '../../../feedback/Skeleton'
import { PageHeader } from '../../../layout/PageHeader'

type Props = {
  titulo: string
  descricao: string
  carregando?: boolean
  erro?: string | null
  children: ReactNode
}

/** Moldura das páginas de /perfil/*: título, volta ao hub e estados de carga/erro. */
export function PerfilSubpagina({ titulo, descricao, carregando = false, erro = null, children }: Props) {
  return (
    <main className="perfil-page perfil-page--sub">
      <PageHeader
        title={titulo}
        description={descricao}
        actions={
          <Link to="/perfil" className="btn btn--ghost">
            <ArrowLeftIcon aria-hidden />
            Voltar ao perfil
          </Link>
        }
      />
      {carregando ? <Skeleton variant="perfil-secoes" /> : erro ? <InlineAlert>{erro}</InlineAlert> : children}
    </main>
  )
}
