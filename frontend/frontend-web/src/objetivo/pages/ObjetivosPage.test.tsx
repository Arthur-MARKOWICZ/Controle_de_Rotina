import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../auth/api/authApi'
import { ToastProvider } from '../../feedback/ToastProvider'
import * as objetivoApi from '../api/objetivoApi'
import type { ObjetivoResponse, PageObjetivo } from '../api/objetivoApi'
import { ObjetivosPage } from './ObjetivosPage'

vi.mock('../api/objetivoApi', () => ({
  listarObjetivos: vi.fn(),
  concluirObjetivo: vi.fn(),
  arquivarObjetivo: vi.fn(),
  reabrirObjetivo: vi.fn(),
  criarObjetivo: vi.fn(),
  buscarObjetivo: vi.fn(),
  atualizarObjetivo: vi.fn(),
}))

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{`${location.pathname}${location.search}`}</div>
}

function objetivo(parcial: Partial<ObjetivoResponse> = {}): ObjetivoResponse {
  return {
    id: 'obj-1',
    titulo: 'Perder 5 kg',
    descricao: null,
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

function pagina(content: ObjetivoResponse[], extra: Partial<PageObjetivo['page']> = {}): PageObjetivo {
  return {
    content,
    page: { size: 20, number: 0, totalElements: content.length, totalPages: content.length ? 1 : 0, ...extra },
  }
}

const VAZIA = pagina([])

function renderPagina(path = '/metas') {
  return render(
    <ToastProvider>
      <MemoryRouter initialEntries={[path]}>
        <LocationProbe />
        <Routes>
          <Route path="/metas" element={<ObjetivosPage />}>
            <Route path=":id" element={<p>drawer aberto</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ToastProvider>,
  )
}

function card(titulo: string): HTMLElement {
  const link = screen.getByRole('link', { name: titulo })
  return link.closest('li') as HTMLElement
}

async function confirmar(rotulo: string) {
  const dialog = await screen.findByRole('dialog')
  await userEvent.click(within(dialog).getByRole('button', { name: rotulo }))
}

describe('ObjetivosPage', () => {
  beforeEach(() => {
    vi.mocked(objetivoApi.listarObjetivos).mockReset()
    vi.mocked(objetivoApi.concluirObjetivo).mockReset()
    vi.mocked(objetivoApi.arquivarObjetivo).mockReset()
    vi.mocked(objetivoApi.reabrirObjetivo).mockReset()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(pagina([objetivo()]))
  })

  it('oferece "Planejar o ano" ao lado de "Nova meta"', async () => {
    renderPagina()

    expect(screen.getByRole('link', { name: 'Planejar o ano' })).toHaveAttribute('href', '/metas/planejar')
    expect(screen.getByRole('link', { name: 'Nova meta' })).toHaveAttribute('href', '/metas/nova')
    await screen.findByRole('link', { name: 'Perder 5 kg' })
  })

  it('padrão lista ativos com a visão Ativas marcada e o total', async () => {
    renderPagina()

    expect(await screen.findByRole('link', { name: 'Perder 5 kg' })).toBeInTheDocument()
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledWith({ status: ['ATIVO'], page: 0, size: 20 })
    expect(screen.getByRole('button', { name: 'Ativas' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByText('1 meta')).toBeInTheDocument()
  })

  it('mostra a barra só no card que tem progresso, com o nome do objetivo certo', async () => {
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(
      pagina([
        objetivo({
          id: 'obj-1',
          titulo: 'Perder 5 kg',
          progresso: { percentual: 40, minutosConcluidos: 120, minutosTotais: 300 },
        }),
        objetivo({ id: 'obj-2', titulo: 'Ler 12 livros', progresso: null }),
      ]),
    )
    renderPagina()

    await screen.findByRole('link', { name: 'Ler 12 livros' })
    expect(screen.getAllByRole('progressbar')).toHaveLength(1)
    expect(
      within(card('Perder 5 kg')).getByRole('progressbar', { name: 'Progresso de Perder 5 kg' }),
    ).toHaveAttribute('aria-valuenow', '40')
    expect(within(card('Ler 12 livros')).queryByRole('progressbar')).not.toBeInTheDocument()
    expect(card('Ler 12 livros')).toHaveTextContent('Vincule tarefas, hábitos ou projetos')
  })

  it('mostra o placeholder de carregamento sem cards enquanto busca', () => {
    vi.mocked(objetivoApi.listarObjetivos).mockReturnValue(new Promise(() => {}))
    renderPagina()

    expect(document.querySelector('[aria-busy="true"]')).toBeInTheDocument()
    expect(screen.queryByRole('listitem')).not.toBeInTheDocument()
  })

  it('trocar para Encerradas escreve a visão na URL, zera a página e pede concluídos e arquivados', async () => {
    const user = userEvent.setup()
    renderPagina('/metas?page=2')
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await user.click(screen.getByRole('button', { name: 'Encerradas' }))

    expect(screen.getByTestId('location')).toHaveTextContent('/metas?visao=encerrados')
    await waitFor(() => {
      expect(objetivoApi.listarObjetivos).toHaveBeenLastCalledWith({
        status: ['CONCLUIDO', 'ARQUIVADO'],
        page: 0,
        size: 20,
      })
    })
    expect(screen.getByRole('button', { name: 'Encerradas' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('não oferece mais as visões Concluídos e Arquivados separadas', async () => {
    renderPagina()
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    expect(screen.queryByRole('button', { name: 'Concluídas' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Arquivadas' })).not.toBeInTheDocument()
  })

  it('link antigo de concluídos abre Encerradas e reescreve a URL', async () => {
    renderPagina('/metas?status=CONCLUIDO')

    await screen.findByRole('link', { name: 'Perder 5 kg' })
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledWith({
      status: ['CONCLUIDO', 'ARQUIVADO'],
      page: 0,
      size: 20,
    })
    expect(screen.getByRole('button', { name: 'Encerradas' })).toHaveAttribute('aria-pressed', 'true')
    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas\?visao=encerrados$/)
    })
  })

  it('link antigo de arquivados mantém a página ao virar Encerradas', async () => {
    renderPagina('/metas?status=ARQUIVADO&page=1')

    await screen.findByRole('link', { name: 'Perder 5 kg' })
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledWith({
      status: ['CONCLUIDO', 'ARQUIVADO'],
      page: 1,
      size: 20,
    })
    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent('/metas?visao=encerrados&page=1')
    })
  })

  it('link antigo não refaz a busca ao reescrever a URL', async () => {
    renderPagina('/metas?status=CONCLUIDO')

    await screen.findByRole('link', { name: 'Perder 5 kg' })
    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent('visao=encerrados')
    })
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledTimes(1)
  })

  it('visão desconhecida na URL cai na visão Ativas', async () => {
    renderPagina('/metas?visao=pausados')

    await screen.findByRole('link', { name: 'Perder 5 kg' })
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledWith({ status: ['ATIVO'], page: 0, size: 20 })
    expect(screen.getByRole('button', { name: 'Ativas' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('status desconhecido na URL cai na visão Ativas', async () => {
    renderPagina('/metas?status=PAUSADO')

    await screen.findByRole('link', { name: 'Perder 5 kg' })
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledWith({ status: ['ATIVO'], page: 0, size: 20 })
    expect(screen.getByRole('button', { name: 'Ativas' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('paginação avança e reflete a página na URL', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(
      pagina([objetivo()], { totalElements: 25, totalPages: 2 }),
    )
    renderPagina()
    await screen.findByText('Página 1 de 2')

    await user.click(screen.getByRole('button', { name: 'Próxima' }))

    expect(screen.getByTestId('location')).toHaveTextContent('/metas?page=1')
    await waitFor(() => {
      expect(objetivoApi.listarObjetivos).toHaveBeenLastCalledWith({ status: ['ATIVO'], page: 1, size: 20 })
    })
  })

  it('sem ativos mostra o vazio com "Criar primeira meta"', async () => {
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(VAZIA)
    renderPagina()

    expect(await screen.findByText('Nenhuma meta ainda')).toBeInTheDocument()
    expect(screen.getByText(/perder 5 kg/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Criar primeira meta' })).toHaveAttribute(
      'href',
      '/metas/nova',
    )
  })

  it('visão Encerradas vazia oferece "Ver ativas"', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(VAZIA)
    renderPagina('/metas?visao=encerrados')

    expect(await screen.findByText('Nenhuma meta encerrada.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Ver ativas' }))

    expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas$/)
  })

  it('falha ao carregar mostra alerta sem cards nem vazio', async () => {
    vi.mocked(objetivoApi.listarObjetivos).mockRejectedValue(new ApiError(500, 'Erro interno'))
    renderPagina()

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar as metas.')
    expect(screen.queryByRole('listitem')).not.toBeInTheDocument()
    expect(screen.queryByText('Nenhuma meta ainda')).not.toBeInTheDocument()
  })

  it('concluir confirmado chama a API, mostra toast e recarrega sem o item', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.listarObjetivos)
      .mockResolvedValueOnce(pagina([objetivo()]))
      .mockResolvedValueOnce(VAZIA)
    vi.mocked(objetivoApi.concluirObjetivo).mockResolvedValue(objetivo({ status: 'CONCLUIDO' }))
    renderPagina()
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await user.click(within(card('Perder 5 kg')).getByRole('button', { name: 'Concluir' }))
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('Concluir meta?')
    expect(dialog).toHaveTextContent('“Perder 5 kg” sai das ativas')
    await user.click(within(dialog).getByRole('button', { name: 'Concluir' }))

    expect(await screen.findByText('Meta concluída')).toBeInTheDocument()
    expect(objetivoApi.concluirObjetivo).toHaveBeenCalledWith('obj-1')
    expect(await screen.findByText('Nenhuma meta ainda')).toBeInTheDocument()
  })

  it('arquivar cancelado não chama a API nem recarrega', async () => {
    const user = userEvent.setup()
    renderPagina()
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await user.click(within(card('Perder 5 kg')).getByRole('button', { name: 'Arquivar' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: /cancelar/i }))

    expect(objetivoApi.arquivarObjetivo).not.toHaveBeenCalled()
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('link', { name: 'Perder 5 kg' })).toBeInTheDocument()
  })

  it('arquivar um concluído confirma, mostra "Meta arquivada" e ele continua em Encerradas com as duas datas', async () => {
    const concluido = objetivo({ status: 'CONCLUIDO', concluidoEm: '2026-11-12T15:00:00Z' })
    const arquivado = {
      ...concluido,
      status: 'ARQUIVADO' as const,
      arquivadoEm: '2026-11-15T15:00:00Z',
    }
    vi.mocked(objetivoApi.listarObjetivos)
      .mockResolvedValueOnce(pagina([concluido]))
      .mockResolvedValueOnce(pagina([arquivado]))
    vi.mocked(objetivoApi.arquivarObjetivo).mockResolvedValue(arquivado)
    renderPagina('/metas?visao=encerrados')
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await userEvent.click(within(card('Perder 5 kg')).getByRole('button', { name: 'Arquivar' }))
    await confirmar('Arquivar')

    expect(await screen.findByText('Meta arquivada')).toBeInTheDocument()
    await waitFor(() => {
      expect(card('Perder 5 kg')).toHaveTextContent('Arquivada em 15 nov')
    })
    expect(card('Perder 5 kg')).toHaveTextContent('Concluída em 12 nov')
    expect(screen.queryByText('Nenhuma meta encerrada.')).not.toBeInTheDocument()
    expect(objetivoApi.arquivarObjetivo).toHaveBeenCalledWith('obj-1')
  })

  it('Encerradas mostra concluído e arquivado juntos, cada um com as suas ações', async () => {
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(
      pagina([
        objetivo({
          id: 'obj-a',
          titulo: 'Arquivado direto',
          status: 'ARQUIVADO',
          arquivadoEm: '2026-11-15T15:00:00Z',
        }),
        objetivo({
          id: 'obj-c',
          titulo: 'Concluído',
          status: 'CONCLUIDO',
          concluidoEm: '2026-11-10T15:00:00Z',
        }),
      ]),
    )
    renderPagina('/metas?visao=encerrados')
    await screen.findByRole('link', { name: 'Concluído' })

    const direto = card('Arquivado direto')
    expect(direto).toHaveTextContent('Arquivada em 15 nov')
    expect(direto).not.toHaveTextContent('Concluída em')
    expect(within(direto).getByRole('button', { name: 'Reabrir' })).toBeInTheDocument()
    expect(within(direto).queryByRole('button', { name: 'Arquivar' })).not.toBeInTheDocument()
    const concluido = card('Concluído')
    expect(concluido).toHaveTextContent('Concluída em 10 nov')
    expect(within(concluido).getByRole('button', { name: 'Arquivar' })).toBeInTheDocument()
    expect(within(concluido).getByRole('button', { name: 'Reabrir' })).toBeInTheDocument()
    expect(screen.getByText('2 metas')).toBeInTheDocument()
  })

  it('falha ao carregar Encerradas mostra alerta sem cards nem vazio', async () => {
    vi.mocked(objetivoApi.listarObjetivos).mockRejectedValue(new ApiError(500, 'Erro interno'))
    renderPagina('/metas?visao=encerrados')

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar as metas.')
    expect(screen.queryByRole('listitem')).not.toBeInTheDocument()
    expect(screen.queryByText('Nenhuma meta encerrada.')).not.toBeInTheDocument()
  })

  it('paginação de Encerradas mantém a visão na URL', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(
      pagina([objetivo({ status: 'CONCLUIDO' })], { totalElements: 25, totalPages: 2 }),
    )
    renderPagina('/metas?visao=encerrados')
    await screen.findByText('Página 1 de 2')

    await user.click(screen.getByRole('button', { name: 'Próxima' }))

    expect(screen.getByTestId('location')).toHaveTextContent('/metas?visao=encerrados&page=1')
  })

  it('reabrir não pede confirmação e mostra "Meta reaberta"', async () => {
    const user = userEvent.setup()
    const arquivado = objetivo({ status: 'ARQUIVADO', arquivadoEm: '2026-11-10T12:00:00Z' })
    vi.mocked(objetivoApi.listarObjetivos)
      .mockResolvedValueOnce(pagina([arquivado]))
      .mockResolvedValueOnce(VAZIA)
    vi.mocked(objetivoApi.reabrirObjetivo).mockResolvedValue(objetivo())
    renderPagina('/metas?visao=encerrados')
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await user.click(screen.getByRole('button', { name: 'Reabrir' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(await screen.findByText('Meta reaberta')).toBeInTheDocument()
    expect(objetivoApi.reabrirObjetivo).toHaveBeenCalledWith('obj-1')
  })

  it('clique duplo durante a ação envia só uma requisição', async () => {
    const user = userEvent.setup()
    let resolver: (o: ObjetivoResponse) => void = () => {}
    vi.mocked(objetivoApi.reabrirObjetivo).mockReturnValue(
      new Promise((resolve) => {
        resolver = resolve
      }),
    )
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(
      pagina([objetivo({ status: 'ARQUIVADO' })]),
    )
    renderPagina('/metas?visao=encerrados')
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    const botao = screen.getByRole('button', { name: 'Reabrir' })
    await user.click(botao)
    await user.click(botao)

    expect(await screen.findByRole('button', { name: 'Reabrindo…' })).toBeDisabled()
    expect(objetivoApi.reabrirObjetivo).toHaveBeenCalledTimes(1)
    resolver(objetivo())
    expect(await screen.findByText('Meta reaberta')).toBeInTheDocument()
  })

  it('durante a ação num card, os botões dos outros cards ficam desabilitados', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.reabrirObjetivo).mockReturnValue(new Promise(() => {}))
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(
      pagina([
        objetivo({ status: 'ARQUIVADO' }),
        objetivo({ id: 'obj-2', titulo: 'Ler 12 livros', status: 'ARQUIVADO' }),
      ]),
    )
    renderPagina('/metas?visao=encerrados')
    await screen.findByRole('link', { name: 'Ler 12 livros' })

    await user.click(within(card('Perder 5 kg')).getByRole('button', { name: 'Reabrir' }))

    expect(await within(card('Perder 5 kg')).findByRole('button', { name: 'Reabrindo…' })).toBeDisabled()
    expect(within(card('Ler 12 livros')).getByRole('button', { name: 'Reabrir' })).toBeDisabled()
  })

  it('409 ao concluir mostra a mensagem da API, sem toast, e recarrega a lista', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.listarObjetivos)
      .mockResolvedValueOnce(pagina([objetivo()]))
      .mockResolvedValueOnce(VAZIA)
    vi.mocked(objetivoApi.concluirObjetivo).mockRejectedValue(
      new ApiError(409, 'A meta informada já está concluída.'),
    )
    renderPagina()
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await user.click(within(card('Perder 5 kg')).getByRole('button', { name: 'Concluir' }))
    await confirmar('Concluir')

    expect(await screen.findByRole('alert')).toHaveTextContent('A meta informada já está concluída.')
    expect(await screen.findByText('Nenhuma meta ainda')).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('A meta informada já está concluída.')
    expect(objetivoApi.listarObjetivos).toHaveBeenCalledTimes(2)
    expect(screen.queryByText('Meta concluída')).not.toBeInTheDocument()
  })

  it('404 ao arquivar mostra a mensagem de não encontrado, sem toast', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.arquivarObjetivo).mockRejectedValue(
      new ApiError(404, 'Meta inexistente ou sem permissão de acesso.'),
    )
    renderPagina()
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await user.click(within(card('Perder 5 kg')).getByRole('button', { name: 'Arquivar' }))
    await confirmar('Arquivar')

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Meta inexistente ou sem permissão de acesso.',
    )
    expect(screen.queryByText('Meta arquivada')).not.toBeInTheDocument()
  })

  it('falha sem ApiError ao reabrir usa a mensagem genérica', async () => {
    const user = userEvent.setup()
    vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(
      pagina([objetivo({ status: 'ARQUIVADO' })]),
    )
    vi.mocked(objetivoApi.reabrirObjetivo).mockRejectedValue(new TypeError('Failed to fetch'))
    renderPagina('/metas?visao=encerrados')
    await screen.findByRole('link', { name: 'Perder 5 kg' })

    await user.click(screen.getByRole('button', { name: 'Reabrir' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível reabrir a meta.')
  })

  describe('filtro por ano', () => {
    const filtro = () => screen.getByRole('combobox', { name: 'Ano' })
    const ultimaChamada = () => vi.mocked(objetivoApi.listarObjetivos).mock.lastCall![0]!

    it('escolher um ano pede só ele, guarda na URL e volta à primeira página', async () => {
      const user = userEvent.setup()
      renderPagina('/metas?page=2')
      await screen.findByRole('link', { name: 'Perder 5 kg' })

      await user.selectOptions(filtro(), '2027')

      await waitFor(() => expect(ultimaChamada()).toMatchObject({ ano: 2027, page: 0 }))
      expect(screen.getByTestId('location')).toHaveTextContent('/metas?ano=2027')
    })

    it('"Sem data" pede só as metas sem início e prazo', async () => {
      const user = userEvent.setup()
      renderPagina()
      await screen.findByRole('link', { name: 'Perder 5 kg' })

      await user.selectOptions(filtro(), 'Sem data')

      await waitFor(() => expect(ultimaChamada()).toMatchObject({ semPeriodo: true }))
      expect(ultimaChamada().ano).toBeUndefined()
      expect(screen.getByTestId('location')).toHaveTextContent('/metas?ano=sem-data')
    })

    it('trocar de visão mantém o ano', async () => {
      const user = userEvent.setup()
      renderPagina('/metas?ano=2027')
      await screen.findByRole('link', { name: 'Perder 5 kg' })

      await user.click(screen.getByRole('button', { name: 'Encerradas' }))

      await waitFor(() =>
        expect(ultimaChamada()).toMatchObject({ ano: 2027, status: ['CONCLUIDO', 'ARQUIVADO'] }),
      )
      expect(screen.getByTestId('location')).toHaveTextContent('visao=encerrados&ano=2027')
    })

    it('ano sem metas mostra vazio próprio e volta a todos os anos', async () => {
      vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(VAZIA)
      const user = userEvent.setup()
      renderPagina('/metas?ano=2027')

      expect(await screen.findByText('Nenhuma meta em 2027')).toBeInTheDocument()
      expect(screen.queryByText('Nenhuma meta ainda')).not.toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: 'Ver todos os anos' }))

      await waitFor(() => expect(ultimaChamada().ano).toBeUndefined())
      expect(screen.getByTestId('location')).toHaveTextContent(/^\/metas$/)
    })

    it('"Sem data" vazio não convida a criar a primeira meta', async () => {
      vi.mocked(objetivoApi.listarObjetivos).mockResolvedValue(VAZIA)
      renderPagina('/metas?ano=sem-data')

      expect(await screen.findByText('Nenhuma meta sem data')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Ver todos os anos' })).toBeInTheDocument()
    })

    it.each(['abc', '1999', '2101', '2027.5'])('ano "%s" na URL vale como todos os anos', async (ano) => {
      renderPagina(`/metas?ano=${ano}`)

      expect(await screen.findByRole('link', { name: 'Perder 5 kg' })).toBeInTheDocument()
      expect(ultimaChamada().ano).toBeUndefined()
      expect(ultimaChamada().semPeriodo).toBeUndefined()
      expect(filtro()).toHaveValue('')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('o título do card leva o filtro para voltar do detalhe', async () => {
      renderPagina('/metas?ano=2027')

      const link = await screen.findByRole('link', { name: 'Perder 5 kg' })
      expect(link).toHaveAttribute('href', '/metas/obj-1')
      expect(screen.getByTestId('location')).toHaveTextContent('/metas?ano=2027')
    })
  })
})
