import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as api from './integracaoSlackApi'
import * as navegacao from './navegacaoExterna'
import { SlackIntegracaoCard } from './SlackIntegracaoCard'
import exemplo from './slackResumoExemplo.txt?raw'

vi.mock('./integracaoSlackApi')
vi.mock('./navegacaoExterna')

const DESCONECTADO: api.StatusIntegracaoSlack = {
  disponivel: true,
  conectado: false,
  situacao: null,
  canal: null,
  erroEnvio: null,
  conectadoEm: null,
}
const CONECTADO: api.StatusIntegracaoSlack = {
  ...DESCONECTADO,
  conectado: true,
  situacao: 'ATIVA',
  conectadoEm: '2026-12-22T10:00:00Z',
}
const NO_CANAL: api.StatusIntegracaoSlack = { ...CONECTADO, canal: '#time' }

async function renderizar(status: api.StatusIntegracaoSlack) {
  vi.mocked(api.buscarStatusSlack).mockResolvedValue(status)
  render(<SlackIntegracaoCard />)
  await screen.findByRole('button', { name: status.conectado ? 'Desconectar' : 'Conectar' })
}

const salvar = () => screen.getByRole('button', { name: 'Salvar e enviar teste' })
const campoCanal = () => screen.getByRole('textbox', { name: /canal/i })

describe('SlackIntegracaoCard', () => {
  beforeEach(() => {
    vi.mocked(api.buscarStatusSlack).mockReset()
    vi.mocked(api.pedirUrlAutorizacaoSlack).mockReset()
    vi.mocked(api.salvarDestinoSlack).mockReset()
    vi.mocked(api.desconectarSlack).mockReset()
    vi.mocked(navegacao.irParaUrlExterna).mockReset()
  })

  it('desconectado oferece conectar, mostra o exemplo e o aviso de envio', async () => {
    await renderizar(DESCONECTADO)

    expect(screen.getByRole('button', { name: 'Conectar' })).toBeEnabled()
    const previa = screen.getByTestId('slack-exemplo')
    for (const trecho of ['Rotina de terça, 22/12', 'Estudar Cálculo, 1h30', 'Revisar PR do app, 45 min', 'Plano aguardando sua aprovação']) {
      expect(exemplo).toContain(trecho)
      expect(previa).toHaveTextContent(trecho)
    }
    expect(screen.getByText(/títulos e durações/i)).toBeInTheDocument()
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()
  })

  it('conectar leva o navegador ao Slack com um único pedido', async () => {
    vi.mocked(api.pedirUrlAutorizacaoSlack).mockResolvedValue('https://slack.com/oauth/v2/authorize?state=abc')
    await renderizar(DESCONECTADO)

    const botao = screen.getByRole('button', { name: 'Conectar' })
    fireEvent.click(botao)
    fireEvent.click(botao)

    await waitFor(() =>
      expect(navegacao.irParaUrlExterna).toHaveBeenCalledWith('https://slack.com/oauth/v2/authorize?state=abc'),
    )
    expect(api.pedirUrlAutorizacaoSlack).toHaveBeenCalledTimes(1)
  })

  it('indisponível informa e não oferece conectar', async () => {
    vi.mocked(api.buscarStatusSlack).mockResolvedValue({ ...DESCONECTADO, disponivel: false })

    render(<SlackIntegracaoCard />)

    expect(await screen.findByText(/não está disponível/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
  })

  it('falha ao carregar mostra o erro e tenta de novo', async () => {
    vi.mocked(api.buscarStatusSlack)
      .mockRejectedValueOnce(new ApiError(500, 'Resposta inválida da API (não é JSON).'))
      .mockResolvedValueOnce(DESCONECTADO)

    render(<SlackIntegracaoCard />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Resposta inválida da API (não é JSON).')
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
  })

  it('escolher canal mostra o campo e a instrução de convidar o bot', async () => {
    await renderizar(CONECTADO)
    expect(screen.getByRole('radio', { name: /mensagem direta/i })).toBeChecked()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('radio', { name: /canal/i }))

    expect(campoCanal()).toBeInTheDocument()
    expect(campoCanal()).toHaveAttribute('autocapitalize', 'none')
    expect(screen.getByText(/\/invite/)).toBeInTheDocument()
  })

  it('salvar o canal confirma o envio do teste e mostra o destino novo', async () => {
    vi.mocked(api.salvarDestinoSlack).mockResolvedValue(NO_CANAL)
    await renderizar(CONECTADO)

    fireEvent.click(screen.getByRole('radio', { name: /canal/i }))
    fireEvent.change(campoCanal(), { target: { value: 'time' } })
    fireEvent.click(salvar())

    expect(await screen.findByText(/mensagem de teste enviada/i)).toBeInTheDocument()
    expect(api.salvarDestinoSlack).toHaveBeenCalledWith('time')
    expect(screen.getByText(/destino atual/i)).toHaveTextContent('#time')
  })

  it('voltar para mensagem direta salva null', async () => {
    vi.mocked(api.salvarDestinoSlack).mockResolvedValue(CONECTADO)
    await renderizar(NO_CANAL)
    expect(campoCanal()).toHaveValue('#time')

    fireEvent.click(screen.getByRole('radio', { name: /mensagem direta/i }))
    fireEvent.click(salvar())

    await waitFor(() => expect(api.salvarDestinoSlack).toHaveBeenCalledWith(null))
  })

  it.each([
    [400, 'Informe o nome ou o ID de um canal.'],
    [422, 'O bot não está no canal.'],
    [502, 'Slack indisponível'],
  ])('falha %i ao salvar mostra o erro, preserva o texto e o destino salvo', async (codigo, mensagem) => {
    vi.mocked(api.salvarDestinoSlack).mockRejectedValue(new ApiError(codigo, mensagem))
    await renderizar(NO_CANAL)

    fireEvent.change(campoCanal(), { target: { value: 'outro' } })
    fireEvent.click(salvar())

    expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
    expect(campoCanal()).toHaveValue('outro')
    expect(screen.getByText(/destino atual/i)).toHaveTextContent('#time')
    expect(screen.queryByText(/mensagem de teste enviada/i)).not.toBeInTheDocument()
  })

  it('acionar salvar duas vezes faz uma única requisição', async () => {
    vi.mocked(api.salvarDestinoSlack).mockReturnValue(new Promise(() => {}))
    await renderizar(CONECTADO)

    const botao = salvar()
    fireEvent.click(botao)
    fireEvent.click(botao)

    expect(api.salvarDestinoSlack).toHaveBeenCalledTimes(1)
    expect(botao).toBeDisabled()
  })

  it.each([
    ['not_in_channel', /\/invite/],
    ['channel_not_found', /não (foi )?encontrado/i],
    ['is_archived', /arquivado/i],
    ['falha_envio', /falha no envio e não será reenviado/i],
  ])('problema %s no último envio é explicado', async (erroEnvio, texto) => {
    await renderizar({ ...NO_CANAL, erroEnvio })

    expect(screen.getByRole('alert')).toHaveTextContent(texto)
  })

  it('acesso revogado explica e oferece reconectar', async () => {
    await renderizar({ ...CONECTADO, situacao: 'REVOGADA' })

    expect(screen.getByRole('alert')).toHaveTextContent(/revogado/i)
    expect(screen.getByRole('button', { name: 'Reconectar' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Desconectar' })).toBeEnabled()
  })

  it('cancelar a confirmação mantém a conexão', async () => {
    await renderizar(CONECTADO)

    fireEvent.click(screen.getByRole('button', { name: 'Desconectar' }))
    const dialogo = await screen.findByRole('dialog')
    expect(dialogo).toHaveTextContent(/remov/i)
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(api.desconectarSlack).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Desconectar' })).toBeInTheDocument()
  })

  it('desconectar confirmado volta a oferecer conectar', async () => {
    vi.mocked(api.desconectarSlack).mockResolvedValue()
    await renderizar(CONECTADO)

    fireEvent.click(screen.getByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
  })

  it('falha ao desconectar mostra o erro e continua conectado', async () => {
    vi.mocked(api.desconectarSlack).mockRejectedValue(new ApiError(404, 'Slack não conectado'))
    await renderizar(CONECTADO)

    fireEvent.click(screen.getByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Slack não conectado')
    expect(screen.getByRole('button', { name: 'Desconectar' })).toBeEnabled()
  })
})
