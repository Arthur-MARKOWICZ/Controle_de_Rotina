import { fireEvent, render, screen } from '@testing-library/react'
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

describe('IntegracoesPage', () => {
  beforeEach(() => {
    vi.mocked(apiNotion.buscarStatusNotion).mockResolvedValue({ disponivel: false, conectado: false, conectadoEm: null })
    vi.mocked(apiIcal.buscarStatusIcalFeed).mockResolvedValue({ ativo: false, inicioDia: null, criadoEm: null })
    vi.mocked(apiSlack.buscarStatusSlack).mockResolvedValue({ disponivel: false, conectado: false, situacao: null, canal: null, erroEnvio: null, conectadoEm: null })
    vi.mocked(apiGoogle.buscarStatusGoogle).mockResolvedValue({
      disponivel: false,
      conectado: false,
      situacao: null,
      conectadoEm: null, permissaoAgenda: false, janelaOcupacao: null,
    })
    vi.mocked(api.buscarStatusGithub).mockResolvedValue({
      disponivel: true,
      conectado: false,
      conta: null,
      conectadoEm: null,
    })
  })

  it('mostra o card do GitHub e o link de volta ao perfil', async () => {
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes']}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: 'GitHub' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /voltar ao perfil/i })).toHaveAttribute('href', '/perfil')
    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
    expect(screen.queryByText('GitHub conectado.')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Google Calendar' })).toBeInTheDocument()
  })

  it('falha do Google não esconde o card do GitHub', async () => {
    vi.mocked(apiGoogle.buscarStatusGoogle).mockRejectedValue(new Error('Falhou'))
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes']}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Falhou')).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
  })

  it('avisa quando acabou de conectar o Google', async () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/perfil/integracoes', state: { googleConectado: true } }]}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    await screen.findByRole('button', { name: 'Conectar GitHub' })
    expect(screen.getByText('Google Calendar conectado.')).toBeInTheDocument()
  })

  it('avisa quando acabou de conectar', async () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/perfil/integracoes', state: { conectado: true } }]}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    await screen.findByRole('button', { name: 'Conectar GitHub' })
    expect(screen.getByText('GitHub conectado.')).toBeInTheDocument()
  })

  it('o aviso de GitHub conectado pode ser fechado', async () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/perfil/integracoes', state: { conectado: true } }]}>
        <IntegracoesPage />
      </MemoryRouter>,
    )
    await screen.findByRole('button', { name: 'Conectar GitHub' })

    fireEvent.click(screen.getByRole('button', { name: 'Fechar aviso' }))

    expect(screen.queryByText('GitHub conectado.')).not.toBeInTheDocument()
  })

  it('avisa que os repositórios foram atualizados ao voltar do GitHub', async () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/perfil/integracoes', state: { atualizado: true } }]}>
        <IntegracoesPage />
      </MemoryRouter>,
    )
    await screen.findByRole('button', { name: 'Conectar GitHub' })

    expect(screen.getByText('Repositórios atualizados.')).toBeInTheDocument()
    expect(screen.queryByText('GitHub conectado.')).not.toBeInTheDocument()
  })

  it('o aviso de repositórios atualizados pode ser fechado', async () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/perfil/integracoes', state: { atualizado: true } }]}>
        <IntegracoesPage />
      </MemoryRouter>,
    )
    await screen.findByRole('button', { name: 'Conectar GitHub' })

    fireEvent.click(screen.getByRole('button', { name: 'Fechar aviso' }))

    expect(screen.queryByText('Repositórios atualizados.')).not.toBeInTheDocument()
  })

  it('sem estado de navegação não mostra aviso de atualização', async () => {
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes']}>
        <IntegracoesPage />
      </MemoryRouter>,
    )
    await screen.findByRole('button', { name: 'Conectar GitHub' })

    expect(screen.queryByText('Repositórios atualizados.')).not.toBeInTheDocument()
  })

  it('mostra o card do Slack junto dos outros', async () => {
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes']}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: 'Slack' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
  })

  it('na rota do Slack mostra só o card do Slack', () => {
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes/slack']}>
        <IntegracoesPage servico="slack" />
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: 'Slack' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'GitHub' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Google Calendar' })).not.toBeInTheDocument()
  })

  it('avisa quando acabou de conectar o Slack', () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/perfil/integracoes', state: { slackConectado: true } }]}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    expect(screen.getByText('Slack conectado.')).toBeInTheDocument()
  })

  it('mostra o card do Notion junto dos outros', async () => {
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes']}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: 'Notion' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Conectar GitHub' })).toBeInTheDocument()
  })

  it('na rota do Notion mostra só o card do Notion', async () => {
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes/notion']}>
        <IntegracoesPage servico="notion" />
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: 'Notion' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'GitHub' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Slack' })).not.toBeInTheDocument()
    expect(await screen.findByText(/não está disponível/i)).toBeInTheDocument()
  })
})
