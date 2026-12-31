import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import * as objetivoApi from './api/objetivoApi'
import type { Lancamento, ObjetivoResponse, PageLancamento } from './api/objetivoApi'
import { ObjetivoLancamentos } from './ObjetivoLancamentos'

vi.mock('./api/objetivoApi', () => ({
  listarLancamentos: vi.fn(),
  criarLancamento: vi.fn(),
  corrigirLancamento: vi.fn(),
  removerLancamento: vi.fn(),
}))

const HOJE = '2027-03-10'

function objetivo(parcial: Partial<ObjetivoResponse> = {}): ObjetivoResponse {
  return {
    id: 'obj-1',
    titulo: 'Ler mais',
    descricao: null,
    inicio: '2027-02-01',
    prazo: null,
    status: 'ATIVO',
    concluidoEm: null,
    arquivadoEm: null,
    createdAt: '2027-01-01T12:00:00Z',
    updatedAt: '2027-01-01T12:00:00Z',
    progresso: null,
    alvo: { valor: 12, unidade: 'livros', fonte: 'MANUAL', avanco: 4, percentual: 33, habitoId: null, habitoTitulo: null, habitoExcluido: false, ritmo: null },
    ...parcial,
  }
}

function lancamento(parcial: Partial<Lancamento> = {}): Lancamento {
  return {
    id: 'l-1',
    data: '2027-03-05',
    valor: 2,
    foraDoPeriodo: false,
    createdAt: '2027-03-05T12:00:00Z',
    updatedAt: '2027-03-05T12:00:00Z',
    ...parcial,
  }
}

function pagina(content: Lancamento[]): PageLancamento {
  return { content, page: { size: 20, number: 0, totalElements: content.length, totalPages: 1 } }
}

const aoMudar = vi.fn()

function renderSecao(obj = objetivo()) {
  return render(
    <ToastProvider>
      <ObjetivoLancamentos objetivo={obj} hojeIso={HOJE} aoMudar={aoMudar} />
    </ToastProvider>,
  )
}

const campoValor = () => screen.getByLabelText('Quantidade (livros)')
const campoData = () => screen.getByLabelText('Data')
const botaoLancar = () => screen.getByRole('button', { name: /^Lançar/ })

describe('ObjetivoLancamentos', () => {
  beforeEach(() => {
    aoMudar.mockReset()
    vi.mocked(objetivoApi.listarLancamentos).mockReset().mockResolvedValue(pagina([lancamento()]))
    vi.mocked(objetivoApi.criarLancamento).mockReset()
    vi.mocked(objetivoApi.corrigirLancamento).mockReset()
    vi.mocked(objetivoApi.removerLancamento).mockReset()
  })

  it('lança com hoje como padrão, confirma em toast, avisa a página e relê a lista', async () => {
    vi.mocked(objetivoApi.criarLancamento).mockImplementation(async (_id, body) =>
      lancamento({ id: body.id, data: body.data!, valor: body.valor! }),
    )
    const user = userEvent.setup()
    renderSecao()
    expect(campoData()).toHaveValue(HOJE)

    await user.type(campoValor(), '1')
    await user.click(botaoLancar())

    expect(await screen.findByText('Avanço lançado')).toBeInTheDocument()
    expect(objetivoApi.criarLancamento).toHaveBeenCalledWith('obj-1', {
      id: expect.stringMatching(/^[0-9a-f-]{36}$/),
      data: HOJE,
      valor: 1,
    })
    expect(aoMudar).toHaveBeenCalledTimes(1)
    await waitFor(() => expect(objetivoApi.listarLancamentos).toHaveBeenCalledTimes(2))
    expect(campoValor()).toHaveValue('')
  })

  it('clique duplo cria um só lançamento', async () => {
    vi.mocked(objetivoApi.criarLancamento).mockReturnValue(new Promise(() => {}))
    renderSecao()

    fireEvent.change(campoValor(), { target: { value: '1' } })
    const form = campoValor().closest('form')!
    fireEvent.submit(form)
    fireEvent.submit(form)

    expect(objetivoApi.criarLancamento).toHaveBeenCalledTimes(1)
    expect(botaoLancar()).toBeDisabled()
  })

  it('tentar de novo após falha reenvia o mesmo id; o sucesso seguinte usa outro', async () => {
    vi.mocked(objetivoApi.criarLancamento)
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockImplementation(async (_id, body) => lancamento({ data: body.data!, valor: body.valor! }))
    const user = userEvent.setup()
    renderSecao()

    await user.type(campoValor(), '1')
    await user.click(botaoLancar())
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível lançar o avanço.')
    expect(campoValor()).toHaveValue('1')
    await user.click(botaoLancar())
    await screen.findByText('Avanço lançado')
    await user.type(campoValor(), '1')
    await user.click(botaoLancar())

    await waitFor(() => expect(objetivoApi.criarLancamento).toHaveBeenCalledTimes(3))
    const ids = vi.mocked(objetivoApi.criarLancamento).mock.calls.map((c) => c[1].id)
    expect(ids[1]).toBe(ids[0])
    expect(ids[2]).not.toBe(ids[0])
  })

  it('avisa quando a repetição devolve o que já estava gravado com outros dados', async () => {
    vi.mocked(objetivoApi.criarLancamento).mockResolvedValue(lancamento({ data: HOJE, valor: 1 }))
    const user = userEvent.setup()
    renderSecao()

    await user.type(campoValor(), '3')
    await user.click(botaoLancar())

    expect(await screen.findByRole('alert')).toHaveTextContent('já tinha sido gravado')
    expect(aoMudar).toHaveBeenCalled()
  })

  it.each([
    ['antes do início', '2027-01-31'],
    ['no futuro', '2027-03-11'],
    ['vazia', ''],
  ])('data %s mostra erro, mantém o valor e não envia', async (_caso, data) => {
    const user = userEvent.setup()
    renderSecao()

    await user.type(campoValor(), '3')
    fireEvent.change(campoData(), { target: { value: data } })
    await user.click(botaoLancar())

    expect(campoData()).toHaveAttribute('aria-invalid', 'true')
    expect(campoValor()).toHaveValue('3')
    expect(objetivoApi.criarLancamento).not.toHaveBeenCalled()
  })

  it.each(['', '0', '1,5', '10000001'])('quantidade "%s" não é enviada', async (valor) => {
    renderSecao()

    fireEvent.change(campoValor(), { target: { value: valor } })
    fireEvent.submit(campoValor().closest('form')!)

    expect(campoValor()).toHaveAttribute('aria-invalid', 'true')
    expect(objetivoApi.criarLancamento).not.toHaveBeenCalled()
  })

  it('409 de meta encerrada em outra aba mostra a mensagem e recarrega a meta', async () => {
    vi.mocked(objetivoApi.criarLancamento).mockRejectedValue(new ApiError(409, 'Meta não está ativa.'))
    const user = userEvent.setup()
    renderSecao()

    await user.type(campoValor(), '1')
    await user.click(botaoLancar())

    expect(await screen.findByRole('alert')).toHaveTextContent('Meta não está ativa.')
    expect(aoMudar).toHaveBeenCalledTimes(1)
  })

  it('corrige um lançamento', async () => {
    vi.mocked(objetivoApi.corrigirLancamento).mockResolvedValue(lancamento({ valor: 1 }))
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: /^Corrigir/ }))
    const valor = screen.getByLabelText('Nova quantidade')
    await user.clear(valor)
    await user.type(valor, '1')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(aoMudar).toHaveBeenCalledTimes(1))
    expect(objetivoApi.corrigirLancamento).toHaveBeenCalledWith('obj-1', 'l-1', { valor: 1 })
  })

  async function corrigir(novaData?: string) {
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: /^Corrigir/ }))
    await user.clear(screen.getByLabelText('Nova quantidade'))
    await user.type(screen.getByLabelText('Nova quantidade'), '1')
    if (novaData != null) {
      fireEvent.change(screen.getByLabelText('Nova data'), { target: { value: novaData } })
    }
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
  }

  it('corrige só a quantidade de um lançamento fora do período, sem enviar a data', async () => {
    vi.mocked(objetivoApi.listarLancamentos).mockResolvedValue(
      pagina([lancamento({ data: '2027-01-10', foraDoPeriodo: true })]),
    )
    vi.mocked(objetivoApi.corrigirLancamento).mockResolvedValue(lancamento({ valor: 1 }))
    renderSecao()

    await corrigir()

    await waitFor(() => expect(aoMudar).toHaveBeenCalledTimes(1))
    expect(objetivoApi.corrigirLancamento).toHaveBeenCalledWith('obj-1', 'l-1', { valor: 1 })
  })

  it('envia a data quando ela foi alterada', async () => {
    vi.mocked(objetivoApi.corrigirLancamento).mockResolvedValue(lancamento({ valor: 1 }))
    renderSecao()

    await corrigir('2027-03-01')

    await waitFor(() => expect(aoMudar).toHaveBeenCalled())
    expect(objetivoApi.corrigirLancamento).toHaveBeenCalledWith('obj-1', 'l-1', { data: '2027-03-01', valor: 1 })
  })

  it('data alterada para fora do período não é enviada', async () => {
    renderSecao()

    await corrigir('2027-01-10')

    expect(await screen.findByRole('alert')).toHaveTextContent('antes do início')
    expect(objetivoApi.corrigirLancamento).not.toHaveBeenCalled()
  })

  const secao = (obj: ObjetivoResponse, hojeIso: string) => (
    <ToastProvider>
      <ObjetivoLancamentos objetivo={obj} hojeIso={hojeIso} aoMudar={aoMudar} />
    </ToastProvider>
  )

  it('a data padrão acompanha a virada do dia', () => {
    const { rerender } = render(secao(objetivo(), HOJE))

    rerender(secao(objetivo(), '2027-03-11'))

    expect(campoData()).toHaveValue('2027-03-11')
  })

  it('a data padrão acompanha a mudança do prazo', () => {
    const { rerender } = render(secao(objetivo({ prazo: '2027-03-01' }), HOJE))
    expect(campoData()).toHaveValue('2027-03-01')

    rerender(secao(objetivo({ prazo: '2027-12-31' }), HOJE))

    expect(campoData()).toHaveValue(HOJE)
  })

  it('a data escolhida pela pessoa não é trocada quando o dia vira', () => {
    const { rerender } = render(secao(objetivo(), HOJE))
    fireEvent.change(campoData(), { target: { value: '2027-03-02' } })

    rerender(secao(objetivo(), '2027-03-11'))

    expect(campoData()).toHaveValue('2027-03-02')
  })

  it('falha ao corrigir mostra a mensagem da API sem alterar a lista', async () => {
    vi.mocked(objetivoApi.corrigirLancamento).mockRejectedValue(new ApiError(400, 'Data inválida.'))
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: /^Corrigir/ }))
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Data inválida.')
    expect(screen.getByLabelText('Nova quantidade')).toHaveValue('2')
    expect(aoMudar).not.toHaveBeenCalled()
  })

  it('remover pede confirmação: cancelar não envia, confirmar remove', async () => {
    vi.mocked(objetivoApi.removerLancamento).mockResolvedValue()
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: /^Remover/ }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Cancelar' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(objetivoApi.removerLancamento).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: /^Remover/ }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Remover' }))

    await waitFor(() => expect(aoMudar).toHaveBeenCalledTimes(1))
    expect(objetivoApi.removerLancamento).toHaveBeenCalledWith('obj-1', 'l-1')
  })

  it('meta encerrada lista sem lançar, corrigir nem remover', async () => {
    renderSecao(objetivo({ status: 'CONCLUIDO' }))

    expect(await screen.findByText('2 livros')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^(Lançar|Corrigir|Remover)/ })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Data')).not.toBeInTheDocument()
  })

  it('meta que ainda não começou não oferece lançar', async () => {
    renderSecao(objetivo({ inicio: '2027-04-01' }))

    await screen.findByText('2 livros')
    expect(screen.queryByRole('button', { name: /^Lançar/ })).not.toBeInTheDocument()
  })

  it('indica em texto o lançamento fora do período', async () => {
    vi.mocked(objetivoApi.listarLancamentos).mockResolvedValue(
      pagina([lancamento({ data: '2027-01-10', foraDoPeriodo: true })]),
    )
    renderSecao()

    expect(await screen.findByText('Fora do período da meta')).toBeInTheDocument()
  })

  it('lista vazia e falha de carga com nova tentativa', async () => {
    vi.mocked(objetivoApi.listarLancamentos)
      .mockReset()
      .mockRejectedValueOnce(new ApiError(500, 'Erro'))
      .mockResolvedValue(pagina([]))
    const user = userEvent.setup()
    renderSecao()

    await user.click(await screen.findByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByText('Nenhum avanço lançado ainda.')).toBeInTheDocument()
  })
})
