import { CalendarBlankIcon, CaretDownIcon, GithubLogoIcon, NotebookIcon, PlugsIcon, RobotIcon, SlackLogoIcon } from '@phosphor-icons/react'
import { useEffect, useState } from 'react'
import { NavLink, useLocation } from 'react-router-dom'

import { buscarStatusGithub } from '../integracao/integracaoGithubApi'
import { buscarStatusGoogle } from '../integracao/integracaoGoogleApi'
import { buscarStatusNotion } from '../integracao/integracaoNotionApi'
import { buscarStatusSlack } from '../integracao/integracaoSlackApi'

type Conectado = boolean | null // null = ainda não sabemos

/** Sidebar: grupo expansível de integrações, com bolinha de status (verde = conectado). */
export function MenuIntegracoes() {
  const { pathname } = useLocation()
  const naSecao = pathname.startsWith('/perfil/integracoes')
  const [aberto, setAberto] = useState(naSecao)
  const [github, setGithub] = useState<Conectado>(null)
  const [google, setGoogle] = useState<Conectado>(null)

  const [slack, setSlack] = useState<Conectado>(null)
  const [notion, setNotion] = useState<Conectado>(null)

  useEffect(() => {
    if (naSecao) setAberto(true)
  }, [naSecao])

  useEffect(() => {
    buscarStatusGithub().then((s) => setGithub(s.conectado), () => setGithub(null))
    buscarStatusGoogle().then((s) => setGoogle(s.conectado), () => setGoogle(null))
    buscarStatusSlack().then((s) => setSlack(s.conectado), () => setSlack(null))
    buscarStatusNotion().then((s) => setNotion(s.conectado), () => setNotion(null))
    // refaz ao sair de uma página de retorno/conexão
  }, [pathname])

  const itens = [
    { to: '/perfil/integracoes/github', label: 'GitHub', Icon: GithubLogoIcon, conectado: github },
    { to: '/perfil/integracoes/google', label: 'Google Calendar', Icon: CalendarBlankIcon, conectado: google },
    { to: '/perfil/integracoes/slack', label: 'Slack', Icon: SlackLogoIcon, conectado: slack },
    { to: '/perfil/integracoes/notion', label: 'Notion', Icon: NotebookIcon, conectado: notion },
    { to: '/perfil/integracoes/mcp', label: 'MCP', Icon: RobotIcon },
  ]

  return (
    <div className="app-shell__nav-grupo" role="group" aria-label="Integrações">
      <button
        type="button"
        className="app-shell__link menu-integracoes__gatilho"
        aria-expanded={aberto}
        aria-controls="menu-integracoes-lista"
        onClick={() => setAberto((v) => !v)}
      >
        <PlugsIcon aria-hidden weight={naSecao ? 'fill' : 'regular'} />
        <span>Integrações</span>
        <CaretDownIcon
          aria-hidden
          className={aberto ? 'menu-integracoes__seta menu-integracoes__seta--aberta' : 'menu-integracoes__seta'}
        />
      </button>
      {aberto ? (
        <div id="menu-integracoes-lista" className="app-shell__nav-grupo">
          {itens.map(({ to, label, Icon, conectado }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) =>
                `app-shell__link menu-integracoes__sub${isActive ? ' app-shell__link--active' : ''}`
              }
            >
              <Icon aria-hidden />
              <span>{label}</span>
              {conectado !== undefined ? (
                <span
                  className={`menu-integracoes__status${conectado ? ' menu-integracoes__status--on' : ''}`}
                  role="img"
                  aria-label={conectado ? 'Conectado' : 'Não conectado'}
                />
              ) : null}
            </NavLink>
          ))}
        </div>
      ) : null}
    </div>
  )
}
