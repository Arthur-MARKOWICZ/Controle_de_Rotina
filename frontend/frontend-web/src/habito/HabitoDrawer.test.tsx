import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import * as objetivoApi from '../objetivo/api/objetivoApi'
import type { ObjetivoResponse } from '../objetivo/api/objetivoApi'
import * as habitoApi from './api/habitoApi'
import type { HabitoResponse } from './api/habitoApi'
import { HabitoDrawer } from './HabitoDrawer'

vi.mock('../execucao/SessaoAtivaContext', () => ({
  useSessaoAtiva: () => ({ sessao: null }),
}))

vi.mock('../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn(),
}))

vi.mock('../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return {
    ...actual,
    criarHabito: vi.fn(),
    buscarHabito: vi.fn(),
    atualizarHabito: vi.fn(),
    excluirHabito: vi.fn(),
    restaurarHabito: vi.fn(),
    buscarHistoricoHabito: vi.fn(),
  }
})

const habito: HabitoResponse = {
  id: 'h-1',
  titulo: 'Correr',
  descricao: null,
  duracaoMinutos: 30,
  diasSemana: ['SEGUNDA'],
  horarioPreferencial: null,
  status: 'ATIVO',
  streakAtual: 1,
  melhorStreak: 3,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

const objetivoAtivo: ObjetivoResponse = {
  id: 'o1',
  titulo: 'Correr 10 km',
  descricao: null,
  prazo: null,
  status: 'ATIVO',
  concluidoEm: null,
  arquivadoEm: null,
  createdAt: '2026-11-01T12:00:00Z',
  updatedAt: '2026-11-01T12:00:00Z',
  progresso: null,
}

const aoCriar = vi.fn()
const aoAtualizar = vi.fn()

function ListaFake() {
  return <Outlet context={{ aoCriar, aoAtualizar }} />
}

function renderDrawer(path: string) {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/habitos" element={<ListaFake />}>
            <Route path="nova" element={<HabitoDrawer />} />
            <Route path=":id" element={<HabitoDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

describe('HabitoDrawer', () => {
  beforeEach(() => {
    aoCriar.mockReset()
    aoAtualizar.mockReset()
    vi.mocked(habitoApi.criarHabito).mockReset()
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.atualizarHabito).mockReset()
    vi.mocked(habitoApi.excluirHabito).mockReset()
    vi.mocked(habitoApi.restaurarHabito).mockReset()
    vi.mocked(habitoApi.buscarHistoricoHabito).mockReset().mockResolvedValue([])
    vi.mocked(objetivoApi.listarObjetivos).mockReset()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue({
      content: [objetivoAtivo],
      page: { size: 100, number: 0, totalElements: 1, totalPages: 1 },
    })
  })

  it('cria hábito válido e notifica a lista', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => {
      expect(habitoApi.criarHabito).toHaveBeenCalled()
    })
    expect(aoCriar).toHaveBeenCalledWith(habito)
    expect(await screen.findByText('Hábito criado')).toBeInTheDocument()
  })

  it('não chama a API quando a validação falha (nenhum dia)', async () => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Meditar')
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText(/pelo menos um dia/i)).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
    expect(aoCriar).not.toHaveBeenCalled()
  })

  it('criar com "Todos os dias" envia os 7 dias', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /todos os dias/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.criarHabito).mock.calls[0][0].diasSemana).toHaveLength(7)
  })

  it('Limpar + salvar mostra a mensagem dos atalhos e não chama a API', async () => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: /dias úteis/i }))
    await user.click(screen.getByRole('button', { name: /^limpar$/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(await screen.findByText(/use os atalhos/i)).toBeInTheDocument()
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('editar: atalho "Fins de semana" é salvo substituindo os dias', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    await screen.findByDisplayValue('Correr')
    await user.click(screen.getByRole('button', { name: /fins de semana/i }))
    await user.click(screen.getByRole('button', { name: /salvar/i }))

    await waitFor(() => expect(habitoApi.atualizarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.atualizarHabito).mock.calls[0][1].diasSemana).toEqual([
      'SABADO',
      'DOMINGO',
    ])
  })

  it('chip 60 envia duracaoMinutos 60 ao criar', async () => {
    vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: '60' }))
    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    await waitFor(() => expect(habitoApi.criarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.criarHabito).mock.calls[0][0].duracaoMinutos).toBe(60)
  })

  it('"Outro" = 20 não chama a API e mostra o erro de múltiplo', async () => {
    const user = userEvent.setup()
    renderDrawer('/habitos/nova')

    await user.type(screen.getByLabelText('Título'), 'Correr')
    await user.click(screen.getByRole('button', { name: 'Outro' }))
    await user.clear(screen.getByLabelText('Duração (minutos)'))
    await user.type(screen.getByLabelText('Duração (minutos)'), '20')
    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    await user.click(screen.getByRole('button', { name: /criar hábito/i }))

    expect(screen.getByLabelText('Duração (minutos)')).toHaveAccessibleDescription(/múltiplo de 15/)
    expect(habitoApi.criarHabito).not.toHaveBeenCalled()
  })

  it('editar hábito de 75 min abre "Outro" e envia 75', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue({ ...habito, duracaoMinutos: 75 })
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    const titulo = await screen.findByLabelText('Título')
    expect(screen.getByLabelText('Duração (minutos)')).toHaveValue(75)
    await user.type(titulo, '!')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => expect(habitoApi.atualizarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.atualizarHabito).mock.calls[0][1].duracaoMinutos).toBe(75)
  })

  it('hábito excluído: atalhos desabilitados e dias intactos', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue({
      ...habito,
      deletada: true,
      deletedAt: '2026-11-01T00:00:00Z',
    })
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    await screen.findByDisplayValue('Correr')
    const todos = screen.getByRole('button', { name: /todos os dias/i })
    expect(todos).toBeDisabled()
    await user.click(todos)
    expect(screen.getByRole('checkbox', { name: /segunda/i })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: /terça/i })).not.toBeChecked()
  })

  it('carrega hábito existente para edição', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
    renderDrawer('/habitos/h-1')

    expect(await screen.findByDisplayValue('Correr')).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Estado' })).toHaveTextContent('Sequência 1 · Melhor 3')
  })

  it('mostra erro e não preenche o form quando buscar falha', async () => {
    vi.mocked(habitoApi.buscarHabito).mockRejectedValue(new ApiError(404, 'Hábito não encontrado'))
    renderDrawer('/habitos/h-sumiu')

    expect(await screen.findByText('Hábito não encontrado')).toBeInTheDocument()
    expect(screen.queryByDisplayValue('Correr')).not.toBeInTheDocument()
  })

  it('salva edição e atualiza o contexto', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, titulo: 'Correr 5km' })
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    const titulo = await screen.findByLabelText('Título')
    await user.clear(titulo)
    await user.type(titulo, 'Correr 5km')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    await waitFor(() => {
      expect(habitoApi.atualizarHabito).toHaveBeenCalledWith(
        'h-1',
        expect.objectContaining({ titulo: 'Correr 5km' }),
      )
    })
    expect(aoAtualizar).toHaveBeenCalled()
  })

  it('mostra erro de API ao salvar e preserva os valores digitados', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
    vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(new ApiError(409, 'Título duplicado'))
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    const titulo = await screen.findByLabelText('Título')
    await user.clear(titulo)
    await user.type(titulo, 'Duplicado')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(await screen.findByText('Título duplicado')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Duplicado')
    expect(aoAtualizar).not.toHaveBeenCalled()
  })

  it('envia lembretes marcados e, em erro 400 do servidor, mostra a mensagem e mantém os valores', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue({
      ...habito,
      horarioPreferencial: '07:00:00',
      lembretesMinutosAntes: [10],
    })
    vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(
      new ApiError(400, 'Antecedência de lembrete inválida'),
    )
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    await screen.findByDisplayValue('Correr')
    await user.click(screen.getByRole('checkbox', { name: /na hora/i }))
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(await screen.findByText('Antecedência de lembrete inválida')).toBeInTheDocument()
    expect(vi.mocked(habitoApi.atualizarHabito).mock.calls[0][1].lembretesMinutosAntes).toEqual([0, 10])
    expect(screen.getByRole('checkbox', { name: /na hora/i })).toBeChecked()
    expect(aoAtualizar).not.toHaveBeenCalled()
  })

  it('não exclui quando o usuário cancela a confirmação', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    await screen.findByDisplayValue('Correr')
    await user.click(screen.getByRole('button', { name: /excluir hábito/i }))
    const dialogo = await screen.findByRole('dialog', { name: /excluir hábito/i })
    await user.click(within(dialogo).getByRole('button', { name: /^cancelar$/i }))

    expect(habitoApi.excluirHabito).not.toHaveBeenCalled()
    expect(screen.getByDisplayValue('Correr')).toBeInTheDocument()
  })

  it('mostra erro quando restaurar falha e mantém o hábito excluído', async () => {
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue({
      ...habito,
      deletada: true,
      deletedAt: '2026-11-01T00:00:00Z',
    })
    vi.mocked(habitoApi.restaurarHabito).mockRejectedValue(new ApiError(500, 'Falha ao restaurar'))
    const user = userEvent.setup()
    renderDrawer('/habitos/h-1')

    await user.click(await screen.findByRole('button', { name: /restaurar/i }))

    expect(await screen.findByText('Falha ao restaurar')).toBeInTheDocument()
    expect(aoAtualizar).not.toHaveBeenCalled()
    expect(screen.getByRole('heading', { name: /hábito excluído/i })).toBeInTheDocument()
  })

  describe('seção Histórico', () => {
    it('não mostra a seção nem consulta o histórico ao criar', async () => {
      renderDrawer('/habitos/nova')

      expect(await screen.findByLabelText('Título')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Histórico' })).not.toBeInTheDocument()
      expect(habitoApi.buscarHistoricoHabito).not.toHaveBeenCalled()
    })

    it('mostra a seção com o histórico do hábito em edição', async () => {
      vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
      vi.mocked(habitoApi.buscarHistoricoHabito).mockResolvedValue([
        { data: '2026-11-10', minutosDedicados: 30, metaMinutos: 30, suficiente: true, origem: 'INFORMADO' },
      ])
      renderDrawer('/habitos/h-1')

      expect(await screen.findByRole('heading', { name: 'Histórico' })).toBeInTheDocument()
      expect(await screen.findByText('Meta atingida')).toBeInTheDocument()
      expect(habitoApi.buscarHistoricoHabito).toHaveBeenCalledWith('h-1')
    })

    it('erro no histórico não impede salvar o hábito', async () => {
      vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
      vi.mocked(habitoApi.buscarHistoricoHabito).mockRejectedValue(new ApiError(500, 'Erro interno'))
      vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, titulo: 'Correr 5km' })
      const user = userEvent.setup()
      renderDrawer('/habitos/h-1')

      expect(await screen.findByText(/não foi possível carregar o histórico/i)).toBeInTheDocument()
      const titulo = screen.getByLabelText('Título')
      await user.clear(titulo)
      await user.type(titulo, 'Correr 5km')
      await user.click(screen.getByRole('button', { name: /^salvar$/i }))

      await waitFor(() => {
        expect(habitoApi.atualizarHabito).toHaveBeenCalled()
      })
      expect(aoAtualizar).toHaveBeenCalled()
    })
  })
  describe('objetivos', () => {
    it('cria hábito vinculado ao objetivo escolhido', async () => {
      vi.mocked(habitoApi.criarHabito).mockResolvedValue(habito)
      const user = userEvent.setup()
      renderDrawer('/habitos/nova')

      await user.type(screen.getByLabelText('Título'), 'Correr')
      await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
      await user.click(screen.getByRole('button', { name: /escolher objetivos/i }))
      await user.click(await screen.findByRole('button', { name: 'Correr 10 km' }))
      await user.click(screen.getByRole('button', { name: /criar hábito/i }))

      await waitFor(() => {
        expect(habitoApi.criarHabito).toHaveBeenCalledWith(
          expect.objectContaining({ titulo: 'Correr', objetivoIds: ['o1'] }),
        )
      })
    })

    it('remover o chip e salvar desvincula enviando lista vazia', async () => {
      vi.mocked(habitoApi.buscarHabito).mockResolvedValue({
        ...habito,
        objetivos: [{ id: 'o1', titulo: 'Correr 10 km', status: 'ATIVO' }],
      })
      vi.mocked(habitoApi.atualizarHabito).mockResolvedValue(habito)
      const user = userEvent.setup()
      renderDrawer('/habitos/h-1')

      await user.click(await screen.findByRole('button', { name: 'Remover objetivo Correr 10 km' }))
      await user.click(screen.getByRole('button', { name: /^salvar$/i }))

      await waitFor(() => {
        expect(habitoApi.atualizarHabito).toHaveBeenCalledWith(
          'h-1',
          expect.objectContaining({ objetivoIds: [] }),
        )
      })
    })

    it('hábito vinculado a objetivo concluído mostra o chip com o status e o mantém ao salvar', async () => {
      vi.mocked(habitoApi.buscarHabito).mockResolvedValue({
        ...habito,
        objetivos: [{ id: 'o9', titulo: 'Perder 5 kg', status: 'CONCLUIDO' }],
      })
      vi.mocked(habitoApi.atualizarHabito).mockResolvedValue(habito)
      const user = userEvent.setup()
      renderDrawer('/habitos/h-1')

      const chip = await screen.findByRole('button', { name: 'Remover objetivo Perder 5 kg' })
      expect(chip).toHaveTextContent('Concluído')
      const titulo = screen.getByLabelText('Título')
      await user.type(titulo, '!')
      await user.click(screen.getByRole('button', { name: /^salvar$/i }))

      await waitFor(() => {
        expect(habitoApi.atualizarHabito).toHaveBeenCalledWith(
          'h-1',
          expect.objectContaining({ objetivoIds: ['o9'] }),
        )
      })
    })

    it('mudar só os objetivos pede confirmação de descarte ao fechar', async () => {
      vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
      const user = userEvent.setup()
      renderDrawer('/habitos/h-1')
      await screen.findByDisplayValue('Correr')

      await user.click(screen.getByRole('button', { name: /escolher objetivos/i }))
      await user.click(await screen.findByRole('button', { name: 'Correr 10 km' }))
      await user.keyboard('{Escape}')
      await user.keyboard('{Escape}')

      expect(await screen.findByText('Descartar?')).toBeInTheDocument()
      expect(habitoApi.atualizarHabito).not.toHaveBeenCalled()
    })

    it('409 por objetivo não ativo mostra a mensagem e mantém o drawer aberto', async () => {
      vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
      vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(
        new ApiError(409, 'Só é possível vincular a um objetivo ativo.'),
      )
      const user = userEvent.setup()
      renderDrawer('/habitos/h-1')
      await screen.findByDisplayValue('Correr')

      await user.click(screen.getByRole('button', { name: /escolher objetivos/i }))
      await user.click(await screen.findByRole('button', { name: 'Correr 10 km' }))
      await user.click(screen.getByRole('button', { name: /^salvar$/i }))

      expect(await screen.findByText('Só é possível vincular a um objetivo ativo.')).toBeInTheDocument()
      expect(screen.getByLabelText('Título')).toHaveValue('Correr')
    })
  })
  describe('descarte de alterações', () => {
    async function abrirEdicao(h: HabitoResponse = habito) {
      vi.mocked(habitoApi.buscarHabito).mockResolvedValue(h)
      const user = userEvent.setup()
      renderDrawer('/habitos/h-1')
      await screen.findByDisplayValue('Correr')
      return user
    }
    const fechar = () => screen.getByText('Fechar', { selector: 'button' })

    it('mudar título e fechar mostra a confirmação no rodapé, sem diálogo modal', async () => {
      const user = await abrirEdicao()
      await user.type(screen.getByLabelText('Título'), '!')
      expect(screen.getByText(/alterações não salvas/i)).toHaveAttribute('role', 'status')
      await user.click(fechar())

      expect(screen.getByText('Descartar?')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /continuar editando/i })).toBeInTheDocument()
      expect(screen.queryByRole('dialog', { name: /descartar/i })).not.toBeInTheDocument()
    })

    it('desmarcar e remarcar o dia não conta como alteração e fecha direto', async () => {
      const user = await abrirEdicao()
      const seg = screen.getByRole('checkbox', { name: /segunda/i })
      await user.click(seg)
      await user.click(seg)
      expect(screen.queryByText(/alterações não salvas/i)).not.toBeInTheDocument()
      await user.click(fechar())

      expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
    })

    it('Continuar editando mantém os valores e volta o rodapé ao normal', async () => {
      const user = await abrirEdicao()
      await user.type(screen.getByLabelText('Título'), '!')
      await user.click(fechar())
      await user.click(screen.getByRole('button', { name: /continuar editando/i }))

      expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
      expect(screen.getByLabelText('Título')).toHaveValue('Correr!')
      expect(screen.getByRole('button', { name: /^salvar$/i })).toBeEnabled()
    })

    it('Descartar fecha sem salvar', async () => {
      const user = await abrirEdicao()
      await user.type(screen.getByLabelText('Título'), '!')
      await user.click(fechar())
      await user.click(screen.getByRole('button', { name: /^descartar$/i }))

      expect(habitoApi.atualizarHabito).not.toHaveBeenCalled()
      await waitFor(() => expect(screen.queryByLabelText('Título')).not.toBeInTheDocument())
    })

    it('fechar duas vezes mantém uma única confirmação', async () => {
      const user = await abrirEdicao()
      await user.type(screen.getByLabelText('Título'), '!')
      await user.keyboard('{Escape}')
      await user.keyboard('{Escape}')
      await user.click(screen.getByLabelText('Fechar'))

      expect(screen.getAllByText('Descartar?')).toHaveLength(1)
    })

    it('hábito excluído fecha sem indicador nem confirmação', async () => {
      const user = await abrirEdicao({ ...habito, deletada: true, deletedAt: '2026-11-01T00:00:00Z' })
      expect(screen.queryByText(/alterações não salvas/i)).not.toBeInTheDocument()
      await user.click(fechar())

      expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
      await waitFor(() => expect(screen.queryByLabelText('Título')).not.toBeInTheDocument())
    })

    it('fechar enquanto salva não abre a confirmação', async () => {
      vi.mocked(habitoApi.atualizarHabito).mockReturnValue(new Promise(() => {}))
      const user = await abrirEdicao()
      await user.type(screen.getByLabelText('Título'), '!')
      await user.click(screen.getByRole('button', { name: /^salvar$/i }))
      await user.click(fechar())

      expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
    })

    it('Salvar começa desabilitado e habilita ao alterar', async () => {
      const user = await abrirEdicao()
      expect(screen.getByRole('button', { name: /^salvar$/i })).toBeDisabled()
      await user.type(screen.getByLabelText('Título'), '!')
      expect(screen.getByRole('button', { name: /^salvar$/i })).toBeEnabled()
    })

    it('depois de salvar o indicador some e Salvar desabilita', async () => {
      vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, titulo: 'Correr!' })
      const user = await abrirEdicao()
      await user.type(screen.getByLabelText('Título'), '!')
      await user.click(screen.getByRole('button', { name: /^salvar$/i }))

      await waitFor(() => expect(screen.queryByText(/alterações não salvas/i)).not.toBeInTheDocument())
      expect(screen.getByRole('button', { name: /^salvar$/i })).toBeDisabled()
    })

    it('criar mantém Criar hábito habilitado sem alterações', async () => {
      renderDrawer('/habitos/nova')
      expect(await screen.findByRole('button', { name: /criar hábito/i })).toBeEnabled()
    })
  })
})
