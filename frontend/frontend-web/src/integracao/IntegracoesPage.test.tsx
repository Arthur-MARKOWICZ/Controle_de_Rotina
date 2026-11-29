import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { IntegracoesPage } from './IntegracoesPage'
import * as api from './integracaoGithubApi'

vi.mock('./integracaoGithubApi')

describe('IntegracoesPage', () => {
  beforeEach(() => {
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
    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
    expect(screen.queryByText('GitHub conectado.')).not.toBeInTheDocument()
  })

  it('avisa quando acabou de conectar', async () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/perfil/integracoes', state: { conectado: true } }]}>
        <IntegracoesPage />
      </MemoryRouter>,
    )

    expect(screen.getByRole('status')).toHaveTextContent('GitHub conectado.')
    await screen.findByRole('button', { name: 'Conectar' })
  })
})
