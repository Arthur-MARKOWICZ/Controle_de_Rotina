import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as github from '../integracao/integracaoGithubApi'
import * as google from '../integracao/integracaoGoogleApi'
import * as notion from '../integracao/integracaoNotionApi'
import * as slack from '../integracao/integracaoSlackApi'
import { MenuIntegracoes } from './MenuIntegracoes'

vi.mock('../integracao/integracaoGithubApi')
vi.mock('../integracao/integracaoGoogleApi')
vi.mock('../integracao/integracaoNotionApi')
vi.mock('../integracao/integracaoSlackApi')

const ghStatus = (conectado: boolean) =>
  ({ conectado, conectadoEm: null, conta: null, disponivel: true }) as Awaited<ReturnType<typeof github.buscarStatusGithub>>
const goStatus = (conectado: boolean) =>
  ({ conectado, conectadoEm: null, disponivel: true, situacao: null }) as Awaited<ReturnType<typeof google.buscarStatusGoogle>>
const slStatus = (conectado: boolean) =>
  ({ conectado, conectadoEm: null, disponivel: true, situacao: null, canal: null, erroEnvio: null }) as Awaited<
    ReturnType<typeof slack.buscarStatusSlack>
  >

const noStatus = (conectado: boolean) => ({ conectado, conectadoEm: null, disponivel: true })

function renderizar(rota = '/tarefas') {
  return render(
    <MemoryRouter initialEntries={[rota]}>
      <MenuIntegracoes />
    </MemoryRouter>,
  )
}

describe('MenuIntegracoes', () => {
  beforeEach(() => {
    vi.mocked(github.buscarStatusGithub).mockResolvedValue(ghStatus(true))
    vi.mocked(google.buscarStatusGoogle).mockResolvedValue(goStatus(false))
    vi.mocked(slack.buscarStatusSlack).mockResolvedValue(slStatus(false))
    vi.mocked(notion.buscarStatusNotion).mockResolvedValue(noStatus(false))
  })

  it('deveIniciarRecolhidoForaDaSecao', () => {
    renderizar()
    expect(screen.getByRole('button', { name: /integrações/i })).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('link', { name: /github/i })).toBeNull()
  })

  it('deveExpandirEMostrarGithubECalendarAoClicar', async () => {
    renderizar()
    await userEvent.click(screen.getByRole('button', { name: /integrações/i }))
    expect(screen.getByRole('link', { name: /github/i })).toHaveAttribute('href', '/perfil/integracoes/github')
    expect(screen.getByRole('link', { name: /google calendar/i })).toHaveAttribute('href', '/perfil/integracoes/google')
    expect(screen.getByRole('link', { name: /^mcp$/i })).toHaveAttribute('href', '/perfil/integracoes/mcp')
  })

  it('deveMostrarOLinkDoSlack', async () => {
    renderizar('/perfil/integracoes/slack')
    expect(screen.getByRole('link', { name: /slack/i })).toHaveAttribute('href', '/perfil/integracoes/slack')
    expect(screen.getByRole('link', { name: /slack/i })).toHaveAttribute('aria-current', 'page')
  })

  it('deveMostrarOLinkDoNotion', () => {
    renderizar('/perfil/integracoes/notion')
    expect(screen.getByRole('link', { name: /notion/i })).toHaveAttribute('href', '/perfil/integracoes/notion')
    expect(screen.getByRole('link', { name: /notion/i })).toHaveAttribute('aria-current', 'page')
  })

  it('deveIndicarONotionConectado', async () => {
    vi.mocked(notion.buscarStatusNotion).mockResolvedValue(noStatus(true))
    renderizar('/perfil/integracoes')
    await waitFor(() =>
      expect(screen.getByRole('link', { name: /notion/i }).querySelector('[role="img"]')).toHaveAttribute(
        'aria-label',
        'Conectado',
      ),
    )
  })

  it('deveRecolherNoSegundoClique', async () => {
    renderizar()
    const botao = screen.getByRole('button', { name: /integrações/i })
    await userEvent.click(botao)
    await userEvent.click(botao)
    expect(screen.queryByRole('link', { name: /github/i })).toBeNull()
  })

  it('deveIniciarExpandidoDentroDaSecao', () => {
    renderizar('/perfil/integracoes/github')
    expect(screen.getByRole('link', { name: /github/i })).toBeInTheDocument()
  })

  it('deveMostrarConectadoParaGithubENaoConectadoParaGoogle', async () => {
    renderizar('/perfil/integracoes')
    await waitFor(() => expect(screen.getByRole('img', { name: 'Conectado' })).toBeInTheDocument())
    expect(screen.getAllByRole('img', { name: 'Não conectado' })).toHaveLength(3)
  })

  it('deveMostrarNaoConectadoQuandoStatusFalha', async () => {
    vi.mocked(github.buscarStatusGithub).mockRejectedValue(new Error('500'))
    vi.mocked(google.buscarStatusGoogle).mockRejectedValue(new Error('500'))
    vi.mocked(slack.buscarStatusSlack).mockRejectedValue(new Error('500'))
    vi.mocked(notion.buscarStatusNotion).mockRejectedValue(new Error('500'))
    renderizar('/perfil/integracoes')
    await waitFor(() => expect(github.buscarStatusGithub).toHaveBeenCalled())
    expect(screen.getAllByRole('img', { name: 'Não conectado' })).toHaveLength(4)
  })

  it('deveMarcarLinkAtivoNaRotaDoServico', () => {
    renderizar('/perfil/integracoes/google')
    expect(screen.getByRole('link', { name: /google calendar/i })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: /github/i })).not.toHaveAttribute('aria-current')
  })

  it('deveMostrarLinkMcpSemBolinhaDeStatus', async () => {
    renderizar('/perfil/integracoes')
    const mcp = await screen.findByRole('link', { name: /^mcp$/i })
    expect(mcp).toHaveAttribute('href', '/perfil/integracoes/mcp')
    expect(mcp.querySelector('[role="img"]')).toBeNull()
  })

  it('deveMarcarLinkMcpAtivoNaRota', () => {
    renderizar('/perfil/integracoes/mcp')
    expect(screen.getByRole('link', { name: /^mcp$/i })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: /github/i })).not.toHaveAttribute('aria-current')
  })

  it('naoDeveMostrarLinkMcpComMenuRecolhido', () => {
    renderizar()
    expect(screen.queryByRole('link', { name: /^mcp$/i })).toBeNull()
  })
})
