import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useEffect, useState, type ComponentType } from 'react'
import { Link, MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { Skeleton } from '../feedback/Skeleton'
import { paginaSobDemanda } from './paginaSobDemanda'

/** `import()` controlado pelo teste: fica pendente até `chegar` ou `falhar`. */
function importAdiado<P extends object = object>() {
  let resolver!: (modulo: { default: ComponentType<P> }) => void
  let rejeitar!: (erro: Error) => void
  const promessa = new Promise<{ default: ComponentType<P> }>((ok, falha) => {
    resolver = ok
    rejeitar = falha
  })
  return {
    importar: vi.fn(() => promessa),
    chegar: (tela: ComponentType<P>) => act(async () => resolver({ default: tela })),
    falhar: () => act(async () => rejeitar(new TypeError('Failed to fetch dynamically imported module'))),
  }
}

const skeleton = <Skeleton variant="tarefas-lista" />

function renderRotas(caminho: string, Tela: ComponentType) {
  return render(
    <MemoryRouter initialEntries={[caminho]}>
      <nav aria-label="Menu">
        <Link to="/inicio">Início</Link>
        <Link to="/tela">Tela</Link>
      </nav>
      <Routes>
        <Route path="/inicio" element={<h1>início</h1>} />
        <Route path="/tela" element={<Tela />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('paginaSobDemanda', () => {
  const reload = vi.fn()

  beforeEach(() => {
    reload.mockReset()
    vi.stubGlobal('location', { ...window.location, reload })
    // O React registra no console todo erro capturado por um error boundary.
    vi.spyOn(console, 'error').mockImplementation(() => undefined)
  })
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('deveBaixarSomenteAoAbrirARotaEExibirATelaComAsProps', async () => {
    const adiado = importAdiado<{ nome: string }>()
    const Tela = paginaSobDemanda(adiado.importar, skeleton)
    expect(adiado.importar).not.toHaveBeenCalled()

    render(<Tela nome="calendário" />, { wrapper: MemoryRouter })
    await adiado.chegar(({ nome }) => <h1>{nome}</h1>)

    expect(screen.getByRole('heading', { name: 'calendário' })).toBeInTheDocument()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('deveExibirSkeletonComOMenuEnquantoATelaNaoChega', () => {
    const Tela = paginaSobDemanda(importAdiado().importar, skeleton)

    renderRotas('/tela', Tela)

    expect(screen.getByRole('status')).toHaveTextContent('Carregando…')
    expect(screen.getByRole('navigation', { name: 'Menu' })).toBeInTheDocument()
  })

  it('naoDeveExibirNadaNoLugarDaTelaQuandoOFallbackForNulo', () => {
    const Tela = paginaSobDemanda(importAdiado().importar, null)

    renderRotas('/tela', Tela)

    expect(screen.queryByRole('status')).not.toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Menu' })).toBeInTheDocument()
  })

  it('naoDeveBaixarDeNovoAoVoltarParaATela', async () => {
    const user = userEvent.setup()
    const adiado = importAdiado()
    renderRotas('/tela', paginaSobDemanda(adiado.importar, skeleton))
    await adiado.chegar(() => <h1>tela</h1>)

    await user.click(screen.getByRole('link', { name: 'Início' }))
    await user.click(screen.getByRole('link', { name: 'Tela' }))

    expect(screen.getByRole('heading', { name: 'tela' })).toBeInTheDocument()
    expect(adiado.importar).toHaveBeenCalledTimes(1)
  })

  it('deveExibirErroComRecarregarSemRecarregarSozinhoQuandoODownloadFalhar', async () => {
    const adiado = importAdiado()
    renderRotas('/tela', paginaSobDemanda(adiado.importar, skeleton))

    await adiado.falhar()

    expect(screen.getByRole('alert')).toHaveTextContent(/não foi possível carregar/i)
    expect(screen.getByRole('button', { name: 'Recarregar' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Menu' })).toBeInTheDocument()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
    expect(reload).not.toHaveBeenCalled()
  })

  it('deveRecarregarAPaginaAoAcionarRecarregar', async () => {
    const user = userEvent.setup()
    const adiado = importAdiado()
    renderRotas('/tela', paginaSobDemanda(adiado.importar, skeleton))
    await adiado.falhar()

    await user.click(screen.getByRole('button', { name: 'Recarregar' }))

    expect(reload).toHaveBeenCalledTimes(1)
  })

  it('deveExibirAOutraTelaSemOErroAoSairDaTelaQueFalhou', async () => {
    const user = userEvent.setup()
    const adiado = importAdiado()
    renderRotas('/tela', paginaSobDemanda(adiado.importar, skeleton))
    await adiado.falhar()

    await user.click(screen.getByRole('link', { name: 'Início' }))

    expect(screen.getByRole('heading', { name: 'início' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('deveExibirAMesmaTelaSemOErroAoTrocarSoOParametroDaRota', async () => {
    const user = userEvent.setup()
    const adiado = importAdiado<{ servico: string }>()
    const Tela = paginaSobDemanda(adiado.importar, skeleton)
    render(
      <MemoryRouter initialEntries={['/perfil/integracoes/github']}>
        <Link to="/perfil/integracoes/google">Google</Link>
        <Routes>
          <Route path="/perfil/integracoes/github" element={<Tela servico="github" />} />
          <Route path="/perfil/integracoes/google" element={<Tela servico="google" />} />
        </Routes>
      </MemoryRouter>,
    )
    await adiado.chegar(({ servico }) => {
      if (servico === 'github') throw new Error('github quebrou')
      return <h1>{servico}</h1>
    })
    expect(screen.getByRole('alert')).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Google' }))

    expect(screen.getByRole('heading', { name: 'google' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  describe('drawer sobre uma lista', () => {
    const montouLista = vi.fn()

    function Lista() {
      const [filtro, setFiltro] = useState('')
      useEffect(() => montouLista(), [])
      return (
        <main>
          <input aria-label="Filtro" value={filtro} onChange={(e) => setFiltro(e.target.value)} />
          <Link to="/lista/nova">Novo</Link>
          <Outlet />
        </main>
      )
    }

    async function abrirDrawerComListaFiltrada() {
      const user = userEvent.setup()
      const lista = importAdiado()
      const drawer = importAdiado()
      const PaginaLista = paginaSobDemanda(lista.importar, skeleton)
      const Drawer = paginaSobDemanda(drawer.importar, null)
      render(
        <MemoryRouter initialEntries={['/lista']}>
          <Routes>
            <Route path="/lista" element={<PaginaLista />}>
              <Route path="nova" element={<Drawer />} />
            </Route>
          </Routes>
        </MemoryRouter>,
      )
      await lista.chegar(Lista)
      await user.type(screen.getByLabelText('Filtro'), 'tcc')
      await user.click(screen.getByRole('link', { name: 'Novo' }))
      return drawer
    }

    beforeEach(() => montouLista.mockReset())

    it('naoDeveDesmontarAListaNemPerderOFiltroAoAbrirODrawerPelaPrimeiraVez', async () => {
      const drawer = await abrirDrawerComListaFiltrada()
      expect(screen.getByLabelText('Filtro')).toBeVisible()
      expect(screen.getByLabelText('Filtro')).toHaveValue('tcc')
      expect(screen.queryByRole('status')).not.toBeInTheDocument()

      await drawer.chegar(() => <div role="dialog" aria-label="Nova" />)

      expect(screen.getByRole('dialog', { name: 'Nova' })).toBeInTheDocument()
      expect(screen.getByLabelText('Filtro')).toHaveValue('tcc')
      expect(montouLista).toHaveBeenCalledTimes(1)
    })

    it('deveManterAListaFiltradaQuandoODrawerQuebrarAoRenderizar', async () => {
      const drawer = await abrirDrawerComListaFiltrada()

      await drawer.chegar(() => {
        throw new Error('drawer quebrou')
      })

      expect(screen.getByRole('alert')).toBeInTheDocument()
      expect(screen.getByLabelText('Filtro')).toHaveValue('tcc')
      expect(montouLista).toHaveBeenCalledTimes(1)
    })

    it('deveManterAListaFiltradaQuandoODownloadDoDrawerFalhar', async () => {
      const drawer = await abrirDrawerComListaFiltrada()

      await drawer.falhar()

      expect(screen.getByRole('button', { name: 'Recarregar' })).toBeInTheDocument()
      expect(screen.getByLabelText('Filtro')).toHaveValue('tcc')
      expect(montouLista).toHaveBeenCalledTimes(1)
    })
  })
})
