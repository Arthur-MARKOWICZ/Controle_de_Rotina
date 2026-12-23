import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as api from './icalFeedApi'
import { IcalFeedCard } from './IcalFeedCard'

vi.mock('./icalFeedApi')

const INATIVO: api.StatusIcalFeed = { ativo: false, inicioDia: null, criadoEm: null }
const ATIVO: api.StatusIcalFeed = { ativo: true, inicioDia: null, criadoEm: '2026-12-02T02:30:00Z' }
const COM_HORARIO: api.StatusIcalFeed = { ...ATIVO, inicioDia: '09:00' }
const URL_FEED = 'https://app.test/calendario/feed.ics?token=abc'

async function renderizar(status: api.StatusIcalFeed) {
  vi.mocked(api.buscarStatusIcalFeed).mockResolvedValue(status)
  render(<IcalFeedCard />)
  await screen.findByRole('button', { name: status.ativo ? 'Desativar' : 'Gerar URL' })
}

function definirClipboard(writeText: unknown) {
  Object.defineProperty(navigator, 'clipboard', {
    value: writeText === undefined ? undefined : { writeText },
    configurable: true,
  })
}

const botao = (name: string) => screen.getByRole('button', { name })
const horario = () => screen.getByLabelText('Começar o dia às')
const campoUrl = () => screen.queryByRole('textbox', { name: 'URL do feed' })

async function noDialogo(acao: string) {
  const dialogo = await screen.findByRole('dialog')
  fireEvent.click(within(dialogo).getByRole('button', { name: acao }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
}

describe('IcalFeedCard', () => {
  beforeEach(() => {
    vi.mocked(api.buscarStatusIcalFeed).mockReset()
    vi.mocked(api.gerarIcalFeed).mockReset().mockResolvedValue(URL_FEED)
    vi.mocked(api.configurarIcalFeed).mockReset()
    vi.mocked(api.desativarIcalFeed).mockReset().mockResolvedValue()
  })

  afterEach(() => {
    definirClipboard(undefined)
  })

  it('gerar mostra a URL, o botão Copiar e o aviso', async () => {
    await renderizar(INATIVO)
    expect(screen.getByRole('heading', { name: 'Calendário (iCal)' })).toBeInTheDocument()

    fireEvent.click(botao('Gerar URL'))

    expect(await screen.findByRole('textbox', { name: 'URL do feed' })).toHaveValue(URL_FEED)
    expect(campoUrl()).toHaveAttribute('readonly')
    expect(botao('Copiar')).toBeEnabled()
    expect(screen.getByText(/não será mostrada (de novo|novamente)/i)).toBeInTheDocument()
    expect(screen.getByText(/quem (a )?tiver/i)).toBeInTheDocument()
    expect(botao('Gerar nova URL')).toBeInTheDocument()
  })

  it('copiar envia a URL ao clipboard e confirma', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    definirClipboard(writeText)
    await renderizar(INATIVO)
    fireEvent.click(botao('Gerar URL'))

    fireEvent.click(await screen.findByRole('button', { name: 'Copiar' }))

    expect(await screen.findByRole('button', { name: 'Copiado' })).toBeInTheDocument()
    expect(writeText).toHaveBeenCalledWith(URL_FEED)
  })

  it('clipboard que falha avisa e mantém a URL na tela', async () => {
    definirClipboard(vi.fn().mockRejectedValue(new Error('negado')))
    await renderizar(INATIVO)
    fireEvent.click(botao('Gerar URL'))

    fireEvent.click(await screen.findByRole('button', { name: 'Copiar' }))

    expect(await screen.findByText('Não foi possível copiar. Selecione e copie manualmente.')).toBeInTheDocument()
    expect(campoUrl()).toHaveValue(URL_FEED)
  })

  it('feed ativo ao abrir não mostra URL e avisa que sem horário é dia inteiro', async () => {
    await renderizar(ATIVO)

    expect(campoUrl()).not.toBeInTheDocument()
    expect(horario()).toHaveValue('')
    expect(screen.getByText(/dia inteiro/i)).toBeInTheDocument()
    expect(screen.getByText(/algumas horas/i)).toBeInTheDocument()
    expect(screen.getByText(/redefinir a senha desativa o feed/i)).toBeInTheDocument()
  })

  it.each([
    ['erro da API', new ApiError(500, 'Erro interno')],
    ['HTML do proxy', new ApiError(200, 'Resposta inválida da API (não é JSON).')],
  ])('falha ao gerar (%s) mostra a mensagem e não mostra URL', async (_caso, erro) => {
    vi.mocked(api.gerarIcalFeed).mockRejectedValue(erro)
    await renderizar(INATIVO)

    fireEvent.click(botao('Gerar URL'))

    expect(await screen.findByRole('alert')).toHaveTextContent(erro.message)
    expect(campoUrl()).not.toBeInTheDocument()
    expect(botao('Gerar URL')).toBeEnabled()
  })

  it('acionar gerar duas vezes faz uma única requisição', async () => {
    vi.mocked(api.gerarIcalFeed).mockReturnValue(new Promise(() => {}))
    await renderizar(INATIVO)

    const gerar = botao('Gerar URL')
    fireEvent.click(gerar)
    fireEvent.click(gerar)

    expect(api.gerarIcalFeed).toHaveBeenCalledTimes(1)
    expect(gerar).toBeDisabled()
  })

  it('falha ao carregar mostra o erro e permite tentar de novo', async () => {
    vi.mocked(api.buscarStatusIcalFeed)
      .mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
      .mockResolvedValueOnce(INATIVO)
    render(<IcalFeedCard />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno')
    fireEvent.click(botao('Tentar de novo'))

    expect(await screen.findByRole('button', { name: 'Gerar URL' })).toBeInTheDocument()
  })

  it('cancelar a regeneração não faz chamada e mantém a URL atual', async () => {
    await renderizar(INATIVO)
    fireEvent.click(botao('Gerar URL'))
    await screen.findByRole('textbox', { name: 'URL do feed' })
    vi.mocked(api.gerarIcalFeed).mockClear()

    fireEvent.click(botao('Gerar nova URL'))
    await noDialogo('Cancelar')

    expect(api.gerarIcalFeed).not.toHaveBeenCalled()
    expect(campoUrl()).toHaveValue(URL_FEED)
  })

  it('confirmar a regeneração mostra a URL nova', async () => {
    await renderizar(ATIVO)

    fireEvent.click(botao('Gerar nova URL'))
    await noDialogo('Gerar nova URL')

    expect(await screen.findByRole('textbox', { name: 'URL do feed' })).toHaveValue(URL_FEED)
    expect(api.gerarIcalFeed).toHaveBeenCalledTimes(1)
  })

  it('cancelar a desativação mantém o feed', async () => {
    await renderizar(ATIVO)

    fireEvent.click(botao('Desativar'))
    await noDialogo('Cancelar')

    expect(api.desativarIcalFeed).not.toHaveBeenCalled()
    expect(botao('Desativar')).toBeInTheDocument()
  })

  it('desativar confirmado volta a oferecer Gerar URL e esconde a URL', async () => {
    await renderizar(INATIVO)
    fireEvent.click(botao('Gerar URL'))
    await screen.findByRole('textbox', { name: 'URL do feed' })

    fireEvent.click(botao('Desativar'))
    await noDialogo('Desativar')

    expect(await screen.findByRole('button', { name: 'Gerar URL' })).toBeInTheDocument()
    expect(campoUrl()).not.toBeInTheDocument()
  })

  it('falha ao desativar mostra o erro e mantém o feed ativo', async () => {
    vi.mocked(api.desativarIcalFeed).mockRejectedValue(new ApiError(500, 'Erro interno'))
    await renderizar(ATIVO)

    fireEvent.click(botao('Desativar'))
    await noDialogo('Desativar')

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno')
    expect(botao('Desativar')).toBeEnabled()
  })

  it('salvar o horário grava e mostra 09:00', async () => {
    vi.mocked(api.configurarIcalFeed).mockResolvedValue(COM_HORARIO)
    await renderizar(ATIVO)

    fireEvent.change(horario(), { target: { value: '09:00' } })
    fireEvent.click(botao('Salvar horário'))

    await waitFor(() => expect(api.configurarIcalFeed).toHaveBeenCalledWith('09:00'))
    expect(horario()).toHaveValue('09:00')
  })

  it('limpar o campo salva null', async () => {
    vi.mocked(api.configurarIcalFeed).mockResolvedValue(ATIVO)
    await renderizar(COM_HORARIO)
    expect(horario()).toHaveValue('09:00')

    fireEvent.change(horario(), { target: { value: '' } })
    fireEvent.click(botao('Salvar horário'))

    await waitFor(() => expect(api.configurarIcalFeed).toHaveBeenCalledWith(null))
    expect(horario()).toHaveValue('')
  })

  it.each([
    [400, 'Horário inválido.'],
    [404, 'Feed não encontrado'],
  ])('falha %i ao salvar o horário mostra o erro e preserva o digitado', async (codigo, mensagem) => {
    vi.mocked(api.configurarIcalFeed).mockRejectedValue(new ApiError(codigo, mensagem))
    await renderizar(COM_HORARIO)

    fireEvent.change(horario(), { target: { value: '10:00' } })
    fireEvent.click(botao('Salvar horário'))

    expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
    expect(horario()).toHaveValue('10:00')
  })
})
