import {
  CalendarBlankIcon,
  ChartLineUpIcon,
  CheckSquareIcon,
  FlagIcon,
  FolderSimpleIcon,
  GaugeIcon,
  MagnifyingGlassIcon,
  PlusIcon,
  QuestionIcon,
  RepeatIcon,
  ScalesIcon,
  SunHorizonIcon,
  TagIcon,
  type Icon,
} from '@phosphor-icons/react'
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router-dom'

import { AvisoEmailNaoConfirmado } from '../auth/components/AvisoEmailNaoConfirmado'
import { useAvisoBloco } from '../aviso/useAvisoBloco'
import { LogoRotina } from '../brand/LogoRotina'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import { ToastProvider } from '../feedback/ToastProvider'
import { SugestoesPendentesProvider } from '../integracao/SugestoesPendentesContext'
import { AvisoMontagemContext } from '../lazy/avisoMontagem'
import { paginaSobDemanda } from '../lazy/paginaSobDemanda'
import { XpBar } from '../xp/XpBar'
import { XpProgressProvider, useXpProgress } from '../xp/XpProgressContext'
import { fecharAjudaContextualAberta } from '../ajuda/ajudaContextualEvento'
import { AtalhosAjudaDialog } from './AtalhosAjudaDialog'
import { rotuloPorRota } from './documentTitle'
import { MenuConta } from './MenuConta'
import { MenuIntegracoes } from './MenuIntegracoes'
import { MenuMais } from './MenuMais'
import { QuickAddProvider, useQuickAdd } from './QuickAddContext'
import { useAtalhosTeclado } from './useAtalhosTeclado'

const PaletaComandos = paginaSobDemanda(
  async () => ({ default: (await import('./PaletaComandos')).PaletaComandos }),
  null,
)

type ItemNav = { to: string; label: string; Icon: Icon; end?: boolean }

const TAREFAS: ItemNav = { to: '/tarefas', label: 'Tarefas', Icon: CheckSquareIcon }
const DECIDIR: ItemNav = { to: '/decidir', label: 'Decidir', Icon: ScalesIcon }
const PROJETOS: ItemNav = { to: '/projetos', label: 'Projetos', Icon: FolderSimpleIcon }
const OBJETIVOS: ItemNav = { to: '/objetivos', label: 'Objetivos', Icon: FlagIcon }
const PLANO: ItemNav = { to: '/plano', label: 'Plano', Icon: SunHorizonIcon, end: true }
const HABITOS: ItemNav = { to: '/habitos', label: 'Hábitos', Icon: RepeatIcon }
const CAPACIDADE: ItemNav = { to: '/capacidade', label: 'Capacidade', Icon: GaugeIcon }
const CALENDARIO: ItemNav = { to: '/calendario', label: 'Calendário', Icon: CalendarBlankIcon }
const HISTORICO: ItemNav = { to: '/historico', label: 'Histórico', Icon: ChartLineUpIcon }
const TAGS: ItemNav = { to: '/tags', label: 'Tags', Icon: TagIcon }
const AJUDA: ItemNav = { to: '/ajuda', label: 'Ajuda', Icon: QuestionIcon }

/** Primário → secundário → terciário (sidebar). */
const NAV_SIDEBAR_PRIMARIO = [TAREFAS, DECIDIR, PROJETOS, OBJETIVOS]
const NAV_SIDEBAR_SECUNDARIO = [PLANO, HABITOS]
const NAV_SIDEBAR_TERCIARIO = [CAPACIDADE, CALENDARIO, HISTORICO, TAGS, AJUDA]
const NAV_BOTTOM = [TAREFAS, DECIDIR, PROJETOS, PLANO, HABITOS]

function linkClassName({ isActive }: { isActive: boolean }) {
  return isActive ? 'app-shell__link app-shell__link--active' : 'app-shell__link'
}

function LinkNav({ item }: { item: ItemNav }) {
  const { to, label, Icon, end } = item
  return (
    <NavLink to={to} end={end === true} className={linkClassName}>
      {({ isActive }) => (
        <>
          <Icon aria-hidden weight={isActive ? 'fill' : 'regular'} />
          <span>{label}</span>
        </>
      )}
    </NavLink>
  )
}

function XpSlot() {
  const { progresso } = useXpProgress()
  return (
    <div
      className="app-shell__xp-slot"
      role="region"
      aria-label="Progresso de XP"
      data-xp-slot
    >
      {progresso ? <XpBar progresso={progresso} /> : null}
    </div>
  )
}

function BarraSuperior({ onBuscar }: { onBuscar: () => void }) {
  const { pathname } = useLocation()
  const { abrir } = useQuickAdd()

  return (
    <header className="app-shell__top">
      <p className="app-shell__titulo">{rotuloPorRota(pathname)}</p>
      <div className="app-shell__top-acoes">
        <XpSlot />
        <button
          type="button"
          className="btn btn--ghost btn--icon"
          aria-label="Buscar"
          title="Buscar (Ctrl+K)"
          onClick={onBuscar}
        >
          <MagnifyingGlassIcon aria-hidden />
        </button>
        <button
          type="button"
          className="btn btn--primary app-shell__nova"
          aria-label="Nova tarefa"
          onClick={abrir}
        >
          <PlusIcon aria-hidden />
          <span className="app-shell__nova-rotulo">Nova tarefa</span>
        </button>
      </div>
    </header>
  )
}

/** Páginas cujas rotas filhas abrem um drawer por cima: o foco é gerido pelo drawer. */
const PAGINAS_COM_DRAWER: { base: string; drawer: RegExp }[] = [
  // `/projetos/:id` é o hub (página própria); só a criação abre drawer.
  { base: '/projetos', drawer: /^\/projetos\/nova$/ },
  { base: '/habitos', drawer: /^\/habitos\/[^/]+$/ },
  // `/objetivos/:id` é a página de detalhe; só a criação abre drawer sobre a lista.
  { base: '/objetivos', drawer: /^\/objetivos\/nova$/ },
]

const OBJETIVO_DETALHE = /^\/objetivos\/([^/]+)(?:\/editar)?$/

/** Detalhe do objetivo e o drawer de edição são a mesma página, desde que o id seja o mesmo. */
function mesmoObjetivo(anterior: string, atual: string): boolean {
  const a = OBJETIVO_DETALHE.exec(anterior)
  const b = OBJETIVO_DETALHE.exec(atual)
  return a != null && b != null && a[1] !== 'nova' && a[1] === b[1]
}

function naPagina(pathname: string, pagina: { base: string; drawer: RegExp }): boolean {
  return pathname === pagina.base || pagina.drawer.test(pathname)
}

function mesmaPaginaComDrawer(anterior: string, atual: string): boolean {
  return (
    PAGINAS_COM_DRAWER.some((pagina) => naPagina(anterior, pagina) && naPagina(atual, pagina)) ||
    mesmoObjetivo(anterior, atual)
  )
}

/** Ao trocar de rota, leva o foco ao h1 da página (ou ao conteúdo, se não houver h1). */
function ConteudoRota() {
  const { pathname } = useLocation()
  const conteudoRef = useRef<HTMLDivElement>(null)
  const rotaAnterior = useRef(pathname)
  const deveFocar = useRef(false)

  // Layout effect: decide antes de qualquer página avisar (num efeito comum) que montou.
  useLayoutEffect(() => {
    if (rotaAnterior.current === pathname) {
      return
    }
    deveFocar.current = !mesmaPaginaComDrawer(rotaAnterior.current, pathname)
    rotaAnterior.current = pathname
  }, [pathname])

  const focarTitulo = useCallback(() => {
    const conteudo = conteudoRef.current
    const alvo = conteudo?.querySelector<HTMLElement>('h1') ?? conteudo
    if (!deveFocar.current || !alvo) {
      return
    }
    if (!alvo.hasAttribute('tabindex')) {
      alvo.setAttribute('tabindex', '-1')
    }
    alvo.focus()
  }, [])

  // Na troca de rota e de novo quando a página baixada sob demanda monta.
  useEffect(() => focarTitulo(), [pathname, focarTitulo])

  return (
    <div ref={conteudoRef} className="app-shell__content">
      <AvisoMontagemContext value={focarTitulo}>
        <Outlet />
      </AvisoMontagemContext>
    </div>
  )
}

type ShellAtalhosProps = {
  /** `null` até a primeira abertura: o código da paleta só é baixado quando usado. */
  paletaAberta: boolean | null
  onAbrirPaleta: () => void
  onFecharPaleta: () => void
}

function ShellAtalhos({ paletaAberta, onAbrirPaleta, onFecharPaleta }: ShellAtalhosProps) {
  const { novaTarefa } = useQuickAdd()
  const [ajudaAberta, setAjudaAberta] = useState(false)

  const abrirAjuda = useCallback(() => {
    fecharAjudaContextualAberta()
    setAjudaAberta(true)
  }, [])

  useAtalhosTeclado({
    onNovaTarefa: novaTarefa,
    onAjuda: abrirAjuda,
    onPaleta: onAbrirPaleta,
    // Vale desde o Ctrl+K, antes de o código da paleta chegar e o foco ir para a busca.
    pausado: paletaAberta === true,
  })

  return (
    <>
      <AtalhosAjudaDialog open={ajudaAberta} onClose={() => setAjudaAberta(false)} />
      {paletaAberta === null ? null : (
        <PaletaComandos open={paletaAberta} onClose={onFecharPaleta} />
      )}
    </>
  )
}

export function AppShell() {
  useAvisoBloco()
  const [paletaAberta, setPaletaAberta] = useState<boolean | null>(null)
  const abrirPaleta = useCallback(() => setPaletaAberta(true), [])
  const fecharPaleta = useCallback(() => setPaletaAberta(false), [])

  return (
    <ToastProvider>
      <XpProgressProvider>
        <SugestoesPendentesProvider>
          <SessaoAtivaProvider>
            <QuickAddProvider>
              <div className="app-shell">
                <aside className="app-shell__sidebar" aria-label="Menu">
                  <p className="app-shell__brand">
                    <LogoRotina />
                    Rotina
                  </p>
                  <nav className="app-shell__nav app-shell__nav--sidebar" aria-label="Principal">
                    <div className="app-shell__nav-grupo" role="group" aria-label="Principal">
                      {NAV_SIDEBAR_PRIMARIO.map((item) => (
                        <LinkNav key={item.to} item={item} />
                      ))}
                    </div>
                    <div className="app-shell__nav-grupo" role="group" aria-label="Planejamento">
                      {NAV_SIDEBAR_SECUNDARIO.map((item) => (
                        <LinkNav key={item.to} item={item} />
                      ))}
                    </div>
                    <div className="app-shell__nav-grupo" role="group" aria-label="Consulta">
                      {NAV_SIDEBAR_TERCIARIO.map((item) => (
                        <LinkNav key={item.to} item={item} />
                      ))}
                    </div>
                    <MenuIntegracoes />
                  </nav>
                  <MenuConta />
                </aside>

                <div className="app-shell__main">
                  <BarraSuperior onBuscar={abrirPaleta} />
                  <AvisoEmailNaoConfirmado />
                  <ConteudoRota />
                </div>

                <nav className="app-shell__nav app-shell__nav--bottom" aria-label="Principal">
                  {NAV_BOTTOM.map((item) => (
                    <LinkNav key={item.to} item={item} />
                  ))}
                  <MenuMais />
                </nav>
                <ShellAtalhos
                  paletaAberta={paletaAberta}
                  onAbrirPaleta={abrirPaleta}
                  onFecharPaleta={fecharPaleta}
                />
              </div>
            </QuickAddProvider>
          </SessaoAtivaProvider>
        </SugestoesPendentesProvider>
      </XpProgressProvider>
    </ToastProvider>
  )
}
