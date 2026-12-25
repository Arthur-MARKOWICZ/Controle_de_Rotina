import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import { ToastProvider } from '../feedback/ToastProvider'
import * as habitoApi from '../habito/api/habitoApi'
import * as projetoApi from '../projeto/api/projetoApi'
import * as tarefaApi from '../tarefa/api/tarefaApi'
import { habito, pagina, projeto } from '../test/paletaFixtures'
import { tarefa } from '../test/revisaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import { PaletaComandos } from './PaletaComandos'
import { QuickAddProvider } from './QuickAddContext'

vi.mock('../auth/api/meApi', () => ({ buscarMe: vi.fn().mockRejectedValue(new Error('sem me')) }))
vi.mock('../tarefa/api/tarefaApi', () => ({ listarTarefas: vi.fn(), iniciarTarefaSessao: vi.fn(), criarTarefa: vi.fn() }))
vi.mock('../projeto/api/projetoApi', () => ({ listarProjetos: vi.fn() }))
vi.mock('../habito/api/habitoApi', () => ({
  listarHabitos: vi.fn(),
  listarHabitosDoDia: vi.fn().mockResolvedValue([]),
  iniciarHabitoAvulso: vi.fn(),
}))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../execucao/api/execucaoApi')>()),
  buscarSessaoAtiva: vi.fn().mockResolvedValue(null),
  listarExecucoes: vi.fn().mockResolvedValue({ planoAprovado: null, itens: [] }),
}))

const onClose = vi.fn()

function Rota() {
  const { pathname, state } = useLocation()
  return <output data-testid="rota">{`${pathname} ${JSON.stringify(state)}`}</output>
}

function renderPaleta() {
  return render(
    <ToastProvider>
      <XpProgressProvider>
        <MemoryRouter initialEntries={['/tags-inicio']}>
          <SessaoAtivaProvider>
            <QuickAddProvider>
              <PaletaComandos open onClose={onClose} />
              <Rota />
            </QuickAddProvider>
          </SessaoAtivaProvider>
        </MemoryRouter>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

const busca = () => screen.getByRole('combobox')
const paleta = () => screen.getByRole('dialog', { name: 'Paleta de comandos' })
const rota = () => screen.getByTestId('rota')
const opcoes = () => within(paleta()).getAllByRole('option')
const contagem = () => within(paleta()).getByRole('status')
const carregado = () => waitFor(() => expect(screen.queryByText('Carregando…')).not.toBeInTheDocument())

async function abrirEDigitar(texto: string) {
  const user = userEvent.setup()
  renderPaleta()
  await carregado()
  await user.type(busca(), texto)
  return user
}

beforeEach(() => {
  onClose.mockReset()
  vi.mocked(tarefaApi.listarTarefas)
    .mockReset()
    .mockResolvedValue(pagina([tarefa({ id: 't-1', titulo: 'Relatório mensal' })]))
  vi.mocked(projetoApi.listarProjetos)
    .mockReset()
    .mockResolvedValue(pagina([projeto({ id: 'p-1', nome: 'Relatório anual' })]))
  vi.mocked(habitoApi.listarHabitos)
    .mockReset()
    .mockResolvedValue(pagina([habito({ id: 'h-1', titulo: 'Relatar o dia' })]))
})

describe('PaletaComandos — busca', () => {
  it('deveFocarABuscaEMostrarApenasAcoesSemTexto', async () => {
    renderPaleta()
    await carregado()

    expect(busca()).toHaveFocus()
    expect(within(paleta()).getByRole('group', { name: 'Ações' })).toBeInTheDocument()
    for (const nome of ['Tarefas', 'Projetos', 'Hábitos']) {
      expect(within(paleta()).queryByRole('group', { name: nome })).not.toBeInTheDocument()
    }
    for (const nome of ['Nova tarefa', 'Novo projeto', 'Novo hábito', 'Gerar plano de hoje', 'Iniciar timer']) {
      expect(screen.getByRole('option', { name: nome })).toBeInTheDocument()
    }
    for (const tela of [
      'Tarefas', 'Decidir', 'Projetos', 'Objetivos', 'Plano', 'Hábitos', 'Capacidade', 'Calendário', 'Histórico', 'Tags',
      'Sugestões', 'Revisão da semana', 'Perfil', 'GitHub', 'Google Calendar', 'Slack', 'Notion', 'MCP',
    ]) {
      expect(screen.getByRole('option', { name: `Ir para ${tela}` })).toBeInTheDocument()
    }
  })

  it('deveAgruparPorTipoIgnorandoAcentos', async () => {
    await abrirEDigitar('RELATORIO')

    expect(within(screen.getByRole('group', { name: 'Tarefas' })).getByRole('option', { name: 'Relatório mensal' })).toBeInTheDocument()
    expect(within(screen.getByRole('group', { name: 'Projetos' })).getByRole('option', { name: 'Relatório anual' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Relatar o dia' })).not.toBeInTheDocument()
  })

  it.each([
    ['Relatório mensal', '/tarefas/t-1'],
    ['Relatório anual', '/projetos/p-1'],
    ['Relatar o dia', '/habitos/h-1'],
  ])('deveFecharEAbrirOItem %s', async (titulo, destino) => {
    const user = await abrirEDigitar('relat')

    await user.click(screen.getByRole('option', { name: titulo }))

    expect(onClose).toHaveBeenCalled()
    expect(rota()).toHaveTextContent(destino)
  })

  it('deveMostrarNenhumResultadoEIgnorarEnter', async () => {
    const user = await abrirEDigitar('zzzz')

    await user.keyboard('{Enter}')

    expect(within(paleta()).queryAllByRole('option')).toHaveLength(0)
    expect(contagem()).toHaveTextContent('Nenhum resultado')
    expect(onClose).not.toHaveBeenCalled()
    expect(rota()).toHaveTextContent('/tags-inicio')
  })

  it('deveManterAcoesEOcultarNenhumResultadoEnquantoCarrega', async () => {
    vi.mocked(tarefaApi.listarTarefas).mockReturnValue(new Promise(() => {}))
    const user = userEvent.setup()
    renderPaleta()

    expect(screen.getByText('Carregando…')).toBeInTheDocument()
    await user.type(busca(), 'zzzz')
    expect(screen.queryByText('Nenhum resultado')).not.toBeInTheDocument()
    await user.clear(busca())
    await user.click(screen.getByRole('option', { name: 'Novo projeto' }))
    expect(rota()).toHaveTextContent('/projetos/nova')
  })

  it('deveAvisarBuscaIncompletaQuandoUmaListaFalha', async () => {
    vi.mocked(projetoApi.listarProjetos).mockRejectedValue(new ApiError(500, 'x'))

    await abrirEDigitar('relat')

    expect(within(paleta()).getAllByText(/busca incompleta/i).length).toBeGreaterThan(0)
    expect(screen.getByRole('option', { name: 'Relatório mensal' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Relatar o dia' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Relatório anual' })).not.toBeInTheDocument()
  })
})

describe('PaletaComandos — teclado e leitor de tela', () => {
  const ativa = (indice: number) => {
    const opcao = opcoes()[indice]
    expect(busca()).toHaveAttribute('aria-activedescendant', opcao.id)
    expect(opcao).toHaveAttribute('aria-selected', 'true')
  }

  it('deveDarAVoltaNasPontasSemTirarOFocoDaBusca', async () => {
    const user = await abrirEDigitar('relat')
    ativa(0)

    await user.keyboard('{ArrowUp}')
    ativa(opcoes().length - 1)
    await user.keyboard('{ArrowDown}')
    ativa(0)

    expect(busca()).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(rota()).toHaveTextContent('/tarefas/t-1')
  })

  it('deveAtivarAPrimeiraOpcaoQuandoOTextoMuda', async () => {
    const user = await abrirEDigitar('rela')
    await user.keyboard('{ArrowDown}')
    ativa(1)

    await user.type(busca(), 't')

    ativa(0)
  })

  it('deveLigarComboboxAListaEAnunciarAQuantidade', async () => {
    const user = await abrirEDigitar('relat')

    expect(busca()).toHaveAttribute('aria-controls', within(paleta()).getByRole('listbox').id)
    expect(contagem()).toHaveTextContent('3 resultados')
    await user.type(busca(), 'ório m')
    expect(contagem()).toHaveTextContent('1 resultado')
  })
})

describe('PaletaComandos — opção ativa quando os dados chegam', () => {
  it('deveManterNoEnterAOpcaoQueEstavaDestacada', async () => {
    let responder!: () => void
    vi.mocked(tarefaApi.listarTarefas).mockReturnValue(
      new Promise((resolve) => {
        responder = () => resolve(pagina([tarefa({ id: 't-9', titulo: 'Novo contrato' })]))
      }),
    )
    const user = userEvent.setup()
    renderPaleta()
    await user.type(busca(), 'novo pro')
    await user.clear(busca())
    await user.type(busca(), 'novo')
    expect(screen.getByRole('option', { name: 'Novo projeto' })).toHaveAttribute('aria-selected', 'true')

    responder()
    await screen.findByRole('option', { name: 'Novo contrato' })

    expect(screen.getByRole('option', { name: 'Novo projeto' })).toHaveAttribute('aria-selected', 'true')
    await user.keyboard('{Enter}')
    expect(rota()).toHaveTextContent('/projetos/nova')
  })
})

describe('PaletaComandos — ações', () => {
  it.each([
    ['Novo projeto', '/projetos/nova null'],
    ['Novo hábito', '/habitos/nova null'],
    ['Ir para Calendário', '/calendario null'],
    ['Gerar plano de hoje', '/plano {"gerar":true}'],
  ])('%s fecha a paleta e navega', async (nome, destino) => {
    const user = userEvent.setup()
    renderPaleta()

    await user.click(screen.getByRole('option', { name: nome }))

    expect(onClose).toHaveBeenCalled()
    expect(rota()).toHaveTextContent(destino)
  })

  it('deveFiltrarAsAcoesPeloMesmoTexto', async () => {
    await abrirEDigitar('calendario')

    expect(opcoes()).toHaveLength(1)
    expect(opcoes()[0]).toHaveAccessibleName('Ir para Calendário')
  })
})
