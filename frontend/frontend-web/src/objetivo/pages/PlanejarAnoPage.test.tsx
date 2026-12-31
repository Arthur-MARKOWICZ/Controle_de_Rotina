import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, Link, RouterProvider, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as habitoApi from '../../habito/api/habitoApi'
import * as objetivoApi from '../api/objetivoApi'
import { PlanejarAnoPage } from './PlanejarAnoPage'

vi.mock('../api/objetivoApi', () => ({ criarObjetivosLote: vi.fn(), buscarObjetivo: vi.fn() }))
vi.mock('../../habito/api/habitoApi', () => ({ listarHabitos: vi.fn() }))

const HABITOS = [
  { id: 'h-ler', titulo: 'Ler', tipo: 'METRICA', unidade: 'páginas' },
  { id: 'h-tempo', titulo: 'Meditar', tipo: 'TEMPO', unidade: null },
]

function pagina(content: unknown[]) {
  return { content, page: { size: 100, number: 0, totalElements: content.length, totalPages: 1 } } as never
}

function Destino() {
  const location = useLocation()
  return <p data-testid="destino">{`${location.pathname}${location.search}`}</p>
}

function renderPagina() {
  const router = createMemoryRouter(
    [
      {
        path: '/metas/planejar',
        element: (
          <>
            <Link to="/tarefas">Tarefas</Link>
            <PlanejarAnoPage />
          </>
        ),
      },
      { path: '*', element: <Destino /> },
    ],
    { initialEntries: ['/metas/planejar'] },
  )
  return render(
    <ToastProvider>
      <RouterProvider router={router} />
    </ToastProvider>,
  )
}

const nomes = () => screen.getAllByRole('textbox', { name: /^Nome da meta/ })
const botao = (nome: string | RegExp) => screen.getByRole('button', { name: nome })
const clicar = (nome: string | RegExp) => userEvent.click(botao(nome))
const enviado = () => vi.mocked(objetivoApi.criarObjetivosLote).mock.calls.map((c) => c[0])

async function escrever(...titulos: string[]) {
  await userEvent.type(nomes()[0], titulos.join('{Enter}'))
}

async function preencherAlvo(indice: number, valor: string, unidade: string) {
  await userEvent.type(screen.getAllByRole('textbox', { name: /^Alvo/ })[indice], valor)
  await userEvent.type(screen.getAllByRole('textbox', { name: /^Unidade/ })[indice], unidade)
}

const meta = (titulo: string) => screen.getByRole('group', { name: titulo })

describe('PlanejarAnoPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-31T15:00:00Z'))
    vi.mocked(objetivoApi.criarObjetivosLote).mockReset().mockResolvedValue([])
    vi.mocked(objetivoApi.buscarObjetivo)
      .mockReset()
      .mockRejectedValue(new ApiError(404, 'Meta não encontrada', 'Meta não encontrada'))
    vi.mocked(habitoApi.listarHabitos).mockReset().mockResolvedValue(pagina(HABITOS))
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('abre no passo 1 com o ano seguinte em dezembro e informa o período padrão', () => {
    renderPagina()

    expect(screen.getByRole('combobox', { name: 'Ano' })).toHaveValue('2027')
    expect(screen.getByRole('heading', { name: 'Metas', level: 2 })).toBeInTheDocument()
    expect(screen.getByText(/de janeiro a dezembro de 2027/i)).toBeInTheDocument()
  })

  it('Enter abre a linha seguinte e cria no passo 1 o ano inteiro, sem hábito', async () => {
    renderPagina()
    await escrever('Ler mais', 'Correr', 'Poupar')

    expect(nomes()).toHaveLength(3)
    await clicar('Criar 3 metas')

    await waitFor(() => expect(screen.getByTestId('destino')).toHaveTextContent('/metas?ano=2027'))
    expect(screen.getByText('3 metas criadas')).toBeInTheDocument()
    const [corpo] = enviado()
    expect(corpo.metas?.map((m) => [m.titulo, m.inicio, m.prazo, m.habitoId])).toEqual([
      ['Ler mais', '2027-01-01', '2027-12-31', undefined],
      ['Correr', '2027-01-01', '2027-12-31', undefined],
      ['Poupar', '2027-01-01', '2027-12-31', undefined],
    ])
  })

  it('clique duplo cria uma vez só', async () => {
    vi.mocked(objetivoApi.criarObjetivosLote).mockReturnValue(new Promise(() => {}))
    renderPagina()
    await escrever('Ler')

    await userEvent.dblClick(botao('Criar 1 meta'))

    expect(objetivoApi.criarObjetivosLote).toHaveBeenCalledTimes(1)
  })

  it('não avança nem envia sem nenhuma meta', async () => {
    renderPagina()

    await clicar('Avançar')
    await clicar('Criar metas')

    expect(screen.getByRole('alert')).toHaveTextContent('Escreva ao menos uma meta.')
    expect(screen.getByRole('heading', { name: 'Metas', level: 2 })).toBeInTheDocument()
    expect(objetivoApi.criarObjetivosLote).not.toHaveBeenCalled()
  })

  it('aponta o nome que falta numa linha com alvo e não avança', async () => {
    renderPagina()
    await preencherAlvo(0, '12', 'livros')

    await clicar('Avançar')

    expect(nomes()[0]).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByText('Informe o nome da meta.')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Período' })).not.toBeInTheDocument()
  })

  it('mantém o que foi preenchido ao voltar, renomear e avançar', async () => {
    renderPagina()
    await escrever('A', 'B')
    await clicar('Avançar')
    await userEvent.click(within(meta('B')).getByRole('button', { name: /^março/ }))
    await userEvent.click(within(meta('B')).getByRole('button', { name: /^agosto/ }))
    expect(within(meta('B')).getByText('De março a agosto de 2027')).toBeInTheDocument()

    await clicar('Voltar')
    await userEvent.type(nomes()[1], '2')
    await clicar('Avançar')

    expect(within(meta('B2')).getByText('De março a agosto de 2027')).toBeInTheDocument()
  })

  it('remover a segunda linha mantém o período da terceira', async () => {
    renderPagina()
    await escrever('A', 'B', 'C')
    await clicar('Avançar')
    await userEvent.click(within(meta('C')).getByRole('checkbox', { name: 'Sem período' }))
    await clicar('Voltar')

    await clicar('Remover meta 2')
    await clicar('Avançar')

    expect(within(meta('C')).getByRole('checkbox', { name: 'Sem período' })).toBeChecked()
    expect(within(meta('A')).getByRole('checkbox', { name: 'Sem período' })).not.toBeChecked()
  })

  async function irAoPasso3() {
    await clicar('Avançar')
    await clicar('Avançar')
    await waitFor(() => expect(habitoApi.listarHabitos).toHaveBeenCalled())
  }

  it('vincula um hábito existente e sugere somar só com unidades iguais', async () => {
    renderPagina()
    await escrever('Ler mais')
    await preencherAlvo(0, '12', 'livros')
    await irAoPasso3()
    const grupo = within(meta('Ler mais'))

    await userEvent.click(grupo.getByRole('radio', { name: 'Hábito existente' }))
    await userEvent.selectOptions(await grupo.findByRole('combobox', { name: 'Hábito' }), 'h-ler')
    expect(grupo.getByRole('checkbox', { name: 'Somar do hábito' })).not.toBeChecked()
    await clicar('Criar 1 meta')

    await waitFor(() => expect(objetivoApi.criarObjetivosLote).toHaveBeenCalled())
    expect(enviado()[0].metas?.[0]).toMatchObject({
      habitoId: 'h-ler',
      alvo: { valor: 12, unidade: 'livros', somarDoHabito: false },
    })
  })

  it('marca "Somar do hábito" no hábito novo com a mesma unidade', async () => {
    renderPagina()
    await escrever('Correr 500 km')
    await preencherAlvo(0, '500', 'km')
    await irAoPasso3()
    const grupo = within(meta('Correr 500 km'))

    await userEvent.click(grupo.getByRole('radio', { name: 'Hábito novo' }))
    await userEvent.type(grupo.getByRole('textbox', { name: 'Título do hábito' }), 'Correr')
    await userEvent.click(grupo.getByRole('radio', { name: 'Por quantidade' }))
    await userEvent.type(grupo.getByRole('textbox', { name: 'Unidade do hábito' }), 'km')
    await userEvent.type(grupo.getByRole('spinbutton', { name: 'Alvo diário' }), '5')
    await userEvent.click(grupo.getByRole('checkbox', { name: 'Segunda' }))

    expect(grupo.getByRole('checkbox', { name: 'Somar do hábito' })).toBeChecked()
    expect(grupo.getByText('Vale a unidade do hábito: km.')).toBeInTheDocument()
    await clicar('Criar 1 meta')
    await waitFor(() => expect(objetivoApi.criarObjetivosLote).toHaveBeenCalled())
    expect(enviado()[0].metas?.[0].habitoNovo).toMatchObject({ titulo: 'Correr', diasSemana: ['SEGUNDA'] })
  })

  it('não envia hábito novo sem dias', async () => {
    renderPagina()
    await escrever('A')
    await irAoPasso3()
    await userEvent.click(within(meta('A')).getByRole('radio', { name: 'Hábito novo' }))
    await userEvent.type(within(meta('A')).getByRole('textbox', { name: 'Título do hábito' }), 'X')

    await clicar('Criar 1 meta')

    expect(within(meta('A')).getByText(/Selecione pelo menos um dia/)).toBeInTheDocument()
    expect(objetivoApi.criarObjetivosLote).not.toHaveBeenCalled()
  })

  it('falha ao carregar hábitos mostra "Tentar de novo" e ainda deixa criar um novo', async () => {
    vi.mocked(habitoApi.listarHabitos).mockRejectedValueOnce(new ApiError(500, 'Erro no servidor'))
    renderPagina()
    await escrever('A')
    await irAoPasso3()

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro no servidor')
    await userEvent.click(within(meta('A')).getByRole('radio', { name: 'Hábito novo' }))
    expect(within(meta('A')).getByRole('textbox', { name: 'Título do hábito' })).toBeInTheDocument()
    await clicar('Tentar de novo')
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
  })

  it('erro da API numa meta abre o passo 3 com a mensagem nela e mantém os dados', async () => {
    vi.mocked(objetivoApi.criarObjetivosLote).mockRejectedValue(
      new ApiError(409, 'Já existe um hábito com este título.', 'Hábito já existe', { indice: 1 }),
    )
    renderPagina()
    await escrever('A', '', 'B')

    await clicar('Criar 2 metas')

    expect(await within(await screen.findByRole('group', { name: 'B' })).findByRole('alert')).toHaveTextContent(
      'Já existe um hábito com este título.',
    )
    expect(within(meta('A')).queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Hábitos' })).toBeInTheDocument()
    await clicar('Voltar')
    await clicar('Voltar')
    expect(nomes().map((n) => (n as HTMLInputElement).value)).toEqual(['A', '', 'B'])
  })

  it('erro de campo leva ao passo do campo que falhou', async () => {
    vi.mocked(objetivoApi.criarObjetivosLote).mockRejectedValue(
      new ApiError(400, 'O início não pode ser depois do prazo.', 'Período inválido', { indice: 0 }),
    )
    renderPagina()
    await escrever('A')

    await clicar('Criar 1 meta')

    expect(await screen.findByRole('heading', { name: 'Período' })).toBeInTheDocument()
    expect(within(meta('A')).getByRole('alert')).toHaveTextContent('O início não pode')
  })

  it('nova tentativa após falha de rede reusa os mesmos ids', async () => {
    vi.mocked(objetivoApi.criarObjetivosLote).mockRejectedValueOnce(new TypeError('Failed to fetch'))
    renderPagina()
    await escrever('A', 'B')

    await clicar('Criar 2 metas')
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível criar as metas. Tente novamente.')
    await clicar('Criar 2 metas')

    await waitFor(() => expect(screen.getByTestId('destino')).toBeInTheDocument())
    const [primeiro, segundo] = enviado()
    expect(segundo).toEqual(primeiro)
  })

  it('sair com metas preenchidas pede confirmação e continuar mantém os dados', async () => {
    renderPagina()
    await escrever('A')

    await userEvent.click(screen.getByRole('link', { name: 'Tarefas' }))
    const dialogo = await screen.findByRole('dialog')
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Continuar editando' }))

    expect(nomes()[0]).toHaveValue('A')
    await userEvent.click(screen.getByRole('link', { name: 'Tarefas' }))
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Sair sem salvar' }))
    expect(await screen.findByTestId('destino')).toHaveTextContent('/tarefas')
  })

  it('sai sem perguntar quando nada foi preenchido', async () => {
    renderPagina()

    await userEvent.click(screen.getByRole('link', { name: 'Tarefas' }))

    expect(screen.getByTestId('destino')).toHaveTextContent('/tarefas')
  })

  it('limita a 20 linhas', async () => {
    renderPagina()
    for (let i = 0; i < 19; i++) await clicar('Adicionar meta')

    expect(nomes()).toHaveLength(20)
    expect(botao('Adicionar meta')).toBeDisabled()
    await userEvent.type(nomes()[19], 'x{Enter}')
    expect(nomes()).toHaveLength(20)
  })

  describe('reenvio depois de resposta perdida', () => {
    const JA_GRAVADAS = /já haviam sido gravadas com os dados anteriores/

    /** O primeiro envio é gravado (ou não), mas a resposta se perde. */
    async function perderResposta(...titulos: string[]) {
      vi.mocked(objetivoApi.criarObjetivosLote).mockRejectedValueOnce(new TypeError('Failed to fetch'))
      renderPagina()
      await escrever(...titulos)
      await clicar(/^Criar/)
      await screen.findByText('Não foi possível criar as metas. Tente novamente.')
    }

    const gravou = () => vi.mocked(objetivoApi.buscarObjetivo).mockResolvedValue({} as never)

    async function esperarAviso() {
      expect(await screen.findByRole('alert')).toHaveTextContent(JA_GRAVADAS)
      expect(screen.getByRole('link', { name: 'Ver metas' })).toHaveAttribute('href', '/metas')
      expect(objetivoApi.criarObjetivosLote).toHaveBeenCalledTimes(1)
      expect(botao(/^Criar/)).toBeDisabled()
      expect(screen.queryByTestId('destino')).not.toBeInTheDocument()
    }

    it('avisa, sem reenviar, quando o nome mudou e o envio anterior foi gravado', async () => {
      await perderResposta('A')
      gravou()
      await userEvent.type(nomes()[0], '2')
      await clicar('Criar 1 meta')

      await esperarAviso()
      expect(objetivoApi.buscarObjetivo).toHaveBeenCalledWith(enviado()[0].metas?.[0].id)
      expect(nomes()[0]).toHaveValue('A2')
    })

    it('avisa quando uma meta foi removida depois do envio gravado', async () => {
      await perderResposta('A', 'B')
      gravou()
      await clicar('Remover meta 2')
      await clicar('Criar 1 meta')

      await esperarAviso()
    })

    it('avisa quando o ano foi trocado depois do envio gravado', async () => {
      await perderResposta('A')
      gravou()
      await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Ano' }), '2028')
      await clicar('Criar 1 meta')

      await esperarAviso()
    })

    it('avisa quando o hábito mudou depois do envio gravado', async () => {
      await perderResposta('A')
      gravou()
      await irAoPasso3()
      await userEvent.click(within(meta('A')).getByRole('radio', { name: 'Hábito existente' }))
      await userEvent.selectOptions(await within(meta('A')).findByRole('combobox', { name: 'Hábito' }), 'h-ler')
      await clicar('Criar 1 meta')

      await esperarAviso()
    })

    it('envia os dados novos, com o mesmo id, quando o envio anterior não foi gravado', async () => {
      await perderResposta('A')
      await userEvent.type(nomes()[0], '2')
      await clicar('Criar 1 meta')

      await waitFor(() => expect(screen.getByTestId('destino')).toBeInTheDocument())
      const [primeiro, segundo] = enviado()
      expect(segundo.metas?.[0]).toMatchObject({ id: primeiro.metas?.[0].id, titulo: 'A2' })
    })

    it('não reenvia quando não dá para saber se o anterior foi gravado', async () => {
      await perderResposta('A')
      vi.mocked(objetivoApi.buscarObjetivo).mockRejectedValue(new ApiError(500, 'Erro no servidor'))
      await userEvent.type(nomes()[0], '2')
      await clicar('Criar 1 meta')

      expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível criar as metas. Tente novamente.')
      expect(objetivoApi.criarObjetivosLote).toHaveBeenCalledTimes(1)
      expect(botao('Criar 1 meta')).toBeEnabled()
    })

    it('avisa quando a resposta traz o que foi gravado com outros dados', async () => {
      vi.mocked(objetivoApi.criarObjetivosLote).mockImplementation(async (corpo) => [
        { id: corpo.metas![0].id, titulo: 'Antigo', inicio: '2027-01-01', prazo: '2027-12-31', alvo: null } as never,
      ])
      renderPagina()
      await escrever('A')
      await clicar('Criar 1 meta')

      expect(await screen.findByRole('alert')).toHaveTextContent(JA_GRAVADAS)
      expect(screen.queryByText('1 meta criada')).not.toBeInTheDocument()
      expect(screen.queryByTestId('destino')).not.toBeInTheDocument()
    })

    it('lote em conflito orienta a conferir a lista e não repete o envio', async () => {
      await perderResposta('A')
      vi.mocked(objetivoApi.criarObjetivosLote).mockRejectedValue(
        new ApiError(409, 'Parte das metas já existe.', 'Lote em conflito'),
      )
      await userEvent.type(nomes()[0], '{Enter}B')
      await clicar('Criar 2 metas')

      expect(await screen.findByRole('alert')).toHaveTextContent(/nada novo foi criado.*Confira a lista/i)
      expect(screen.getByRole('link', { name: 'Ver metas' })).toHaveAttribute('href', '/metas')
      expect(botao('Criar 2 metas')).toBeDisabled()
    })

    it('erro recusado pela API não faz a próxima tentativa consultar nada', async () => {
      vi.mocked(objetivoApi.criarObjetivosLote).mockRejectedValueOnce(
        new ApiError(400, 'Dados inválidos.', 'Dados inválidos'),
      )
      renderPagina()
      await escrever('A')
      await clicar('Criar 1 meta')
      await screen.findByRole('alert')
      await userEvent.type(nomes()[0], '2')
      await clicar('Criar 1 meta')

      await waitFor(() => expect(screen.getByTestId('destino')).toBeInTheDocument())
      expect(objetivoApi.buscarObjetivo).not.toHaveBeenCalled()
    })
  })
})
