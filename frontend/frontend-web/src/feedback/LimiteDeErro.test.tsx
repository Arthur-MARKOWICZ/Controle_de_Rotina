import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useEffect, type ReactNode } from 'react'
import { Link, MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { LimiteDeErro } from './LimiteDeErro'

const erro = new Error('quebrou ao renderizar')

function Quebra(): never {
  throw erro
}

function ComCaminho({ children }: { children: ReactNode }) {
  const { pathname } = useLocation()
  return <LimiteDeErro caminho={pathname}>{children}</LimiteDeErro>
}

function renderRotas(inicial: string, rotas: Record<string, ReactNode>) {
  return render(
    <MemoryRouter initialEntries={[inicial]}>
      <nav aria-label="Menu">
        {[...Object.keys(rotas), `${inicial}?filtro=1`].map((para) => (
          <Link key={para} to={para}>
            {para}
          </Link>
        ))}
      </nav>
      <ComCaminho>
        <Routes>
          {Object.entries(rotas).map(([path, element]) => (
            <Route key={path} path={path} element={element} />
          ))}
        </Routes>
      </ComCaminho>
    </MemoryRouter>,
  )
}

describe('LimiteDeErro', () => {
  beforeEach(() => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined)
  })
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
    window.history.pushState({}, '', '/')
  })

  it('deveExibirATelaSemAlertaNemRegistroQuandoNaoHaErro', () => {
    renderRotas('/ok', { '/ok': <h1>tela</h1> })

    expect(screen.getByRole('heading', { name: 'tela' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(console.error).not.toHaveBeenCalled()
  })

  it('deveExibirAlertaComRecarregarMantendoOMenuSemRecarregarSozinho', () => {
    const reload = vi.fn()
    vi.stubGlobal('location', { ...window.location, reload })

    renderRotas('/quebra', { '/quebra': <Quebra /> })

    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível carregar esta tela.')
    expect(screen.getByRole('button', { name: 'Recarregar' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Menu' })).toBeInTheDocument()
    expect(reload).not.toHaveBeenCalled()
  })

  it('deveRecarregarAPaginaAoAcionarRecarregar', async () => {
    const reload = vi.fn()
    vi.stubGlobal('location', { ...window.location, reload })
    renderRotas('/quebra', { '/quebra': <Quebra /> })

    await userEvent.setup().click(screen.getByRole('button', { name: 'Recarregar' }))

    expect(reload).toHaveBeenCalledTimes(1)
  })

  it('deveExibirODestinoSemOAlertaAoTrocarDeRota', async () => {
    renderRotas('/quebra', { '/quebra': <Quebra />, '/ok': <h1>destino</h1> })

    await userEvent.setup().click(screen.getByRole('link', { name: '/ok' }))

    expect(screen.getByRole('heading', { name: 'destino' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('deveManterOAlertaSemLacoQuandoODestinoTambemQuebra', async () => {
    const renderizou = vi.fn()
    function TambemQuebra(): never {
      renderizou()
      throw new Error('destino quebrado')
    }
    renderRotas('/quebra', { '/quebra': <Quebra />, '/outra': <TambemQuebra /> })

    await userEvent.setup().click(screen.getByRole('link', { name: '/outra' }))

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Menu' })).toBeInTheDocument()
    expect(renderizou).toHaveBeenCalled()
    expect(renderizou.mock.calls.length).toBeLessThan(5)
  })

  it('naoDeveLimparOErroQuandoSomenteAQueryStringMudar', async () => {
    renderRotas('/quebra', { '/quebra': <Quebra /> })
    vi.mocked(console.error).mockClear()

    await userEvent.setup().click(screen.getByRole('link', { name: '/quebra?filtro=1' }))

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(console.error).not.toHaveBeenCalled()
  })

  it('naoDeveRemontarTelaSaudavelAoTrocarDeCaminho', async () => {
    const montou = vi.fn()
    function Tela() {
      useEffect(() => montou(), [])
      return <h1>lista</h1>
    }
    renderRotas('/lista', { '/lista': <Tela />, '/lista/nova': <Tela /> })

    await userEvent.setup().click(screen.getByRole('link', { name: '/lista/nova' }))

    expect(montou).toHaveBeenCalledTimes(1)
  })

  it('deveRegistrarErroPilhaECaminhoSemAQueryString', () => {
    window.history.pushState({}, '', '/redefinir-senha?token=abc')

    render(
      <LimiteDeErro>
        <Quebra />
      </LimiteDeErro>,
    )

    // O React também registra o erro; o registro do app é o que traz o caminho.
    const registros = vi
      .mocked(console.error)
      .mock.calls.filter((args) => args.map(String).join(' ').includes('/redefinir-senha'))
    expect(registros).toHaveLength(1)
    expect(registros[0]).toContain(erro)
    const texto = registros[0].map(String).join(' ')
    expect(texto).toMatch(/\bat Quebra\b|Quebra@/)
    expect(texto).not.toContain('token=abc')
  })
})
