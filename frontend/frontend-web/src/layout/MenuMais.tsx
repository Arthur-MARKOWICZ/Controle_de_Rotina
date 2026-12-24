import {
  CalendarBlankIcon,
  ChartLineUpIcon,
  ClipboardTextIcon,
  DotsThreeIcon,
  FlagIcon,
  GaugeIcon,
  QuestionIcon,
  SignOutIcon,
  TagIcon,
  TrayIcon,
  UserCircleIcon,
} from '@phosphor-icons/react'
import { useEffect, useRef, useState } from 'react'
import { NavLink } from 'react-router-dom'

import { useAuth } from '../auth/session/AuthContext'
import { useSugestoesPendentes } from '../integracao/SugestoesPendentesContext'
import { ThemePreferenceField } from '../theme/ThemePreferenceField'

const ITENS = [
  { to: '/sugestoes', label: 'Sugestões', Icon: TrayIcon, badgeKey: 'sugestoes' as const },
  { to: '/objetivos', label: 'Objetivos', Icon: FlagIcon },
  { to: '/capacidade', label: 'Capacidade', Icon: GaugeIcon },
  { to: '/calendario', label: 'Calendário', Icon: CalendarBlankIcon },
  { to: '/historico', label: 'Histórico', Icon: ChartLineUpIcon },
  { to: '/revisao', label: 'Revisão da semana', Icon: ClipboardTextIcon },
  { to: '/tags', label: 'Tags', Icon: TagIcon },
  { to: '/perfil', label: 'Perfil', Icon: UserCircleIcon },
  { to: '/ajuda', label: 'Ajuda', Icon: QuestionIcon },
]

/** Bottom bar (< 640px): destinos que não cabem nela, em sheet ancorado embaixo. */
export function MenuMais() {
  const { logout } = useAuth()
  const { pendentesCount, atualizarContagem } = useSugestoesPendentes()
  const [aberto, setAberto] = useState(false)
  const gatilhoRef = useRef<HTMLButtonElement>(null)
  const dialogRef = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = dialogRef.current
    if (aberto && dialog && !dialog.open) {
      dialog.showModal()
    }
  }, [aberto])

  useEffect(() => {
    if (aberto) {
      void atualizarContagem()
    }
  }, [aberto, atualizarContagem])

  function fechar() {
    setAberto(false)
    gatilhoRef.current?.focus()
  }

  return (
    <>
      <button
        ref={gatilhoRef}
        type="button"
        className="app-shell__link app-shell__mais"
        aria-haspopup="dialog"
        aria-expanded={aberto}
        onClick={() => setAberto(true)}
      >
        <DotsThreeIcon aria-hidden />
        <span>Mais</span>
      </button>
      {aberto ? (
        <dialog
          ref={dialogRef}
          className="sheet"
          aria-label="Mais opções"
          onCancel={(event) => {
            event.preventDefault()
            fechar()
          }}
          onKeyDown={(event) => {
            if (event.key === 'Escape') {
              event.preventDefault()
              fechar()
            }
          }}
          onClick={(event) => {
            if (event.target === event.currentTarget) {
              fechar()
            }
          }}
        >
          <div className="sheet__corpo">
            <nav aria-label="Mais destinos" className="sheet__nav">
              {ITENS.map(({ to, label, Icon, badgeKey }) => (
                <NavLink key={to} to={to} className="sheet__item" onClick={() => setAberto(false)}>
                  <Icon aria-hidden />
                  <span className="sheet__item-rotulo">{label}</span>
                  {badgeKey === 'sugestoes' && pendentesCount != null && pendentesCount > 0 ? (
                    <span className="badge sheet__badge" aria-label={`${pendentesCount} pendentes`}>
                      {pendentesCount}
                    </span>
                  ) : null}
                </NavLink>
              ))}
            </nav>
            <ThemePreferenceField />
            <button
              type="button"
              className="sheet__item sheet__item--sair"
              onClick={() => void logout()}
            >
              <SignOutIcon aria-hidden />
              Sair
            </button>
          </div>
        </dialog>
      ) : null}
    </>
  )
}
