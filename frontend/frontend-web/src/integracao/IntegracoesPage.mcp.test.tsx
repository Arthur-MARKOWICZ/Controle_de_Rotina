import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { IntegracoesPage } from './IntegracoesPage'
import * as api from './integracaoGithubApi'
import * as apiGoogle from './integracaoGoogleApi'
import * as apiSlack from './integracaoSlackApi'
import * as apiIcal from './icalFeedApi'
import * as apiNotion from './integracaoNotionApi'

vi.mock('./integracaoNotionApi')
vi.mock('./integracaoGithubApi')
vi.mock('./integracaoGoogleApi')
vi.mock('./integracaoSlackApi')
vi.mock('./icalFeedApi')

function renderizar(servico?: 'github' | 'google') {
  return render(
    <MemoryRouter initialEntries={['/perfil/integracoes']}>
      <IntegracoesPage servico={servico} />
    </MemoryRouter>,
  )
}

describe('IntegracoesPage: entrada do MCP', () => {
  beforeEach(() => {
    vi.mocked(apiNotion.buscarStatusNotion).mockResolvedValue({ disponivel: false, conectado: false, conectadoEm: null })
    vi.mocked(apiIcal.buscarStatusIcalFeed).mockResolvedValue({ ativo: false, inicioDia: null, criadoEm: null })
    vi.mocked(apiSlack.buscarStatusSlack).mockResolvedValue({ disponivel: false, conectado: false, situacao: null, canal: null, erroEnvio: null, conectadoEm: null })
    vi.mocked(apiGoogle.buscarStatusGoogle).mockResolvedValue({ disponivel: false, conectado: false, situacao: null, conectadoEm: null, permissaoAgenda: false, janelaOcupacao: null })
    vi.mocked(api.buscarStatusGithub).mockResolvedValue({ disponivel: true, conectado: false, conta: null, conectadoEm: null })
  })

  it('mostra "Assistentes de IA (MCP)" apontando para /perfil/integracoes/mcp', async () => {
    renderizar()

    const link = await screen.findByRole('link', { name: /assistentes de ia \(mcp\)/i })
    expect(link).toHaveAttribute('href', '/perfil/integracoes/mcp')
  })

  it('mantém os cards de GitHub e Google junto da entrada MCP', async () => {
    renderizar()

    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Google Calendar' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /assistentes de ia \(mcp\)/i })).toBeInTheDocument()
  })

  it('falha do Google não esconde a entrada MCP', async () => {
    vi.mocked(apiGoogle.buscarStatusGoogle).mockRejectedValue(new Error('Falhou'))
    renderizar()

    expect(await screen.findByText('Falhou')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /assistentes de ia \(mcp\)/i })).toBeInTheDocument()
  })

  it('nas telas /github e /google a entrada MCP não aparece', async () => {
    renderizar('github')

    await screen.findByRole('button', { name: 'Conectar GitHub' })
    expect(screen.queryByRole('link', { name: /assistentes de ia \(mcp\)/i })).not.toBeInTheDocument()
  })

  it('o link de voltar ao perfil continua presente', async () => {
    renderizar()

    expect(await screen.findByRole('link', { name: /voltar ao perfil/i })).toHaveAttribute('href', '/perfil')
  })

  it('só há um link para o MCP', async () => {
    renderizar()

    expect(await screen.findAllByRole('link', { name: /assistentes de ia/i })).toHaveLength(1)
  })

  it('o link do MCP não é um botão de conexão externa', async () => {
    renderizar()

    expect(screen.queryByRole('button', { name: /conectar mcp/i })).not.toBeInTheDocument()
    await screen.findByRole('link', { name: /assistentes de ia/i })
  })
})
