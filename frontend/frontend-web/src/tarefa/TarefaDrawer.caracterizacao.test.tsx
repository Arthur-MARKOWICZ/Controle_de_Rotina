// Rede de segurança da issue #213: fixa o comportamento atual antes da quebra do arquivo.
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import * as objetivoApi from '../objetivo/api/objetivoApi'
import * as tagApi from '../tag/api/tagApi'
import { tarefa as tarefaFake } from '../test/revisaoFixtures'
import * as tarefaApi from './api/tarefaApi'
import type { TarefaResponse } from './api/tarefaApi'
import { TarefaDrawer } from './TarefaDrawer'

vi.mock('./api/tarefaApi', () => ({
  listarTarefas: vi.fn(),
  criarTarefa: vi.fn(),
  buscarTarefa: vi.fn(),
  atualizarTarefa: vi.fn(),
  excluirTarefa: vi.fn(),
  restaurarTarefa: vi.fn(),
  criarEsperaTarefa: vi.fn(),
  excluirEsperaTarefa: vi.fn(),
  reordenarTarefas: vi.fn(),
}))
vi.mock('../projeto/api/projetoApi', () => ({ listarProjetos: vi.fn() }))
vi.mock('../objetivo/api/objetivoApi', () => ({ listarObjetivos: vi.fn() }))
vi.mock('../tag/api/tagApi', () => ({
  listarTags: vi.fn(),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

const base: TarefaResponse = tarefaFake({
  id: 't-1',
  titulo: 'Estudar',
  descricao: 'Spring',
  prioridade: 'ALTA',
  prazo: '2030-06-01T15:00:00Z',
  status: 'PENDENTE',
  duracaoMinutos: 240,
  deletedAt: null,
  deletada: false,
})

const aoAtualizar = vi.fn()
const aoCriar = vi.fn()

function renderFicha(path = '/tarefas/t-1') {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <Link to="/tarefas/t-2">ir para t-2</Link>
        <Routes>
          <Route
            path="/tarefas"
            element={<Outlet context={{ projetosAtivos: [], aoAtualizar, aoCriar }} />}
          >
            <Route index element={<p>lista</p>} />
            <Route path="nova" element={<TarefaDrawer />} />
            <Route path=":id" element={<TarefaDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

function adiado<T>() {
  let resolve!: (v: T) => void
  let reject!: (e: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

const botao = (name: string | RegExp) => screen.getByRole('button', { name })
const titulo = () => screen.getByDisplayValue('Estudar')

async function desvincular() {
  await userEvent.click(botao(/edições avançadas/i))
  await userEvent.click(botao('Desvincular'))
}

describe('TarefaDrawer — caracterização', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(tagApi.listarTags).mockResolvedValue([])
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue(base)
    vi.mocked(tarefaApi.listarTarefas).mockResolvedValue({
      content: [],
      page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
    })
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue({
      content: [],
      page: { size: 100, number: 0, totalElements: 0, totalPages: 0 },
    })
  })

  it('deveMostrarErroSemFormularioQuandoCargaFalha', async () => {
    vi.mocked(tarefaApi.buscarTarefa).mockRejectedValue(new ApiError(404, 'x', 'x'))
    renderFicha()

    expect(await screen.findByText('Não foi possível carregar a tarefa.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^salvar$/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /excluir tarefa/i })).not.toBeInTheDocument()
  })

  it.each(['resolve', 'reject'] as const)(
    'deveDescartarRespostaVelhaAoTrocarDeTarefa (%s)',
    async (desfecho) => {
      const velha = adiado<TarefaResponse>()
      vi.mocked(tarefaApi.buscarTarefa)
        .mockReturnValueOnce(velha.promise)
        .mockResolvedValue({ ...base, id: 't-2', titulo: 'Segunda tarefa' })
      renderFicha()

      await userEvent.click(screen.getByRole('link', { name: 'ir para t-2' }))
      await screen.findByDisplayValue('Segunda tarefa')
      await act(async () =>
        desfecho === 'resolve' ? velha.resolve(base) : velha.reject(new Error('velha')),
      )

      expect(screen.getByDisplayValue('Segunda tarefa')).toBeInTheDocument()
      expect(screen.queryByText('Não foi possível carregar a tarefa.')).not.toBeInTheDocument()
    },
  )

  it.each([
    [new ApiError(409, 'Não pode excluir', 'x'), 'Não pode excluir'],
    [new Error('rede'), 'Não foi possível excluir a tarefa. Tente novamente.'],
  ])('deveManterTarefaQuandoExcluirFalha %#', async (erro, mensagem) => {
    vi.mocked(tarefaApi.excluirTarefa).mockRejectedValue(erro)
    renderFicha()
    await screen.findByDisplayValue('Estudar')

    await userEvent.click(botao('Excluir tarefa'))
    await userEvent.click(botao('Excluir'))

    expect(await screen.findByText(mensagem)).toBeInTheDocument()
    expect(botao('Excluir tarefa')).toBeEnabled()
    expect(aoAtualizar).not.toHaveBeenCalled()
  })

  it('deveContinuarExcluidaQuandoRestaurarFalha', async () => {
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue({ ...base, deletada: true })
    vi.mocked(tarefaApi.restaurarTarefa).mockRejectedValue(new ApiError(409, 'Não restaurou', 'x'))
    renderFicha()

    await userEvent.click(await screen.findByRole('button', { name: 'Restaurar tarefa' }))

    expect(await screen.findByText('Não restaurou')).toBeInTheDocument()
    expect(botao('Restaurar tarefa')).toBeEnabled()
    expect(aoAtualizar).not.toHaveBeenCalled()
  })

  it('deveManterVinculoQuandoDesvincularFalha', async () => {
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue({ ...base, projetoId: 'p', projetoNome: 'Velho' })
    vi.mocked(tarefaApi.atualizarTarefa).mockRejectedValue(new ApiError(500, 'Não desvinculou', 'x'))
    renderFicha()
    await screen.findByDisplayValue('Estudar')

    await desvincular()

    expect(await screen.findByText('Não desvinculou')).toBeInTheDocument()
    expect(botao('Desvincular')).toBeEnabled()
    expect(aoAtualizar).not.toHaveBeenCalled()
  })

  it('devePreservarEdicaoNaoSalvaAoDesvincular', async () => {
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue({ ...base, projetoId: 'p', projetoNome: 'Velho' })
    vi.mocked(tarefaApi.atualizarTarefa).mockResolvedValue(base)
    renderFicha()
    fireEvent.change(await screen.findByDisplayValue('Estudar'), { target: { value: 'Editado' } })

    await desvincular()
    await screen.findByText('Projeto desvinculado')
    await userEvent.click(botao('Pronto'))
    await userEvent.click(botao('Cancelar'))

    expect(screen.getByDisplayValue('Editado')).toBeInTheDocument()
    expect(screen.getByText('Descartar alterações?')).toBeInTheDocument()
  })

  it('deveVoltarAListaSoDepoisDeConfirmarDescarte', async () => {
    renderFicha()
    fireEvent.change(await screen.findByDisplayValue('Estudar'), { target: { value: 'Editado' } })

    fireEvent.keyDown(document, { key: 'Escape' })
    await screen.findByText('Descartar alterações?')
    // segundo Esc com o diálogo aberto é ignorado
    fireEvent.keyDown(document, { key: 'Escape' })
    await userEvent.click(botao('Descartar'))

    expect(await screen.findByText('lista')).toBeInTheDocument()
    expect(tarefaApi.atualizarTarefa).not.toHaveBeenCalled()
  })

  it('deveFocarEntradaDaDescricaoAoVoltarDaNota', async () => {
    renderFicha()
    await screen.findByDisplayValue('Estudar')

    await userEvent.click(botao(/spring|descrição/i))
    await userEvent.click(botao('Pronto'))

    expect(document.activeElement).toBe(botao(/spring|descrição/i))
    expect(titulo()).toBeInTheDocument()
  })

  it('deveOferecerAbrirATarefaCriadaNoToast', async () => {
    vi.mocked(tarefaApi.criarTarefa).mockResolvedValue({ ...base, id: 't-2' })
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue({ ...base, id: 't-2', titulo: 'Criada' })
    render(
      <ToastProvider>
        <MemoryRouter
          initialEntries={[
            {
              pathname: '/tarefas/nova',
              state: { titulo: 'Nova', prioridade: 'ALTA', duracaoMinutos: 30 },
            },
          ]}
        >
          <Routes>
            <Route
              path="/tarefas"
              element={<Outlet context={{ projetosAtivos: [], aoAtualizar, aoCriar }} />}
            >
              <Route index element={<p>lista</p>} />
              <Route path="nova" element={<TarefaDrawer />} />
              <Route path=":id" element={<TarefaDrawer />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </ToastProvider>,
    )

    await userEvent.click(botao('Criar tarefa'))
    await userEvent.click(await screen.findByRole('button', { name: 'Abrir' }))

    expect(aoCriar).toHaveBeenCalledWith(expect.objectContaining({ id: 't-2' }))
    await waitFor(() => expect(screen.getByDisplayValue('Criada')).toBeInTheDocument())
  })
})
