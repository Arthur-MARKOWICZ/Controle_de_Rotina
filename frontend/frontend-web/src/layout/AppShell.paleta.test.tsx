import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as tarefaApi from '../tarefa/api/tarefaApi'
import { pagina } from '../test/paletaFixtures'
import { ThemeProvider } from '../theme/ThemeProvider'
import { AppShell } from './AppShell'
// Aquece o módulo sob demanda: a primeira transformação pode passar do 1 s do `findByRole`.
import './PaletaComandos'

vi.mock('../auth/session/AuthContext', () => ({ useAuth: () => ({ logout: vi.fn() }) }))
vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn().mockRejectedValue(new Error('sem me')) }))
vi.mock('../tarefa/api/tarefaApi', () => ({ listarTarefas: vi.fn(), criarTarefa: vi.fn(), iniciarTarefaSessao: vi.fn() }))
vi.mock('../projeto/api/projetoApi', () => ({
  listarProjetos: vi.fn().mockResolvedValue({ content: [], page: { size: 100, number: 0, totalElements: 0, totalPages: 0 } }),
}))
vi.mock('../habito/api/habitoApi', () => ({
  listarHabitos: vi.fn().mockResolvedValue({ content: [], page: { size: 100, number: 0, totalElements: 0, totalPages: 0 } }),
  listarHabitosDoDia: vi.fn().mockResolvedValue([]),
}))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../execucao/api/execucaoApi')>()),
  buscarSessaoAtiva: vi.fn().mockResolvedValue(null),
  listarExecucoes: vi.fn().mockResolvedValue({ planoAprovado: null, itens: [] }),
}))

function renderShell() {
  render(
    <ThemeProvider>
      <MemoryRouter initialEntries={['/plano']}>
        <Routes>
          <Route element={<AppShell />}>
            <Route path="/plano" element={<input aria-label="Campo" defaultValue="rascunho" />} />
            <Route path="/calendario" element={<p>página calendário</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  )
  return userEvent.setup()
}

const paleta = () => screen.queryByRole('dialog', { name: 'Paleta de comandos' })
const achar = () => screen.findByRole('dialog', { name: 'Paleta de comandos' })

beforeEach(() => {
  vi.mocked(tarefaApi.listarTarefas).mockReset().mockResolvedValue(pagina([]))
})

describe('AppShell — paleta de comandos', () => {
  it('deveAbrirPeloBotaoBuscarEDevolverOFocoAoFecharComEsc', async () => {
    const user = renderShell()
    const botao = screen.getByRole('button', { name: 'Buscar' })

    await user.click(botao)
    await achar()
    expect(screen.getByRole('combobox')).toHaveFocus()
    await user.keyboard('{Escape}')

    expect(paleta()).not.toBeInTheDocument()
    expect(botao).toHaveFocus()
  })

  it('deveAbrirComCtrlKDentroDeUmCampoSemAlterarOTexto', async () => {
    const user = renderShell()
    const campo = screen.getByLabelText('Campo')
    await user.click(campo)

    await user.keyboard('{Control>}k{/Control}')
    await achar()
    await waitFor(() => expect(screen.getByRole('combobox')).toHaveFocus())
    await user.keyboard('{Escape}')

    expect(campo).toHaveValue('rascunho')
    expect(campo).toHaveFocus()
  })

  it('naoDeveAbrirSobreOutroModal', async () => {
    const user = renderShell()
    await user.click(screen.getByRole('button', { name: 'Nova tarefa' }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()

    await user.keyboard('{Control>}k{/Control}')

    expect(paleta()).not.toBeInTheDocument()
    expect(screen.getAllByRole('dialog')).toHaveLength(1)
  })

  it('deveReabrirComBuscaVaziaERecarregarOsDados', async () => {
    const user = renderShell()
    await user.click(screen.getByRole('button', { name: 'Buscar' }))
    await achar()
    await user.type(screen.getByRole('combobox'), 'abc')
    await user.keyboard('{Escape}')

    await user.click(screen.getByRole('button', { name: 'Buscar' }))
    await achar()

    expect(screen.getByRole('combobox')).toHaveValue('')
    await waitFor(() => expect(tarefaApi.listarTarefas).toHaveBeenCalledTimes(2))
  })

  it('deveAbrirODialogoDeNovaTarefaPelaAcao', async () => {
    const user = renderShell()
    await user.click(screen.getByRole('button', { name: 'Buscar' }))
    const dialogo = await achar()

    await user.click(within(dialogo).getByRole('option', { name: 'Nova tarefa' }))

    expect(paleta()).not.toBeInTheDocument()
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })

  it('naoDeveAcionarAtalhosDigitadosLogoAposOCtrlK', async () => {
    renderShell()

    fireEvent.keyDown(window, { key: 'k', ctrlKey: true })
    fireEvent.keyDown(window, { key: 'n' })
    fireEvent.keyDown(window, { key: '?' })
    await achar()

    expect(screen.getAllByRole('dialog')).toHaveLength(1)
  })

  it('deveListarCtrlKNaAjudaDeAtalhos', async () => {
    const user = renderShell()

    await user.keyboard('?')

    expect(within(screen.getByRole('dialog')).getByText(/ctrl\s*\+?\s*k/i)).toBeInTheDocument()
  })
})
