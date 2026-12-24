import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as apiIcal from './icalFeedApi'
import * as apiGithub from './integracaoGithubApi'
import * as apiGoogle from './integracaoGoogleApi'
import * as apiSlack from './integracaoSlackApi'
import { IntegracoesPage } from './IntegracoesPage'
import * as apiNotion from './integracaoNotionApi'

vi.mock('./integracaoNotionApi')
vi.mock('./icalFeedApi')
vi.mock('./integracaoGithubApi')
vi.mock('./integracaoGoogleApi')
vi.mock('./integracaoSlackApi')

function renderizar(servico?: 'github' | 'google' | 'slack') {
  render(
    <MemoryRouter initialEntries={['/perfil/integracoes']}>
      <IntegracoesPage servico={servico} />
    </MemoryRouter>,
  )
}

describe('IntegracoesPage: card do iCal', () => {
  beforeEach(() => {
    vi.mocked(apiNotion.buscarStatusNotion).mockResolvedValue({ disponivel: false, conectado: false, conectadoEm: null })
    vi.mocked(apiIcal.buscarStatusIcalFeed).mockReset().mockResolvedValue({ ativo: false, inicioDia: null, criadoEm: null })
    vi.mocked(apiSlack.buscarStatusSlack).mockResolvedValue({ disponivel: false, conectado: false, situacao: null, canal: null, erroEnvio: null, conectadoEm: null })
    vi.mocked(apiGoogle.buscarStatusGoogle).mockResolvedValue({ disponivel: false, conectado: false, situacao: null, conectadoEm: null, permissaoAgenda: false, janelaOcupacao: null })
    vi.mocked(apiGithub.buscarStatusGithub).mockResolvedValue({ disponivel: true, conectado: false, conta: null, conectadoEm: null })
  })

  it('mostra o card "Calendário (iCal)" junto dos outros', async () => {
    renderizar()

    expect(screen.getByRole('heading', { name: 'Calendário (iCal)' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Gerar URL' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Google Calendar' })).toBeInTheDocument()
  })

  it.each(['github', 'google', 'slack'] as const)('na rota de %s o card do iCal não aparece', (servico) => {
    renderizar(servico)

    expect(screen.queryByRole('heading', { name: 'Calendário (iCal)' })).not.toBeInTheDocument()
    expect(apiIcal.buscarStatusIcalFeed).not.toHaveBeenCalled()
  })

  it('falha do iCal não esconde os outros cards', async () => {
    vi.mocked(apiIcal.buscarStatusIcalFeed).mockRejectedValue(new ApiError(500, 'Falhou o iCal'))
    renderizar()

    expect(await screen.findByText('Falhou o iCal')).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
  })
})
