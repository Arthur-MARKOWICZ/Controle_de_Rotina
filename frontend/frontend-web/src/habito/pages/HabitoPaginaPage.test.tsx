import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as habitoApi from '../api/habitoApi'
import type { HabitoResponse } from '../api/habitoApi'
import { HabitoPaginaPage } from './HabitoPaginaPage'

vi.mock('../../execucao/SessaoAtivaContext', () => ({
  useSessaoAtiva: () => ({ sessao: null }),
}))

vi.mock('../../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn().mockResolvedValue({
    content: [
      {
        id: 'o1',
        titulo: 'Correr 10 km',
        status: 'ATIVO',
      },
    ],
    page: { size: 100, number: 0, totalElements: 1, totalPages: 1 },
  }),
}))

vi.mock('../../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

vi.mock('../api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/habitoApi')>()
  return {
    ...actual,
    buscarHabito: vi.fn(),
    atualizarHabito: vi.fn(),
    restaurarHabito: vi.fn(),
    buscarHistoricoHabito: vi.fn().mockResolvedValue([]),
    buscarHistoricoMetrica: vi.fn().mockResolvedValue([]),
  }
})

const habito: HabitoResponse = {
  id: 'h-1',
  titulo: 'Correr',
  descricao: null,
  duracaoMinutos: 30,
  diasSemana: ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA', 'SEXTA'],
  horarioPreferencial: '07:30:00',
  status: 'ATIVO',
  streakAtual: 5,
  melhorStreak: 12,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  deletedAt: null,
  deletada: false,
}

const excluido: HabitoResponse = { ...habito, deletada: true, deletedAt: '2026-02-01T10:00:00Z' }
const metrica: HabitoResponse = {
  ...habito,
  id: 'h-m',
  tipo: 'METRICA',
  duracaoMinutos: null,
  unidade: 'páginas',
  metaDiaria: 20,
}

function Url() {
  const l = useLocation()
  return <p data-testid="url">{l.pathname + l.search}</p>
}

function renderPagina(path = '/habitos/h-1') {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/habitos" element={<Url />} />
          <Route path="/habitos/:id" element={<HabitoPaginaPage />} />
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

async function abrir(h: HabitoResponse = habito, path = '/habitos/h-1') {
  vi.mocked(habitoApi.buscarHabito).mockResolvedValue(h)
  renderPagina(path)
  await screen.findByRole('heading', { level: 1, name: h.titulo })
}

const secao = (nome: string) => screen.getByRole('region', { name: nome })
const editar = (user: ReturnType<typeof userEvent.setup>, nome: string) =>
  user.click(screen.getByRole('button', { name: `Editar ${nome}` }))

describe('HabitoPaginaPage: leitura', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.atualizarHabito).mockReset()
    vi.mocked(habitoApi.restaurarHabito).mockReset()
  })

  it('hábito ativo mostra badge, resumos e nenhum campo editável', async () => {
    await abrir()

    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Ativo')
    expect(secao('Como medir')).toHaveTextContent('Por tempo · 30 min')
    expect(secao('Agenda')).toHaveTextContent('seg a sex · 07:30')
    expect(secao('Lembretes')).toHaveTextContent('Sem lembretes')
    expect(secao('Descrição')).toHaveTextContent('Sem descrição')
    expect(screen.getByText('Sequência', { exact: false })).toHaveTextContent('Sequência 5 · Melhor 12')
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /^Editar / })).toHaveLength(4)
  })

  it('hábito por quantidade mostra unidade e meta no resumo', async () => {
    await abrir(metrica)
    expect(secao('Como medir')).toHaveTextContent('Por quantidade · 20 páginas')
  })

  it('lembretes ligados aparecem no resumo', async () => {
    await abrir({ ...habito, lembretesMinutosAntes: [0, 10] })
    expect(secao('Lembretes')).toHaveTextContent('na hora, 10 min antes')
  })

  it('hábito inexistente ou de outro usuário mostra "Hábito não encontrado" e nenhuma seção', async () => {
    vi.mocked(habitoApi.buscarHabito).mockRejectedValue(new ApiError(404, 'Hábito não encontrado'))
    renderPagina('/habitos/h-x')

    expect(await screen.findByText('Hábito não encontrado')).toBeInTheDocument()
    expect(screen.queryByRole('region')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).not.toBeInTheDocument()
  })

  it('falha 500 ao carregar mostra o erro e "Tentar de novo" recarrega', async () => {
    const user = userEvent.setup()
    vi.mocked(habitoApi.buscarHabito).mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
    renderPagina()

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    vi.mocked(habitoApi.buscarHabito).mockResolvedValue(habito)
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Correr' })).toBeInTheDocument()
  })

  it('falha de rede ao carregar mostra a mensagem padrão', async () => {
    vi.mocked(habitoApi.buscarHabito).mockRejectedValue(new TypeError('Failed to fetch'))
    renderPagina()

    expect(await screen.findByText('Não foi possível carregar o hábito.')).toBeInTheDocument()
  })

  it('hábito excluído: badge Excluído, sem Editar e com Restaurar', async () => {
    await abrir(excluido)

    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Excluído')
    expect(screen.queryByRole('button', { name: /^Editar / })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Restaurar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mais ações do hábito' })).not.toBeInTheDocument()
  })

  it('restaurar volta ao estado ativo', async () => {
    const user = userEvent.setup()
    await abrir(excluido)
    vi.mocked(habitoApi.restaurarHabito).mockResolvedValue(habito)

    await user.click(screen.getByRole('button', { name: 'Restaurar' }))

    await waitFor(() => expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Ativo'))
    expect(screen.getAllByRole('button', { name: /^Editar / })).toHaveLength(4)
  })

  it('restaurar com falha mostra o erro e mantém o hábito excluído', async () => {
    const user = userEvent.setup()
    await abrir(excluido)
    vi.mocked(habitoApi.restaurarHabito).mockRejectedValue(new ApiError(500, 'Falha ao restaurar'))

    await user.click(screen.getByRole('button', { name: 'Restaurar' }))

    expect(await screen.findByText('Falha ao restaurar')).toBeInTheDocument()
    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Excluído')
  })
})

describe('HabitoPaginaPage: edição por seção', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.atualizarHabito).mockReset()
  })

  it('salvar a agenda envia só os campos dela e atualiza só o resumo dela', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, horarioPreferencial: '08:00:00' })

    await editar(user, 'agenda')
    fireEvent.change(screen.getByLabelText(/horário preferencial/i), { target: { value: '08:00' } })
    await user.click(screen.getByRole('button', { name: 'Salvar agenda' }))

    await waitFor(() => expect(secao('Agenda')).toHaveTextContent('seg a sex · 08:00'))
    expect(habitoApi.atualizarHabito).toHaveBeenCalledWith('h-1', {
      diasSemana: habito.diasSemana,
      horarioPreferencial: '08:00',
      lembretesMinutosAntes: [],
    })
    expect(secao('Como medir')).toHaveTextContent('Por tempo · 30 min')
    expect(screen.queryByRole('button', { name: 'Salvar agenda' })).not.toBeInTheDocument()
  })

  it('salvar Como medir envia título e duração, sem os campos de outras seções', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, titulo: 'Correr 5km' })

    await editar(user, 'como medir')
    const titulo = screen.getByLabelText('Título')
    await user.clear(titulo)
    await user.type(titulo, 'Correr 5km')
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Correr 5km' })).toBeInTheDocument()
    expect(habitoApi.atualizarHabito).toHaveBeenCalledWith('h-1', { titulo: 'Correr 5km', duracaoMinutos: 30 })
  })

  it('hábito de 75 min abre "Outro" e preserva a duração ao salvar', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, duracaoMinutos: 75 })
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, duracaoMinutos: 75 })

    await editar(user, 'como medir')
    expect(screen.getByLabelText('Duração (minutos)')).toHaveValue(75)
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    await waitFor(() => expect(habitoApi.atualizarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.atualizarHabito).mock.calls[0][1].duracaoMinutos).toBe(75)
  })

  it('hábito por quantidade salva unidade e meta sem duração e mostra o tipo fixo', async () => {
    const user = userEvent.setup()
    await abrir(metrica, '/habitos/h-m')
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...metrica, metaDiaria: 25 })

    await editar(user, 'como medir')
    expect(screen.getByText(/Por quantidade \(não pode ser alterado\)/)).toBeInTheDocument()
    const meta = screen.getByLabelText('Meta diária')
    await user.clear(meta)
    await user.type(meta, '25')
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    await waitFor(() => expect(secao('Como medir')).toHaveTextContent('Por quantidade · 25 páginas'))
    expect(habitoApi.atualizarHabito).toHaveBeenCalledWith('h-m', {
      titulo: 'Correr',
      unidade: 'páginas',
      metaDiaria: 25,
    })
    expect(habitoApi.buscarHistoricoHabito).not.toHaveBeenCalledWith('h-m')
    expect(habitoApi.buscarHistoricoMetrica).toHaveBeenCalledWith('h-m')
  })

  it('cancelar restaura os valores e não envia nada', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'agenda')
    fireEvent.change(screen.getByLabelText(/horário preferencial/i), { target: { value: '09:15' } })
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(secao('Agenda')).toHaveTextContent('seg a sex · 07:30')
    expect(habitoApi.atualizarHabito).not.toHaveBeenCalled()
    await editar(user, 'agenda')
    expect(screen.getByLabelText(/horário preferencial/i)).toHaveValue('07:30')
  })

  it('limpar o horário envia horário nulo e lembretes vazios', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, lembretesMinutosAntes: [0] })
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, horarioPreferencial: null })

    await editar(user, 'agenda')
    await user.click(screen.getByRole('button', { name: 'Limpar horário' }))
    await user.click(screen.getByRole('button', { name: 'Salvar agenda' }))

    await waitFor(() => expect(habitoApi.atualizarHabito).toHaveBeenCalled())
    expect(vi.mocked(habitoApi.atualizarHabito).mock.calls[0][1]).toMatchObject({
      horarioPreferencial: null,
      lembretesMinutosAntes: [],
    })
  })

  it('lembretes: envia os marcados e, no 400, mostra a mensagem e mantém os valores', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, lembretesMinutosAntes: [10] })
    vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(
      new ApiError(400, 'Antecedência de lembrete inválida'),
    )

    await editar(user, 'lembretes')
    await user.click(screen.getByRole('checkbox', { name: /na hora/i }))
    await user.click(screen.getByRole('button', { name: 'Salvar lembretes' }))

    expect(await screen.findByText('Antecedência de lembrete inválida')).toBeInTheDocument()
    expect(habitoApi.atualizarHabito).toHaveBeenCalledWith('h-1', { lembretesMinutosAntes: [0, 10] })
    expect(screen.getByRole('checkbox', { name: /na hora/i })).toBeChecked()
  })

  it('descrição: remover o objetivo desvincula enviando lista vazia', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, objetivos: [{ id: 'o1', titulo: 'Correr 10 km', status: 'ATIVO' }] })
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue(habito)

    expect(secao('Descrição')).toHaveTextContent('Objetivos: Correr 10 km')
    await editar(user, 'descrição')
    await user.click(await screen.findByRole('button', { name: 'Remover objetivo Correr 10 km' }))
    await user.click(screen.getByRole('button', { name: 'Salvar descrição' }))

    await waitFor(() =>
      expect(habitoApi.atualizarHabito).toHaveBeenCalledWith('h-1', {
        descricao: null,
        tagIds: [],
        objetivoIds: [],
      }),
    )
  })

  it('descrição em branco é enviada como nula', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, descricao: 'Antiga' })
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue({ ...habito, descricao: null })

    await editar(user, 'descrição')
    const campo = screen.getByRole('textbox', { name: /descrição/i })
    await user.clear(campo)
    await user.click(screen.getByRole('button', { name: 'Salvar descrição' }))

    await waitFor(() => expect(secao('Descrição')).toHaveTextContent('Sem descrição'))
    expect(vi.mocked(habitoApi.atualizarHabito).mock.calls[0][1].descricao).toBeNull()
  })

  it('duração 0 mostra o erro no campo, não envia e mantém a seção aberta', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'como medir')
    await user.click(screen.getByRole('button', { name: 'Outro' }))
    fireEvent.change(screen.getByLabelText('Duração (minutos)'), { target: { value: '0' } })
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    expect(await screen.findByText(/no mínimo 15 minutos/)).toBeInTheDocument()
    expect(habitoApi.atualizarHabito).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Salvar como medir' })).toBeInTheDocument()
  })

  it('erro de outra seção não bloqueia salvar a seção aberta', async () => {
    const user = userEvent.setup()
    await abrir({ ...habito, descricao: 'x'.repeat(2001) })
    vi.mocked(habitoApi.atualizarHabito).mockResolvedValue(habito)

    await editar(user, 'agenda')
    await user.click(screen.getByRole('button', { name: 'Salvar agenda' }))

    await waitFor(() => expect(habitoApi.atualizarHabito).toHaveBeenCalled())
  })

  it('título vazio em Como medir mostra o erro e foca o campo', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'como medir')
    await user.clear(screen.getByLabelText('Título'))
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    expect(await screen.findByText('Informe o título.')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveFocus()
    expect(habitoApi.atualizarHabito).not.toHaveBeenCalled()
  })

  it('400 do servidor mantém a seção aberta com o título do erro e os valores digitados', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(new ApiError(400, 'Dados inválidos'))

    await editar(user, 'como medir')
    await user.type(screen.getByLabelText('Título'), '!')
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    expect(await screen.findByText('Dados inválidos')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Correr!')
  })

  it('409 de título duplicado em Como medir mostra a mensagem, mantém o texto digitado e o h1 antigo', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(
      new ApiError(409, 'Já existe um hábito com este título.', 'Hábito já existe', { titulo: 'Ler' }),
    )

    await editar(user, 'como medir')
    const titulo = screen.getByLabelText('Título')
    await user.clear(titulo)
    await user.type(titulo, 'Ler')
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    expect(await screen.findByText('Já existe um hábito com este título.')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Ler')
    expect(screen.getByRole('button', { name: 'Salvar como medir' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'Correr' })).toBeInTheDocument()
  })

  it('409 mostra a mensagem do servidor e mantém a seção aberta', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(
      new ApiError(409, 'Só é possível vincular a um objetivo ativo.'),
    )

    await editar(user, 'descrição')
    await user.click(screen.getByRole('button', { name: 'Escolher objetivos' }))
    await user.click(await screen.findByRole('button', { name: 'Correr 10 km' }))
    await user.click(screen.getByRole('button', { name: 'Salvar descrição' }))

    expect(await screen.findByText('Só é possível vincular a um objetivo ativo.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar descrição' })).toBeInTheDocument()
  })

  it('falha de rede mostra "Não foi possível salvar o hábito." e mantém os valores', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.atualizarHabito).mockRejectedValue(new TypeError('Failed to fetch'))

    await editar(user, 'como medir')
    await user.type(screen.getByLabelText('Título'), '!')
    await user.click(screen.getByRole('button', { name: 'Salvar como medir' }))

    expect(await screen.findByText('Não foi possível salvar o hábito.')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Correr!')
  })

  it('duplo clique em Salvar envia uma única requisição', async () => {
    const user = userEvent.setup()
    await abrir()
    vi.mocked(habitoApi.atualizarHabito).mockReturnValue(new Promise(() => {}))

    await editar(user, 'como medir')
    const salvar = screen.getByRole('button', { name: 'Salvar como medir' })
    await user.click(salvar)
    await user.click(screen.getByRole('button', { name: 'Salvando…' }))

    expect(habitoApi.atualizarHabito).toHaveBeenCalledTimes(1)
  })

  it('abrir outra seção sem alterações troca direto', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'agenda')
    await user.click(screen.getByRole('button', { name: 'Editar lembretes' }))

    expect(screen.queryByRole('button', { name: 'Salvar agenda' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar lembretes' })).toBeInTheDocument()
  })

  it('abrir outra seção com alterações pede para salvar ou descartar', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'agenda')
    fireEvent.change(screen.getByLabelText(/horário preferencial/i), { target: { value: '09:00' } })
    await user.click(screen.getByRole('button', { name: 'Editar lembretes' }))

    const aviso = screen.getByRole('alert')
    expect(aviso).toHaveTextContent('Salve ou descarte as alterações de Agenda antes de editar Lembretes')
    expect(screen.getByRole('button', { name: 'Salvar agenda' })).toBeInTheDocument()

    await user.click(within(aviso).getByRole('button', { name: 'Continuar editando' }))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByLabelText(/horário preferencial/i)).toHaveValue('09:00')

    await user.click(screen.getByRole('button', { name: 'Editar lembretes' }))
    await user.click(screen.getByRole('button', { name: 'Descartar alterações' }))

    expect(screen.getByRole('button', { name: 'Salvar lembretes' })).toBeInTheDocument()
    expect(secao('Agenda')).toHaveTextContent('seg a sex · 07:30')
    expect(habitoApi.atualizarHabito).not.toHaveBeenCalled()
  })
})

describe('HabitoPaginaPage: saída com alterações pendentes', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.buscarHabito).mockReset()
    vi.mocked(habitoApi.atualizarHabito).mockReset()
  })

  it('voltar sem alterações abre a lista direto, preservando a query', async () => {
    const user = userEvent.setup()
    await abrir(habito, '/habitos/h-1?tags=saude')

    await user.click(screen.getByRole('button', { name: '← Hábitos' }))

    expect(screen.getByTestId('url')).toHaveTextContent('/habitos?tags=saude')
  })

  it('voltar com a seção aberta mas sem mudar nada também sai direto', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'agenda')
    await user.click(screen.getByRole('button', { name: '← Hábitos' }))

    expect(screen.getByTestId('url')).toBeInTheDocument()
    expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
  })

  it('voltar com seção alterada pergunta "Descartar?"; Continuar editando mantém a página', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'como medir')
    await user.type(screen.getByLabelText('Título'), '!')
    await user.click(screen.getByRole('button', { name: '← Hábitos' }))

    expect(screen.getByText('Descartar?')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Continuar editando' }))
    expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Correr!')
    expect(screen.queryByTestId('url')).not.toBeInTheDocument()
  })

  it('Descartar sai para a lista sem salvar', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'como medir')
    await user.type(screen.getByLabelText('Título'), '!')
    await user.click(screen.getByRole('button', { name: '← Hábitos' }))
    await user.click(screen.getByRole('button', { name: 'Descartar' }))

    expect(screen.getByTestId('url')).toHaveTextContent('/habitos')
    expect(habitoApi.atualizarHabito).not.toHaveBeenCalled()
  })

  it('desmarcar e remarcar o dia não conta como alteração', async () => {
    const user = userEvent.setup()
    await abrir()

    await editar(user, 'agenda')
    const seg = screen.getByRole('checkbox', { name: /segunda/i })
    await user.click(seg)
    await user.click(seg)
    await user.click(screen.getByRole('button', { name: '← Hábitos' }))

    expect(screen.queryByText('Descartar?')).not.toBeInTheDocument()
  })

  it('fechar a aba com seção alterada dispara o aviso nativo; sem alteração, não', async () => {
    const user = userEvent.setup()
    await abrir()
    const evento = () => {
      const e = new Event('beforeunload', { cancelable: true })
      window.dispatchEvent(e)
      return e.defaultPrevented
    }

    expect(evento()).toBe(false)
    await editar(user, 'como medir')
    await user.type(screen.getByLabelText('Título'), '!')
    expect(evento()).toBe(true)
  })
})

describe('HabitoPaginaPage: cabeçalho de detalhe (#200)', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.buscarHabito).mockReset()
  })

  it('o cartão de destaque mostra sequência e melhor, e o badge fica ao lado do título', async () => {
    await abrir()

    expect(document.querySelector('.page-header__destaque')).toHaveTextContent('Sequência 5 · Melhor 12')
    expect(document.querySelector('.page-header__titulo-linha [data-testid="habito-status-badge"]')).toBeInTheDocument()
  })

  it('o link Voltar vem do cabeçalho e leva à lista de hábitos', async () => {
    const user = userEvent.setup()
    await abrir()

    await user.click(screen.getByRole('button', { name: /← Hábitos/ }))

    expect(await screen.findByTestId('url')).toHaveTextContent('/habitos')
  })

  it('excluído mostra o badge Excluído, só Restaurar e não oferece Pausar nem o menu ⋯', async () => {
    await abrir(excluido)

    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Excluído')
    expect(screen.getByRole('button', { name: 'Restaurar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pausar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mais ações do hábito' })).not.toBeInTheDocument()
  })

  it('pausado mostra o badge Pausado e a ação Reativar', async () => {
    await abrir({ ...habito, status: 'PAUSADO' })

    expect(screen.getByTestId('habito-status-badge')).toHaveTextContent('Pausado')
    expect(screen.getByRole('button', { name: 'Reativar' })).toBeInTheDocument()
  })

  it('sem sequência calculada omite o cartão e mantém título, badge e ações', async () => {
    await abrir({ ...habito, streakAtual: undefined, melhorStreak: undefined } as unknown as HabitoResponse)

    expect(document.querySelector('.page-header__destaque')).toBeNull()
    expect(screen.getByTestId('habito-status-badge')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pausar' })).toBeInTheDocument()
  })

  it('erro ao carregar mostra a mensagem, Tentar de novo e Voltar, sem o cartão', async () => {
    vi.mocked(habitoApi.buscarHabito).mockRejectedValue(new ApiError(500, 'Falha ao carregar o hábito'))
    renderPagina()

    expect(await screen.findByText('Falha ao carregar o hábito')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /← Hábitos/ })).toBeInTheDocument()
    expect(document.querySelector('.page-header__destaque')).toBeNull()
  })

  it('hábito de outro usuário (404) mostra Hábito não encontrado sem cartão', async () => {
    vi.mocked(habitoApi.buscarHabito).mockRejectedValue(new ApiError(404, 'não encontrado'))
    renderPagina()

    expect(await screen.findByText('Hábito não encontrado')).toBeInTheDocument()
    expect(document.querySelector('.page-header__destaque')).toBeNull()
  })
})
