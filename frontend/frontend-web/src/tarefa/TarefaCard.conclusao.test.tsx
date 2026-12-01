import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { definirDuracaoConclusaoPadrao } from '../conclusao/useConclusaoAnimada'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import { ToastProvider } from '../feedback/ToastProvider'
import { execucaoConcluida, simularMovimentoReduzido } from '../test/conclusaoFixtures'
import { tarefa as tarefaFake } from '../test/revisaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import * as tarefaApi from './api/tarefaApi'
import { TarefaCard } from './TarefaCard'

vi.mock('../auth/api/meApi', () => ({
  buscarMe: vi.fn().mockResolvedValue({
    id: 'u-1',
    nome: 'Teste',
    email: 't@t.com',
    xpTotal: 0,
    nivel: 1,
    xpNoNivel: 0,
    xpParaProximoNivel: 10,
  }),
}))
vi.mock('../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../execucao/api/execucaoApi')>()
  return {
    ...actual,
    buscarSessaoAtiva: vi.fn().mockResolvedValue(null),
    listarExecucoes: vi.fn().mockResolvedValue({ planoAprovado: null, itens: [] }),
  }
})
vi.mock('./api/tarefaApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/tarefaApi')>()
  return { ...actual, iniciarTarefaSessao: vi.fn(), concluirTarefaDireto: vi.fn() }
})
vi.mock('../planner/data', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../planner/data')>()
  return { ...actual, dataHojeIso: () => '2026-10-20' }
})

const pendente = tarefaFake({
  id: 't-1',
  titulo: 'Estudar',
  descricao: '',
  prioridade: 'ALTA',
  prazo: '2030-01-01T12:00:00Z',
  status: 'PENDENTE',
  duracaoMinutos: 60,
  restanteMinutos: 60,
})

const onSessaoAlterada = vi.fn()

function renderCard() {
  return render(
    <ToastProvider>
      <XpProgressProvider>
        <SessaoAtivaProvider>
          <MemoryRouter>
            <TarefaCard
              tarefa={pendente}
              visao="todas"
              search=""
              onExcluir={vi.fn()}
              onRestaurar={vi.fn()}
              onSessaoAlterada={onSessaoAlterada}
            />
          </MemoryRouter>
        </SessaoAtivaProvider>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

async function concluir() {
  const user = userEvent.setup()
  await user.click(await screen.findByRole('button', { name: /concluir estudar/i }))
  await user.click(await screen.findByRole('button', { name: /15 min/i }))
}

const card = () => document.querySelector('article.tarefa-card')

describe('TarefaCard: animação de conclusão (#111)', () => {
  beforeEach(() => {
    definirDuracaoConclusaoPadrao(250)
    simularMovimentoReduzido(false)
    onSessaoAlterada.mockReset()
    vi.mocked(tarefaApi.concluirTarefaDireto).mockReset()
  })
  afterEach(() => {
    definirDuracaoConclusaoPadrao(0)
    vi.unstubAllGlobals()
  })

  it('2xx com 25 XP aplica a animação, mostra "+25 XP" e só então avisa a lista', async () => {
    vi.mocked(tarefaApi.concluirTarefaDireto).mockResolvedValue(execucaoConcluida(25))
    renderCard()
    await concluir()

    await waitFor(() => expect(card()).toHaveClass('conclusao--meta'))
    expect(document.querySelector('.conclusao__xp')).toHaveTextContent('+25 XP')
    expect(screen.getAllByText('+25 XP').length).toBe(2)
    expect(onSessaoAlterada).not.toHaveBeenCalled()
    await waitFor(() => expect(onSessaoAlterada).toHaveBeenCalledTimes(1))
    expect(card()).not.toHaveClass('conclusao')
  })

  it('sem xp na resposta anima sem o chip "+N XP"', async () => {
    vi.mocked(tarefaApi.concluirTarefaDireto).mockResolvedValue(execucaoConcluida(null))
    renderCard()
    await concluir()

    await waitFor(() => expect(card()).toHaveClass('conclusao--meta'))
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(document.querySelector('.conclusao__check')).not.toBeNull()
  })

  it('durante a animação os botões ficam desabilitados e há uma só conclusão enviada', async () => {
    vi.mocked(tarefaApi.concluirTarefaDireto).mockResolvedValue(execucaoConcluida(25))
    renderCard()
    await concluir()

    await waitFor(() => expect(card()).toHaveClass('conclusao--meta'))
    expect(screen.getByRole('button', { name: /concluir estudar/i })).toBeDisabled()
    expect(screen.getByRole('button', { name: /iniciar estudar/i })).toBeDisabled()
    await waitFor(() => expect(onSessaoAlterada).toHaveBeenCalledTimes(1))
    expect(tarefaApi.concluirTarefaDireto).toHaveBeenCalledTimes(1)
  })

  it('cancelar o seletor de duração não envia nem anima', async () => {
    const user = userEvent.setup()
    renderCard()
    await user.click(await screen.findByRole('button', { name: /concluir estudar/i }))
    await user.click(await screen.findByRole('button', { name: /cancelar/i }))

    expect(tarefaApi.concluirTarefaDireto).not.toHaveBeenCalled()
    expect(card()).not.toHaveClass('conclusao')
  })

  it.each([
    ['409', new ApiError(409, 'Tarefa já concluída')],
    ['500', new ApiError(500, 'Erro interno do servidor')],
    ['HTML do proxy', new ApiError(200, 'Resposta inválida da API (não é JSON).')],
  ])('erro %s mantém o card pendente, sem animação, com a mensagem de erro', async (_nome, erro) => {
    vi.mocked(tarefaApi.concluirTarefaDireto).mockRejectedValue(erro)
    renderCard()
    await concluir()

    expect(await screen.findByText(erro.message)).toBeInTheDocument()
    expect(card()).not.toHaveClass('conclusao')
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(onSessaoAlterada).not.toHaveBeenCalled()
  })

  it('com movimento reduzido mostra o estado final sem classe de movimento, e o toast é status', async () => {
    simularMovimentoReduzido(true)
    vi.mocked(tarefaApi.concluirTarefaDireto).mockResolvedValue(execucaoConcluida(25))
    renderCard()
    await concluir()

    await waitFor(() => expect(card()).toHaveClass('conclusao--reduzido'))
    expect(card()).not.toHaveClass('conclusao--movimento')
    expect(document.querySelector('.conclusao__xp')).toBeNull()
    expect(document.querySelector('.conclusao__varredura')).toBeNull()
    expect(screen.getByRole('status')).toHaveTextContent('+25 XP')
  })
})
