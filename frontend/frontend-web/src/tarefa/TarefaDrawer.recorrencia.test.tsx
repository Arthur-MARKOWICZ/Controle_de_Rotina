import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { SessaoAtivaProvider } from '../execucao/SessaoAtivaContext'
import { ToastProvider } from '../feedback/ToastProvider'
import { tarefa as tarefaFake, pagina } from '../test/revisaoFixtures'
import { XpProgressProvider } from '../xp/XpProgressContext'
import * as tarefaApi from './api/tarefaApi'
import { TarefaDrawer } from './TarefaDrawer'

vi.mock('./api/tarefaApi', () => ({
  listarTarefas: vi.fn(),
  criarTarefa: vi.fn(),
  buscarTarefa: vi.fn(),
  atualizarTarefa: vi.fn(),
  excluirTarefa: vi.fn(),
}))

vi.mock('../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn().mockResolvedValue({
    content: [],
    page: { size: 100, number: 0, totalElements: 0, totalPages: 0 },
  }),
}))

vi.mock('../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

vi.mock('../auth/api/meApi', () => ({
  buscarMe: vi.fn().mockResolvedValue({ id: 'u-1', xpTotal: 0, nivel: 1 }),
}))

vi.mock('../execucao/api/execucaoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../execucao/api/execucaoApi')>()
  return {
    ...actual,
    listarExecucoes: vi.fn().mockResolvedValue({ planoAprovado: null, itens: [] }),
  }
})

const comum = tarefaFake({
  id: 't-1',
  titulo: 'Relatório',
  status: 'PENDENTE',
  prazo: '2030-06-01T15:00:00Z',
})
const recorrente = {
  ...comum,
  recorrencia: 'SEMANAL' as const,
  recorrenciaCopiarSubtarefas: true,
}

function renderFicha(path = '/tarefas/t-1') {
  const contexto = { projetosAtivos: [], aoAtualizar: vi.fn(), aoCriar: vi.fn() }
  render(
    <ToastProvider>
      <XpProgressProvider>
        <MemoryRouter initialEntries={[path]}>
          <SessaoAtivaProvider>
            <Routes>
              <Route path="/tarefas" element={<Outlet context={contexto} />}>
                <Route path="nova" element={<TarefaDrawer />} />
                <Route path=":id" element={<TarefaDrawer />} />
              </Route>
            </Routes>
          </SessaoAtivaProvider>
        </MemoryRouter>
      </XpProgressProvider>
    </ToastProvider>,
  )
}

type User = ReturnType<typeof userEvent.setup>

async function avancadas(user: User, acao: (dialogo: HTMLElement) => Promise<void> | void) {
  await user.click(await screen.findByRole('button', { name: /edições avançadas/i }))
  const dialogo = screen.getByRole('dialog', { name: /edições avançadas/i })
  await acao(dialogo)
  await user.click(within(dialogo).getByRole('button', { name: /^pronto$/i }))
}

const salvar = (user: User) => user.click(screen.getByRole('button', { name: /^salvar$/i }))

beforeEach(() => {
  vi.mocked(tarefaApi.listarTarefas).mockReset().mockResolvedValue(pagina([]))
  vi.mocked(tarefaApi.buscarTarefa).mockReset().mockResolvedValue(comum)
  vi.mocked(tarefaApi.atualizarTarefa).mockReset().mockResolvedValue(recorrente)
})

describe('TarefaDrawer — configurar repetição', () => {
  it('deve enviar a regra e a cópia de subtarefas marcada por padrão', async () => {
    const user = userEvent.setup()
    renderFicha()

    await avancadas(user, async (d) => {
      await user.selectOptions(within(d).getByLabelText(/^repetir$/i), 'SEMANAL')
      const caixa = within(d).getByLabelText(/copiar subtarefas nas próximas/i)
      expect(caixa).toBeChecked()
      expect(caixa.closest('label')).toHaveClass('chip')
      expect(caixa.closest('.field')).toBeNull()
    })
    await salvar(user)

    await waitFor(() =>
      expect(tarefaApi.atualizarTarefa).toHaveBeenCalledWith(
        't-1',
        expect.objectContaining({ recorrencia: 'SEMANAL', recorrenciaCopiarSubtarefas: true }),
      ),
    )
  })

  it('deve enviar recorrencia nula ao escolher não repetir', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue(recorrente)
    renderFicha()

    await avancadas(user, async (d) => {
      await user.selectOptions(within(d).getByLabelText(/^repetir$/i), '')
      expect(within(d).queryByLabelText(/copiar subtarefas/i)).not.toBeInTheDocument()
    })
    await salvar(user)

    await waitFor(() =>
      expect(tarefaApi.atualizarTarefa).toHaveBeenCalledWith(
        't-1',
        expect.objectContaining({ recorrencia: null }),
      ),
    )
  })

  it('não deve mostrar os controles em subtarefa', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue({ ...comum, parentId: 't-pai' })
    renderFicha()

    await avancadas(user, (d) => {
      expect(within(d).queryByLabelText(/^repetir$/i)).not.toBeInTheDocument()
    })
  })

  it('deve explicar que a repetição exige prazo e não enviar', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue({ ...comum, prazo: null })
    renderFicha()

    await avancadas(user, async (d) => {
      await user.selectOptions(within(d).getByLabelText(/^repetir$/i), 'DIARIA')
    })
    await salvar(user)

    expect(await screen.findByRole('alert')).toHaveTextContent(/repetição exige (um )?prazo/i)
    expect(tarefaApi.atualizarTarefa).not.toHaveBeenCalled()
  })

  it('deve exibir o erro do servidor e manter os valores preenchidos', async () => {
    const user = userEvent.setup()
    vi.mocked(tarefaApi.atualizarTarefa).mockRejectedValue(new ApiError(400, 'Regra recusada.'))
    renderFicha()

    await avancadas(user, async (d) => {
      await user.selectOptions(within(d).getByLabelText(/^repetir$/i), 'MENSAL')
    })
    await salvar(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Regra recusada.')
    await avancadas(user, (d) => {
      expect(within(d).getByLabelText(/^repetir$/i)).toHaveValue('MENSAL')
    })
  })
})

describe('TarefaDrawer — cancelar tarefa recorrente', () => {
  async function cancelarESalvar() {
    const user = userEvent.setup()
    renderFicha()
    await avancadas(user, async (d) => {
      await user.selectOptions(within(d).getByLabelText(/^status$/i), 'CANCELADA')
    })
    await salvar(user)
    const botao = await screen.findByRole('button', { name: /pular para a próxima/i })
    return { user, dialog: botao.closest('dialog') as HTMLElement }
  }

  beforeEach(() => {
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue(recorrente)
  })

  it('deve cancelar e pedir a próxima ao pular', async () => {
    const { user, dialog } = await cancelarESalvar()

    await user.click(within(dialog).getByRole('button', { name: /pular para a próxima/i }))

    await waitFor(() =>
      expect(tarefaApi.atualizarTarefa).toHaveBeenCalledWith(
        't-1',
        expect.objectContaining({ status: 'CANCELADA', proximaOcorrencia: true }),
      ),
    )
  })

  it('deve apenas cancelar ao encerrar a repetição', async () => {
    const { user, dialog } = await cancelarESalvar()

    await user.click(within(dialog).getByRole('button', { name: /encerrar repetição/i }))

    await waitFor(() => expect(tarefaApi.atualizarTarefa).toHaveBeenCalledTimes(1))
    const corpo = vi.mocked(tarefaApi.atualizarTarefa).mock.calls[0][1]
    expect(corpo.status).toBe('CANCELADA')
    expect(corpo.proximaOcorrencia).toBeFalsy()
  })

  it('não deve enviar nada ao voltar', async () => {
    const { user, dialog } = await cancelarESalvar()

    await user.click(within(dialog).getByRole('button', { name: /voltar/i }))

    expect(tarefaApi.atualizarTarefa).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: /^salvar$/i })).toBeEnabled()
  })

  it('deve avisar que as subtarefas também serão canceladas', async () => {
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue({ ...recorrente, temFilhos: true })

    const { dialog } = await cancelarESalvar()

    expect(dialog).toHaveTextContent(/subtarefas/i)
  })
})

describe('TarefaDrawer — recorrente vencida', () => {
  const vencida = { ...recorrente, status: 'ATRASADA' as const, prazo: '2020-06-01T15:00:00Z' }

  beforeEach(() => {
    vi.mocked(tarefaApi.buscarTarefa).mockResolvedValue(vencida)
  })

  async function carregar() {
    const user = userEvent.setup()
    renderFicha()
    await screen.findByDisplayValue('Relatório')
    return user
  }

  const corpoEnviado = () => vi.mocked(tarefaApi.atualizarTarefa).mock.calls[0][1]

  it('deve salvar sem reenviar o prazo inalterado', async () => {
    const user = await carregar()

    await salvar(user)

    await waitFor(() => expect(tarefaApi.atualizarTarefa).toHaveBeenCalledTimes(1))
    expect(corpoEnviado().prazo).toBeUndefined()
  })

  it.each([
    [/pular para a próxima/i, true],
    [/encerrar repetição/i, undefined],
  ])('deve cancelar pelo botão %s sem reenviar o prazo', async (botao, proxima) => {
    const user = await carregar()
    await avancadas(user, async (d) => {
      await user.selectOptions(within(d).getByLabelText(/^status$/i), 'CANCELADA')
    })
    await salvar(user)

    await user.click(await screen.findByRole('button', { name: botao }))

    await waitFor(() => expect(tarefaApi.atualizarTarefa).toHaveBeenCalledTimes(1))
    expect(corpoEnviado()).toMatchObject({ status: 'CANCELADA' })
    expect(corpoEnviado().proximaOcorrencia).toBe(proxima)
    expect(corpoEnviado().prazo).toBeUndefined()
  })
})
