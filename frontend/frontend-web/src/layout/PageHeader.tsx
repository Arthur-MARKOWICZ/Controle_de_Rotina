import type { ReactNode } from 'react'
import { Link, type To } from 'react-router-dom'

import { AjudaContextual } from '../ajuda/AjudaContextual'
import type { AjudaSecaoId } from '../ajuda/conteudoAjuda'

type Props = {
  title: string
  description?: ReactNode
  actions?: ReactNode
  /** Link "Voltar" no topo (páginas de detalhe). */
  voltar?: { to: To; rotulo: string } | { onClick: () => void; rotulo: string }
  /** Badges de status ao lado do título. */
  badges?: ReactNode
  /** Cartão de destaque com a métrica-chave da entidade. */
  destaque?: ReactNode
  /** Menu ⋯ com as ações secundárias (ver `MenuAcoes`). */
  menu?: ReactNode
  /** Seção da central de ajuda; o gatilho fica ao lado do título. */
  ajudaSecao?: AjudaSecaoId
}

export function PageHeader({
  title,
  description,
  actions,
  voltar,
  badges,
  destaque,
  menu,
  ajudaSecao,
}: Props) {
  const temAcoes = Boolean(actions || menu)
  const ajuda = ajudaSecao ? <AjudaContextual secao={ajudaSecao} tituloTela={title} /> : null
  const tituloNaLinha = Boolean(badges || ajuda)
  return (
    <header className={destaque ? 'page-header page-header--detalhe' : 'page-header'}>
      {voltar && 'to' in voltar ? (
        <Link to={voltar.to} className="page-header__voltar">
          ← {voltar.rotulo}
        </Link>
      ) : null}
      {voltar && 'onClick' in voltar ? (
        <button type="button" className="page-header__voltar page-header__voltar--botao" onClick={voltar.onClick}>
          ← {voltar.rotulo}
        </button>
      ) : null}
      <div className="page-header__texto">
        {tituloNaLinha ? (
          <div className="page-header__titulo-linha">
            <h1 className="page-header__titulo">{title}</h1>
            {ajuda}
            {badges ? <div className="page-header__badges">{badges}</div> : null}
          </div>
        ) : (
          <h1 className="page-header__titulo">{title}</h1>
        )}
        {description ? <p className="page-header__descricao">{description}</p> : null}
        {destaque ? <div className="page-header__destaque">{destaque}</div> : null}
      </div>
      {temAcoes ? (
        <div className="page-header__acoes">
          {actions}
          {menu}
        </div>
      ) : null}
    </header>
  )
}
