import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Outlet, Route, Routes, useLocation, type InitialEntry } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { adicionarDiasIso } from '../capacidade/semana'
import { ToastProvider } from '../feedback/ToastProvider'
import { dataHojeIso } from '../planner/data'
import * as habitoApi from '../habito/api/habitoApi'
import * as objetivoApi from './api/objetivoApi'
import type { ObjetivoResponse } from './api/objetivoApi'
import { ObjetivoDrawer } from './ObjetivoDrawer'

vi.mock('../habito/api/habitoApi', () => ({
  listarHabitos: vi.fn(),
}))

vi.mock('./api/objetivoApi', () => ({
  criarObjetivo: vi.fn(),
  buscarObjetivo: vi.fn(),
  atualizarObjetivo: vi.fn(),
}))

const aoSalvar = vi.fn()

function objetivo(parcial: Partial<ObjetivoResponse> = {}): ObjetivoResponse {
  return {
    id: 'obj-1',
    titulo: 'Perder 5 kg',
    descricao: 'Correr 3x',
    prazo: null,
    status: 'ATIVO',
    concluidoEm: null,
    arquivadoEm: null,
    createdAt: '2026-11-01T12:00:00Z',
    updatedAt: '2026-11-01T12:00:00Z',
    progresso: null,
    inicio: null,
    alvo: null,
    ...parcial,
  }
}

function ListaFake() {
  const location = useLocation()
  return (
    <>
      <p data-testid="location">{`${location.pathname}${location.search}`}</p>
      <p data-testid="state">{JSON.stringify(location.state)}</p>
      <Outlet context={{ aoSalvar }} />
    </>
  )
}

function renderDrawer(entries: InitialEntry[]) {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={entries} initialIndex={entries.length - 1}>
        <Routes>
          <Route path="/metas" element={<ListaFake />}>
            <Route path="nova" element={<ObjetivoDrawer />} />
          </Route>
          <Route path="/habitos/nova" element={<p data-testid="habito-novo" />} />
          <Route path="/metas/:id" element={<ListaFake />}>
            <Route path="editar" element={<ObjetivoDrawer />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

function drawer(nome: RegExp) {
  return screen.getByRole('dialog', { name: nome })
}

describe('ObjetivoDrawer', () => {
  beforeEach(() => {
    aoSalvar.mockReset()
    vi.mocked(objetivoApi.criarObjetivo).mockReset()
    vi.mocked(objetivoApi.buscarObjetivo).mockReset()
    vi.mocked(objetivoApi.atualizarObjetivo).mockReset()
  })

  it('cria objetivo só com título, fecha, recarrega a lista e mostra toast', async () => {
    vi.mocked(objetivoApi.criarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas', { pathname: '/metas/nova', state: { daLista: true } }])

    await user.type(screen.getByLabelText('Título'), '  Perder 5 kg ')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByText('Meta criada')).toBeInTheDocument()
    expect(objetivoApi.criarObjetivo).toHaveBeenCalledWith({
      titulo: 'Perder 5 kg',
      descricao: null,
      inicio: null,
      prazo: null,
      alvo: null,
    })
    expect(aoSalvar).toHaveBeenCalledOnce()
    await waitFor(() => {
      expect(screen.queryByRole('dialog', { name: /nova meta/i })).not.toBeInTheDocument()
    })
    expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas$/)
  })

  it('criar a partir da visão Encerradas fecha na visão Ativas, onde o objetivo aparece', async () => {
    vi.mocked(objetivoApi.criarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer([
      '/metas?status=CONCLUIDO',
      { pathname: '/metas/nova', search: '?status=CONCLUIDO', state: { daLista: true } },
    ])

    await user.type(screen.getByLabelText('Título'), 'Perder 5 kg')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas$/)
    })
  })

  it('edita o título, envia o PATCH e mostra "Meta atualizada"', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ prazo: '2099-12-31' }))
    vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo({ titulo: 'Perder 6 kg' }))
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    const titulo = await screen.findByDisplayValue('Perder 5 kg')
    await user.clear(titulo)
    await user.type(titulo, 'Perder 6 kg')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Meta atualizada')).toBeInTheDocument()
    expect(objetivoApi.atualizarObjetivo).toHaveBeenCalledWith('obj-1', {
      titulo: 'Perder 6 kg',
      descricao: 'Correr 3x',
      inicio: null,
      prazo: '2099-12-31',
      alvo: null,
    })
    expect(aoSalvar).toHaveBeenCalledOnce()
  })

  it('remover prazo envia prazo null e descrição vazia limpa a descrição', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ prazo: '2099-12-31' }))
    vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    await screen.findByDisplayValue('Perder 5 kg')
    await user.click(screen.getByRole('button', { name: 'Remover prazo' }))
    await user.clear(screen.getByLabelText('Descrição (opcional)'))
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => {
      expect(objetivoApi.atualizarObjetivo).toHaveBeenCalledWith('obj-1', {
        titulo: 'Perder 5 kg',
        descricao: '',
        inicio: null,
        prazo: null,
        alvo: null,
      })
    })
  })

  it('mantém prazo vencido inalterado sem erro e sem data mínima no campo', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ prazo: '2020-01-01' }))
    vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    const titulo = await screen.findByDisplayValue('Perder 5 kg')
    expect(screen.getByLabelText('Prazo (opcional)')).not.toHaveAttribute('min')
    await user.type(titulo, '!')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => {
      expect(objetivoApi.atualizarObjetivo).toHaveBeenCalledWith(
        'obj-1',
        expect.objectContaining({ prazo: '2020-01-01' }),
      )
    })
  })

  it('campo de prazo de objetivo novo tem hoje como data mínima', () => {
    renderDrawer(['/metas/nova'])

    expect(screen.getByLabelText('Prazo (opcional)')).toHaveAttribute('min', dataHojeIso())
  })

  it('título em branco mostra erro no título e não chama a API', async () => {
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await user.type(screen.getByLabelText('Título'), '   ')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Informe o título da meta.')
    expect(screen.getByLabelText('Título')).toHaveAttribute('aria-invalid', 'true')
    expect(objetivoApi.criarObjetivo).not.toHaveBeenCalled()
    expect(aoSalvar).not.toHaveBeenCalled()
  })

  it('prazo de ontem num objetivo novo mostra erro no prazo e não chama a API', async () => {
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await user.type(screen.getByLabelText('Título'), 'Ler 12 livros')
    fireEvent.change(screen.getByLabelText('Prazo (opcional)'), {
      target: { value: adicionarDiasIso(dataHojeIso(), -1) },
    })
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('O prazo não pode estar no passado.')
    expect(screen.getByLabelText('Prazo (opcional)')).toHaveAttribute('aria-invalid', 'true')
    expect(objetivoApi.criarObjetivo).not.toHaveBeenCalled()
  })

  it('erro 400 da API mantém o drawer aberto com os dados e mostra a mensagem', async () => {
    vi.mocked(objetivoApi.criarObjetivo).mockRejectedValue(
      new ApiError(400, 'O prazo não pode estar no passado.'),
    )
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await user.type(screen.getByLabelText('Título'), 'Ler 12 livros')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('O prazo não pode estar no passado.')
    expect(drawer(/nova meta/i)).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Ler 12 livros')
    expect(aoSalvar).not.toHaveBeenCalled()
    expect(screen.queryByText('Meta criada')).not.toBeInTheDocument()
  })

  it('objetivo não encontrado mostra a mensagem da API sem campos nem botão Salvar', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockRejectedValue(
      new ApiError(404, 'Meta inexistente ou sem permissão de acesso.'),
    )
    renderDrawer(['/metas/sumiu/editar'])

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Meta inexistente ou sem permissão de acesso.',
    )
    expect(screen.queryByLabelText('Título')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Salvar' })).not.toBeInTheDocument()
  })

  it('Esc com alteração pede descarte; continuar editando mantém os dados', async () => {
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await user.type(screen.getByLabelText('Título'), 'Aprender Kotlin')
    await user.keyboard('{Escape}')

    const confirmacao = await screen.findByRole('dialog', { name: /descartar meta/i })
    await user.click(within(confirmacao).getByRole('button', { name: 'Continuar editando' }))

    expect(drawer(/nova meta/i)).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('Aprender Kotlin')
  })

  it('fechar a criação sem alteração volta à mesma visão sem confirmação', async () => {
    const user = userEvent.setup()
    renderDrawer([
      '/metas?status=CONCLUIDO',
      { pathname: '/metas/nova', search: '?status=CONCLUIDO', state: { daLista: true } },
    ])

    await user.click(screen.getAllByRole('button', { name: 'Cancelar' })[0])

    expect(screen.queryByRole('dialog', { name: /descartar/i })).not.toBeInTheDocument()
    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent('/metas?status=CONCLUIDO')
    })
  })

  it('fechar a edição sem alteração volta ao detalhe, repassando a visão da lista', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ status: 'CONCLUIDO' }))
    const user = userEvent.setup()
    renderDrawer([
      '/metas/obj-1',
      { pathname: '/metas/obj-1/editar', state: { listaSearch: '?status=CONCLUIDO&page=1' } },
    ])

    await screen.findByDisplayValue('Perder 5 kg')
    await user.click(screen.getAllByRole('button', { name: 'Fechar' })[0])

    expect(screen.queryByRole('dialog', { name: /descartar/i })).not.toBeInTheDocument()
    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas\/obj-1$/)
    })
    expect(screen.getByTestId('state')).toHaveTextContent(
      '{"listaSearch":"?status=CONCLUIDO&page=1"}',
    )
  })

  it('salvar a edição volta ao detalhe e recarrega', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ prazo: '2099-12-31' }))
    vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo({ titulo: 'Perder 6 kg' }))
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    const titulo = await screen.findByDisplayValue('Perder 5 kg')
    await user.type(titulo, '!')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas\/obj-1$/)
    })
    expect(aoSalvar).toHaveBeenCalledOnce()
  })

  it('Esc na edição com alteração pede descarte e descartar volta ao detalhe', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    await user.type(await screen.findByDisplayValue('Perder 5 kg'), '!')
    await user.keyboard('{Escape}')
    const confirmacao = await screen.findByRole('dialog', { name: /descartar alterações/i })
    await user.click(within(confirmacao).getByRole('button', { name: 'Descartar' }))

    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas\/obj-1$/)
    })
    expect(objetivoApi.atualizarObjetivo).not.toHaveBeenCalled()
  })

  it('erro 409 ao salvar a edição mantém o drawer aberto e não recarrega', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo())
    vi.mocked(objetivoApi.atualizarObjetivo).mockRejectedValue(
      new ApiError(409, 'Meta arquivada não pode ser alterada.'),
    )
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    await user.type(await screen.findByDisplayValue('Perder 5 kg'), '!')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Meta arquivada não pode ser alterada.',
    )
    expect(drawer(/editar meta/i)).toBeInTheDocument()
    expect(aoSalvar).not.toHaveBeenCalled()
    expect(screen.getByTestId('location')).toHaveTextContent('/metas/obj-1/editar')
  })

  async function preencher(rotulo: string | RegExp, valor: string) {
    fireEvent.change(screen.getByLabelText(rotulo), { target: { value: valor } })
  }

  it('cria a meta com início no passado e alvo à mão', async () => {
    vi.mocked(objetivoApi.criarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await preencher('Título', 'Ler')
    await preencher('Início (opcional)', '2025-01-01')
    await preencher('Alvo (opcional)', '12')
    await preencher('Unidade', ' livros ')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByText('Meta criada')).toBeInTheDocument()
    expect(objetivoApi.criarObjetivo).toHaveBeenCalledWith(
      expect.objectContaining({ inicio: '2025-01-01', alvo: { valor: 12, unidade: 'livros' } }),
    )
  })

  it('não chama a API quando o início é depois do prazo', async () => {
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])
    const prazo = adicionarDiasIso(dataHojeIso(), 5)

    await preencher('Título', 'Ler')
    await preencher('Prazo (opcional)', prazo)
    await preencher('Início (opcional)', adicionarDiasIso(prazo, 1))
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('O início não pode ser depois do prazo.')
    expect(screen.getByLabelText('Início (opcional)')).toHaveAttribute('aria-invalid', 'true')
    expect(objetivoApi.criarObjetivo).not.toHaveBeenCalled()
  })

  it('aponta a unidade quando há valor sem unidade, sem chamar a API', async () => {
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await preencher('Título', 'Ler')
    await preencher('Alvo (opcional)', '12')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(screen.getByLabelText('Unidade')).toHaveAttribute('aria-invalid', 'true')
    expect(objetivoApi.criarObjetivo).not.toHaveBeenCalled()
  })

  it.each(['0', '1,5'])('aponta o valor %s do alvo, sem chamar a API', async (valor) => {
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await preencher('Título', 'Ler')
    await preencher('Alvo (opcional)', valor)
    await preencher('Unidade', 'livros')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(screen.getByLabelText('Alvo (opcional)')).toHaveAttribute('aria-invalid', 'true')
    expect(objetivoApi.criarObjetivo).not.toHaveBeenCalled()
  })

  const ALVO = { valor: 12, unidade: 'livros', fonte: 'MANUAL', avanco: 5, percentual: 41, habitoId: null, habitoTitulo: null, habitoExcluido: false, ritmo: null } as const

  it('remove o início na edição enviando null', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ inicio: '2025-01-01' }))
    vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    await user.click(await screen.findByRole('button', { name: 'Remover início' }))
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Meta atualizada')).toBeInTheDocument()
    expect(objetivoApi.atualizarObjetivo).toHaveBeenCalledWith(
      'obj-1',
      expect.objectContaining({ inicio: null }),
    )
  })

  it('avisa que os lançamentos ficam guardados ao remover o alvo e envia null', async () => {
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(objetivo({ alvo: ALVO }))
    vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    expect(await screen.findByLabelText('Alvo (opcional)')).toHaveValue('12')
    expect(screen.getByLabelText('Unidade')).toHaveValue('livros')
    await user.click(screen.getByRole('button', { name: 'Remover alvo' }))
    expect(screen.getByText(/lançamentos ficam guardados/i)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Meta atualizada')).toBeInTheDocument()
    expect(objetivoApi.atualizarObjetivo).toHaveBeenCalledWith(
      'obj-1',
      expect.objectContaining({ alvo: null }),
    )
  })

  it('mostra o erro da API de período e mantém o que foi preenchido', async () => {
    vi.mocked(objetivoApi.criarObjetivo).mockRejectedValue(
      new ApiError(400, 'O início não pode ser depois do prazo.'),
    )
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await preencher('Título', 'Ler')
    await preencher('Alvo (opcional)', '12')
    await preencher('Unidade', 'livros')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('O início não pode ser depois do prazo.')
    expect(screen.getByLabelText('Alvo (opcional)')).toHaveValue('12')
  })

  function habitos(...lista: { id: string; titulo: string; unidade: string | null; tipo: 'METRICA' | 'TEMPO' }[]) {
    vi.mocked(habitoApi.listarHabitos).mockResolvedValue({
      content: lista as never,
      page: { size: 100, number: 0, totalElements: lista.length, totalPages: 1 },
    })
  }

  const CORRER = { id: 'hab-1', titulo: 'Correr', unidade: 'km', tipo: 'METRICA' } as const
  const ACADEMIA = { id: 'hab-2', titulo: 'Academia', unidade: null, tipo: 'TEMPO' } as const

  it('soma de um hábito: lista só os de quantidade, mostra a unidade e envia o id', async () => {
    habitos(CORRER, ACADEMIA)
    vi.mocked(objetivoApi.criarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await preencher('Título', 'Correr 500 km')
    await preencher('Alvo (opcional)', '500')
    await user.click(screen.getByRole('radio', { name: 'Somar de um hábito' }))
    const seletor = await screen.findByLabelText('Hábito')
    expect(within(seletor).queryByRole('option', { name: 'Academia' })).not.toBeInTheDocument()
    await user.selectOptions(seletor, 'hab-1')
    expect(screen.getByText('Unidade: km')).toBeInTheDocument()
    expect(screen.queryByRole('textbox', { name: 'Unidade' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(await screen.findByText('Meta criada')).toBeInTheDocument()
    expect(objetivoApi.criarObjetivo).toHaveBeenCalledWith(
      expect.objectContaining({ alvo: { valor: 500, habitoId: 'hab-1' } }),
    )
  })

  it('sem hábito por quantidade informa e oferece o link para criar', async () => {
    habitos(ACADEMIA)
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await user.click(screen.getByRole('radio', { name: 'Somar de um hábito' }))

    expect(await screen.findByText(/não há hábito por quantidade/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Criar hábito' })).toHaveAttribute('href', '/habitos/nova')
  })

  it('"Criar hábito" com o formulário preenchido pede confirmação de descarte', async () => {
    habitos(ACADEMIA)
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])
    await user.type(screen.getByRole('textbox', { name: 'Título' }), 'Correr')
    await user.click(screen.getByRole('radio', { name: 'Somar de um hábito' }))

    await user.click(await screen.findByRole('link', { name: 'Criar hábito' }))
    const confirmacao = await screen.findByRole('dialog', { name: /descartar meta/i })
    await user.click(within(confirmacao).getByRole('button', { name: 'Continuar editando' }))

    expect(screen.getByRole('textbox', { name: 'Título' })).toHaveValue('Correr')
    expect(screen.queryByTestId('habito-novo')).not.toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Criar hábito' }))
    await user.click(
      within(await screen.findByRole('dialog', { name: /descartar meta/i })).getByRole('button', {
        name: 'Descartar',
      }),
    )
    expect(await screen.findByTestId('habito-novo')).toBeInTheDocument()
  })

  it('falha ao carregar os hábitos mostra erro e permite tentar de novo', async () => {
    vi.mocked(habitoApi.listarHabitos).mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await user.click(screen.getByRole('radio', { name: 'Somar de um hábito' }))
    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    habitos(CORRER)
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('option', { name: 'Correr' })).toBeInTheDocument()
  })

  it('aponta a falta do hábito sem chamar a API', async () => {
    habitos(CORRER)
    const user = userEvent.setup()
    renderDrawer(['/metas/nova'])

    await preencher('Título', 'Correr')
    await preencher('Alvo (opcional)', '500')
    await user.click(screen.getByRole('radio', { name: 'Somar de um hábito' }))
    await screen.findByLabelText('Hábito')
    await user.click(screen.getByRole('button', { name: 'Criar meta' }))

    expect(screen.getByLabelText('Hábito')).toHaveAttribute('aria-invalid', 'true')
    expect(objetivoApi.criarObjetivo).not.toHaveBeenCalled()
  })

  it('edição mantém o hábito fonte excluído escolhido', async () => {
    habitos()
    vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue(
      objetivo({
        alvo: { ...ALVO, unidade: 'km', fonte: 'HABITO', habitoId: 'hab-9', habitoTitulo: 'Antigo', habitoExcluido: true },
      }),
    )
    vi.mocked(objetivoApi.atualizarObjetivo).mockResolvedValue(objetivo())
    const user = userEvent.setup()
    renderDrawer(['/metas/obj-1/editar'])

    expect(await screen.findByLabelText('Hábito')).toHaveValue('hab-9')
    expect(screen.getByText('Unidade: km')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Meta atualizada')).toBeInTheDocument()
    expect(objetivoApi.atualizarObjetivo).toHaveBeenCalledWith(
      'obj-1',
      expect.objectContaining({ alvo: { valor: 12, habitoId: 'hab-9' } }),
    )
  })
})
